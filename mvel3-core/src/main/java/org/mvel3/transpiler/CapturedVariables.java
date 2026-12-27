package org.mvel3.transpiler;

import com.github.javaparser.ast.ArrayCreationLevel;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.VarType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.parser.printer.MVELPrintVisitor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lets lambdas and anonymous classes use variables that change, which Java does not allow: such a variable becomes an
 * array with one element, so that <code>int k = 1; l.forEach(x -> { k += x; });</code> is
 * <code>int[] k = {1}; l.forEach(x -> { k[0] += x; });</code> in Java. Everything sees the current value then.
 */
public final class CapturedVariables {

    private static final class Variable {
        /** A VariableDeclarator or a Parameter, or null if the variable is a field or a pattern. */
        final Node declaration;
        /** The lambda or class body that declares it, or null for the code itself. */
        final Node owner;
        final List<NameExpr> uses = new ArrayList<>();
        int     changes;
        boolean isCaptured;

        Variable(Node declaration, Node owner) {
            this.declaration = declaration;
            this.owner       = owner;
        }

        boolean needsArray() {
            if (declaration == null || !isCaptured || changes == 0) {return false;}
            boolean isSetLater = declaration instanceof VariableDeclarator declarator && declarator.getInitializer().isEmpty()
                                 && !(declarator.getParentNode().flatMap(Node::getParentNode).orElse(null) instanceof ForEachStmt);
            return !(isSetLater && changes == 1 && !isChangedInLoop()); // else it is final in effect
        }

        private boolean isChangedInLoop() {
            Node scope = declaration.getParentNode().flatMap(Node::getParentNode).flatMap(Node::getParentNode).orElse(null);
            return uses.stream().filter(CapturedVariables::isChange).anyMatch(use -> {
                for (Node node = use; node != null && node != scope; node = node.getParentNode().orElse(null)) {
                    if (node instanceof ForStmt || node instanceof ForEachStmt || node instanceof WhileStmt
                        || node instanceof DoStmt || node instanceof LambdaExpr) {
                        return true;
                    }
                }
                return false;
            });
        }
    }

    private final List<Variable> all = new ArrayList<>();
    private Map<String, Variable> visible = new HashMap<>();
    private Node owner;

    private CapturedVariables() {
    }

    /** Rewrites the generated Java. Types are not worked out any more after this. */
    public static void rewrite(BlockStmt code) {
        if (code.findFirst(Node.class, node -> node instanceof LambdaExpr || node instanceof TypeDeclaration<?> || isAnonymousClass(node)).isEmpty()) {
            return;
        }
        CapturedVariables variables = new CapturedVariables();
        variables.visit(code);
        List<Variable> changed = variables.all.stream().filter(Variable::needsArray).toList();
        if (changed.isEmpty()) {
            return;
        }
        // An array has a value from the start, so javac does not find any more that the variable has none.
        RuleChecker.checkUnset(code);
        List<Type> types = changed.stream().map(CapturedVariables::typeOf).toList();
        for (int i = 0; i < changed.size(); i++) {
            toArray(changed.get(i), types.get(i));
        }
    }

    private static boolean isAnonymousClass(Node node) {
        return node instanceof ObjectCreationExpr creation && creation.getAnonymousClassBody().isPresent();
    }

    // ---- finding the variables

    private void visit(Node node) {
        if (node instanceof NameExpr name) {
            use(name);
        } else if (node instanceof VariableDeclarator declarator) {
            declarator.getInitializer().ifPresent(this::visit);
            declare(declarator.getNameAsString(), declarator);
        } else if (node instanceof TypePatternExpr pattern) {
            declare(pattern.getNameAsString(), null);
        } else if (node instanceof LambdaExpr lambda) {
            inScope(lambda, () -> {
                lambda.getParameters().forEach(parameter -> declare(parameter.getNameAsString(), parameter));
                visit(lambda.getBody());
            });
        } else if (isAnonymousClass(node)) {
            ObjectCreationExpr creation = (ObjectCreationExpr) node;
            creation.getScope().ifPresent(this::visit);
            creation.getArguments().forEach(this::visit);
            inScope(creation, () -> visitMembers(creation.getAnonymousClassBody().get()));
        } else if (node instanceof TypeDeclaration<?> type) {
            inScope(type, () -> {
                if (type instanceof RecordDeclaration record) {
                    record.getParameters().forEach(component -> declare(component.getNameAsString(), null));
                }
                visitMembers(type.getMembers());
            });
        } else if (node instanceof ForStmt forStmt) {
            inScope(owner, () -> {
                forStmt.getInitialization().forEach(this::visit);
                forStmt.getCompare().ifPresent(this::visit);
                forStmt.getUpdate().forEach(this::visit);
                visit(forStmt.getBody());
            });
        } else if (node instanceof ForEachStmt forEachStmt) {
            visit(forEachStmt.getIterable());
            inScope(owner, () -> {
                visit(forEachStmt.getVariable());
                visit(forEachStmt.getBody());
            });
        } else if (node instanceof CatchClause clause) {
            inScope(owner, () -> {
                declare(clause.getParameter().getNameAsString(), clause.getParameter());
                visit(clause.getBody());
            });
        } else if (node instanceof TryStmt tryStmt) {
            inScope(owner, () -> {
                tryStmt.getResources().forEach(this::visit);
                visit(tryStmt.getTryBlock());
            });
            tryStmt.getCatchClauses().forEach(this::visit);
            tryStmt.getFinallyBlock().ifPresent(this::visit);
        } else if (node instanceof BlockStmt || node instanceof SwitchEntry) {
            inScope(owner, () -> node.getChildNodes().forEach(this::visit));
        } else {
            node.getChildNodes().forEach(this::visit);
        }
    }

    private void visitMembers(NodeList<BodyDeclaration<?>> members) {
        for (BodyDeclaration<?> member : members) {
            if (member instanceof FieldDeclaration field) {
                field.getVariables().forEach(variable -> declare(variable.getNameAsString(), null));
            }
        }
        for (BodyDeclaration<?> member : members) {
            inScope(owner, () -> {
                NodeList<Parameter> parameters = member instanceof MethodDeclaration method ? method.getParameters()
                                                 : member instanceof ConstructorDeclaration constructor ? constructor.getParameters()
                                                 : new NodeList<>();
                parameters.forEach(parameter -> declare(parameter.getNameAsString(), null));
                if (member instanceof FieldDeclaration field) {
                    field.getVariables().forEach(variable -> variable.getInitializer().ifPresent(this::visit));
                } else {
                    member.getChildNodes().forEach(this::visit);
                }
            });
        }
    }

    private void inScope(Node newOwner, Runnable code) {
        Map<String, Variable> outer      = visible;
        Node                  outerOwner = owner;
        visible = new HashMap<>(outer);
        owner   = newOwner;
        try {
            code.run();
        } finally {
            visible = outer;
            owner   = outerOwner;
        }
    }

    private void declare(String name, Node declaration) {
        Variable variable = new Variable(declaration, owner);
        visible.put(name, variable);
        all.add(variable);
    }

    private void use(NameExpr name) {
        Variable variable = visible.get(name.getNameAsString());
        if (variable == null) {
            return;
        }
        variable.uses.add(name);
        variable.isCaptured |= variable.owner != owner;
        if (isChange(name)) {
            variable.changes++;
        }
    }

    private static boolean isChange(NameExpr name) {
        Node parent = name.getParentNode().orElse(null);
        return parent instanceof AssignExpr assign && assign.getTarget() == name
               || parent instanceof UnaryExpr unary && switch (unary.getOperator()) {
                   case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> true;
                   default -> false;
               };
    }

    // ---- rewriting them

    /** The type of the variable, or null if it is only known to javac. */
    private static Type typeOf(Variable variable) {
        Type type = variable.declaration instanceof Parameter parameter ? parameter.getType()
                                                                       : ((VariableDeclarator) variable.declaration).getType();
        if (type.isUnionType()) {
            return new ClassOrInterfaceType(null, "Throwable");
        }
        if (!type.isVarType() && !type.isUnknownType()) {
            return type;
        }
        if (variable.declaration instanceof VariableDeclarator declarator && declarator.getInitializer().isPresent()) {
            try {
                ResolvedType resolved = declarator.getInitializer().get().calculateResolvedType();
                if (resolved.isPrimitive()) {
                    return new PrimitiveType(PrimitiveType.Primitive.valueOf(resolved.describe().toUpperCase()));
                }
            } catch (RuntimeException e) {
                // left to javac
            }
        }
        return null;
    }

    private static void toArray(Variable variable, Type type) {
        if (variable.declaration instanceof VariableDeclarator declarator
            && !(declarator.getParentNode().flatMap(Node::getParentNode).orElse(null) instanceof ForEachStmt)) {
            Expression value = declarator.getInitializer().orElse(null);
            declarator.setType(type == null ? new VarType() : new ArrayType(type.clone()));
            declarator.setInitializer(arrayOf(type, value));
        } else if (!copyIntoArray(variable, type)) {
            return;
        }
        for (NameExpr use : variable.uses) {
            Node parent = use.getParentNode().orElseThrow();
            ArrayAccessExpr element = new ArrayAccessExpr();
            element.setData(MVELPrintVisitor.ARRAY_ELEMENT, true);
            parent.replace(use, element);
            element.setName(use);
            element.setIndex(new IntegerLiteralExpr("0"));
        }
    }

    /** For a parameter or the variable of a for loop: <code>x -> {...}</code> becomes <code>__x -> { T[] x = {__x}; ...}</code>. */
    private static boolean copyIntoArray(Variable variable, Type type) {
        Node      statement = variable.declaration instanceof Parameter ? variable.declaration.getParentNode().orElseThrow()
                              : variable.declaration.getParentNode().flatMap(Node::getParentNode).orElseThrow();
        Statement body      = statement instanceof LambdaExpr lambda ? lambda.getBody()
                              : statement instanceof CatchClause clause ? clause.getBody() : ((ForEachStmt) statement).getBody();
        if (!(body instanceof BlockStmt)) {
            if (statement instanceof LambdaExpr) {
                return false; // whether its expression has a value is not known; javac reports it
            }
            BlockStmt block = new BlockStmt();
            body.replace(block);
            block.addStatement(body);
            body = block;
        }
        String name = variable.declaration instanceof Parameter parameter ? parameter.getNameAsString()
                                                                         : ((VariableDeclarator) variable.declaration).getNameAsString();
        if (variable.declaration instanceof Parameter parameter) {
            parameter.setName("__" + name);
        } else {
            ((VariableDeclarator) variable.declaration).setName("__" + name);
        }
        VariableDeclarator array = new VariableDeclarator(type == null ? new VarType() : new ArrayType(type.clone()), name,
                                                          arrayOf(type, new NameExpr("__" + name)));
        body.asBlockStmt().getStatements().addFirst(new ExpressionStmt(new VariableDeclarationExpr(array)));
        return true;
    }

    private static Expression arrayOf(Type type, Expression value) {
        if (type == null) {
            return new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "arrayOf", NodeList.nodeList(value));
        }
        ArrayInitializerExpr values = new ArrayInitializerExpr();
        if (value != null) {
            values.getValues().add(value);
            value.setParentNode(values);
        }
        // Java cannot create an array of a type with arguments.
        Type element = type.clone();
        element.findAll(ClassOrInterfaceType.class).forEach(ClassOrInterfaceType::removeTypeArguments);
        if (value != null) {
            ArrayCreationExpr creation = new ArrayCreationExpr(element);
            creation.setInitializer(values);
            return creation;
        }
        NodeList<ArrayCreationLevel> levels = NodeList.nodeList(new ArrayCreationLevel(1));
        for (int i = 0; i < type.getArrayLevel(); i++) {
            levels.add(new ArrayCreationLevel());
        }
        return new ArrayCreationExpr(element.getElementType(), levels, null);
    }
}
