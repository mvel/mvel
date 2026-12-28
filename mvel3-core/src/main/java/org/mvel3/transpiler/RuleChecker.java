package org.mvel3.transpiler;

import com.github.javaparser.Position;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.stmt.*;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters;
import com.github.javaparser.ast.nodeTypes.modifiers.NodeWithStaticModifier;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.TypeParameter;
import com.github.javaparser.ast.type.WildcardType;
import org.mvel3.MVELCompilationException;
import org.mvel3.MvelTypeExtractor;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.parser.ast.expr.AbstractContextStatement;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.LocalEnumDeclarationStmt;
import org.mvel3.parser.ast.expr.OOPathExpr;
import org.mvel3.parser.ast.expr.RangeExpr;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.mveltojavaparser.expressions.BinaryOperatorExpressionConverter;
import org.mvel3.parser.antlr4.mveltojavaparser.expressions.PowerExpressionConverter;

import java.util.Collections;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reports what javac reports for compiled code, for code that is interpreted: variables that are declared twice, not
 * declared, not set or final, a statement that is only a value, a loop that never runs, and types that exclude each
 * other. It only looks at names and at the types that are written down. Whether a method exists, for instance, is
 * found when the code runs.
 */
public final class RuleChecker {

    /** What is known about the names that the code does not declare. */
    public interface Names {
        /** The class of that name, or null if there is none. */
        Class<?> findClass(String name);

        /** Whether it is the name of an imported constant. */
        boolean isConstant(String name);

        /** Whether every type can be found, so that any other name of a type is an error. */
        boolean areTypesKnown();

        /** The names as the imports give them. */
        static Names of(Set<String> imports, Set<String> staticImports, ClassLoader classLoader, boolean areTypesKnown) {
            Set<String> all = new HashSet<>(imports);
            all.addAll(staticImports);
            EvalContext context = new EvalContext(new HashMap<>(), List.of(), all);
            if (classLoader != null) {context.withClassLoader(classLoader);}
            Map<String, Class<?>> found = new HashMap<>(); // null for the names of variables, which are looked up often
            return new Names() {
                @Override
                public Class<?> findClass(String name) {
                    if (!found.containsKey(name)) {
                        Class<?> type = null;
                        try {
                            type = context.resolveClass(name);
                        } catch (IllegalArgumentException e) {
                            // not a class
                        }
                        found.put(name, type);
                    }
                    return found.get(name);
                }

                @Override
                public boolean isConstant(String name) {
                    return staticImports.stream().anyMatch(imported -> imported.endsWith("." + name) || imported.endsWith(".*")
                            && hasField(findClass(imported.substring(0, imported.length() - 2)), name));
                }

                @Override
                public boolean areTypesKnown() {
                    return areTypesKnown;
                }
            };
        }

        private static boolean hasField(Class<?> type, String name) {
            return type != null && Arrays.stream(type.getFields()).anyMatch(field -> field.getName().equals(name));
        }
    }

    private static final class Variable {
        final boolean isFinal;
        final Class<?> type;
        /** The type with its arguments, where more is known than the name of the type. */
        java.lang.reflect.Type genericType;
        boolean isStatic;
        /** The value of a final boolean that is known before the code runs, or null. */
        Boolean constant;
        /** Whether it is a field of a class in the script. */
        boolean isField;

        Variable(boolean isFinal, Class<?> type) {
            this.isFinal = isFinal;
            this.type    = type;
            this.genericType = type;
        }

        Variable withGeneric(java.lang.reflect.Type genericType) {
            this.genericType = genericType == OperandRules.Null.class ? Object.class : genericType; // for 'x = null'
            return this;
        }
    }

    private static final class Scope {
        final Scope                 parent;
        final Map<String, Variable> variables = new HashMap<>();
        /** The local classes and the type parameters. */
        final Set<String> types = new HashSet<>();
        final Set<String> innerTypes = new HashSet<>();
        /** The types that the script declares. */
        final Map<String, TypeDeclaration<?>> scriptTypes = new HashMap<>();
        /** Whether this is in a static method or a record, from which the variables around it cannot be used. */
        boolean isStatic;
        /** The class that this is the body of, or null. */
        ClassBody body;
        /** The local classes that can be extended. */
        final Map<String, ClassOrInterfaceDeclaration> classes = new HashMap<>();
        /** Whether names from outside may be declared again, as in the methods of a class. */
        final boolean isClass;
        /** Whether a name that is not known may be a property or an inherited field. */
        final boolean hasOtherNames;

        Scope(Scope parent, boolean isClass, boolean hasOtherNames) {
            this.parent        = parent;
            this.isClass       = isClass;
            this.hasOtherNames = hasOtherNames || parent != null && parent.hasOtherNames;
        }

        Variable find(String name) {
            Variable variable = variables.get(name);
            return variable != null || parent == null ? variable : parent.find(name);
        }

        /** Whether the code here is static while the variable belongs to an object, or to the script. */
        boolean isOutOfReach(String name) {
            boolean isInStatic = false;
            for (Scope s = this; s != null; s = s.parent) {
                Variable variable = s.variables.get(name);
                if (variable != null) {return isInStatic && !variable.isStatic;}
                isInStatic |= s.isStatic;
            }
            return false;
        }

        /** Whether the code here is static while the name is that of a local class, which can use what is around it. */
        boolean isClassOutOfReach(String name) {
            boolean isInStatic = false;
            for (Scope s = this; s != null; s = s.parent) {
                if (s.types.contains(name)) {return isInStatic && s.innerTypes.contains(name);}
                isInStatic |= s.isStatic;
            }
            return false;
        }

        ClassOrInterfaceDeclaration findClass(String name) {
            return classes.containsKey(name) ? classes.get(name) : types.contains(name) || parent == null ? null : parent.findClass(name);
        }

        /** Whether this is static code of the class around it, where there is no object. */
        boolean isWithoutObject() {
            for (Scope s = this; s != null && s.body == null; s = s.parent) {
                if (s.isStatic) {return true;}
            }
            return false;
        }

        /** The innermost body of a class, or null. */
        Scope findBody() {
            return body != null || parent == null ? this : parent.findBody();
        }

        TypeDeclaration<?> findDeclared(String name) {
            return types.contains(name) ? scriptTypes.get(name) : parent == null ? null : parent.findDeclared(name);
        }

        void declare(TypeDeclaration<?> type) {
            types.add(type.getNameAsString());
            scriptTypes.put(type.getNameAsString(), type);
            if (!isStatic(type)) {innerTypes.add(type.getNameAsString());}
            if (type instanceof ClassOrInterfaceDeclaration declaration) {classes.put(type.getNameAsString(), declaration);}
        }

        boolean isType(String name) {
            return types.contains(name) || parent != null && parent.isType(name);
        }

        boolean isDeclared(String name) {
            return variables.containsKey(name) || !isClass && parent != null && parent.isDeclared(name);
        }
    }

    /**
     * @param members    what is declared in the class
     * @param parentType the type that it extends or implements, or null
     * @param parent     the class that it extends if that is declared in the script too, or null
     */
    private record ClassBody(List<BodyDeclaration<?>> members, ClassOrInterfaceType parentType, ClassOrInterfaceDeclaration parent) {}

    /** The variables without a value after a condition that was true, and after one that was false. */
    private record Unset(Set<Variable> ifTrue, Set<Variable> ifFalse) {}

    private final String  expression;
    private final Names   names;
    private final boolean areNamesKnown;
    private final Node    result;

    private boolean isOnlyForUnset;
    /** Whether this is in the branch of an if that a constant condition rules out, where Java counts every variable as not assigned. */
    private boolean isNeverRun;
    private Scope scope;
    /** The variables that may have no value yet. After a return it is empty, as nothing can go wrong there. */
    private Set<Variable> unset = new HashSet<>();
    /** The fields that are declared further down than the initializer that is checked. */
    private Set<Variable> laterFields = Set.of();
    private final Map<Node, Set<Variable>> unsetAtBreak = new java.util.IdentityHashMap<>();

    /** The parts of the ANTLR tree that add something to a text. */
    private final Set<Object> textAdditions = Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private RuleChecker(String expression, Names names, boolean areNamesKnown, Node result) {
        this.expression    = expression;
        this.names         = names;
        this.areNamesKnown = areNamesKnown;
        this.result        = result;
    }

    /** Checks only that each statement does something, or is the last one and so the result. */
    static void checkStatements(BlockStmt code, String expression, boolean hasResult) {
        RuleChecker checker = new RuleChecker(expression, null, false, hasResult ? code : null);
        code.findAll(ExpressionStmt.class).forEach(checker::checkIsStatement);
    }

    private static String textOf(Expression expr) {
        return PrintUtil.printNode(expr);
    }

    private void checkIsStatement(ExpressionStmt stmt) {
        if (isOnlyValue(stmt.getExpression()) && !isResult(stmt)) {
            throw error("Not a statement: " + textOf(stmt.getExpression()), stmt);
        }
    }

    /**
     * @param code          the whole code
     * @param inputs        the variables that are passed in, with their types
     * @param areNamesKnown whether the inputs are all there are, so that any other name is an error
     * @param hasResult     whether the value of the last statement is the result of the code
     * @throws MVELCompilationException for the first error
     */
    public static Set<Object> check(BlockStmt code, String expression, Map<String, org.mvel3.Type<?>> inputs, Names names,
                             boolean areNamesKnown, boolean hasResult) {
        VariableAnalyser analyser = new VariableAnalyser(inputs.keySet());
        code.accept(analyser, null);

        RuleChecker checker = new RuleChecker(expression, names, areNamesKnown, hasResult ? code : null);
        Scope all = new Scope(null, true, false);
        checker.scope = all;
        inputs.forEach((name, type) -> all.variables.put(name, new Variable(false, type.getClazz())));
        analyser.getUsed().forEach(name -> all.variables.get(name).withGeneric(checker.genericOf(inputs.get(name))));
        // Only an input that the code uses becomes a variable of the generated method, whose name is taken then.
        checker.scope = new Scope(all, true, false);
        analyser.getUsed().forEach(name -> checker.scope.variables.put(name, all.variables.get(name)));
        code.getStatements().forEach(checker::statement);
        return checker.textAdditions;
    }

    /** Only reports variables that may have no value where they are read. */
    static void checkUnset(BlockStmt code) {
        Names none = new Names() {
            @Override
            public Class<?> findClass(String name) {
                return null;
            }

            @Override
            public boolean isConstant(String name) {
                return false;
            }

            @Override
            public boolean areTypesKnown() {
                return false;
            }
        };
        RuleChecker checker = new RuleChecker("", none, false, code);
        checker.isOnlyForUnset = true;
        checker.scope = new Scope(null, false, false);
        code.getStatements().forEach(checker::statement);
    }

    // ---- scopes

    private void inScope(Runnable code) {
        inScope(false, false, code);
    }

    private void inScope(boolean isClass, boolean hasOtherNames, Runnable code) {
        Scope outer = scope;
        scope = new Scope(outer, isClass, hasOtherNames);
        try {
            code.run();
        } finally {
            scope = outer;
        }
    }

    private Variable declare(Node node, String name, boolean isFinal, Type type) {
        Variable variable = declare(node, name, isFinal, typeOf(type));
        return variable == null ? null : variable.withGeneric(genericOf(type));
    }

    private Variable declare(Node node, String name, boolean isFinal, Class<?> type) {
        if (name.equals("_")) {return null;}
        if (scope.isDeclared(name)) {
            throw error("Variable " + name + " is already defined", node);
        }
        Variable variable = new Variable(isFinal, type);
        scope.variables.put(name, variable);
        return variable;
    }

    // ---- statements

    static String notDeclared(String name) {
        return "Variable " + name + " is not declared";
    }

    /** Whether names in it can be other than variables: the tag in <code>x#Tag#</code>, or a property in <code>person{ age = 5 }</code>. */
    private static boolean hasOwnNames(Expression expr) {
        return expr instanceof OOPathExpr || expr instanceof InfixOperatorExpr
               || !expr.getClass().getName().startsWith("com.github.javaparser");
    }

    /**
     * Declares the variables that get their first value inside an expression of the statement, as in
     * <code>if ((x = next()) > 3)</code>. The compiled code declares them before the statement.
     */
    private void declareAssigned(Node node, boolean isWholeStatement) {
        if (node instanceof LambdaExpr || node instanceof Statement || node instanceof BodyDeclaration || node instanceof SwitchEntry
            || node instanceof Expression expr && hasOwnNames(expr)) {
            return;
        }
        if (node instanceof AssignExpr assign && !isWholeStatement && assign.getOperator() == AssignExpr.Operator.ASSIGN
            && isName(assign.getTarget()) && scope.find(nameOf(assign.getTarget())) == null && !isVariableOfLoop(assign)) {
            Variable variable = new Variable(false, typeOf(assign.getValue())).withGeneric(valueType(assign.getValue()));
            scope.variables.put(nameOf(assign.getTarget()), variable);
            unset.add(variable);
        }
        node.getChildNodes().forEach(child -> declareAssigned(child, false));
    }

    /** Whether the head of the loop around it declares the variable, as in <code>for (int i = 0; i < 3; i = i + 1)</code>. */
    private static boolean isVariableOfLoop(AssignExpr assign) {
        String name = nameOf(assign.getTarget());
        return assign.findAncestor(Statement.class).filter(ForStmt.class::isInstance).map(ForStmt.class::cast).stream()
                     .flatMap(loop -> loop.getInitialization().stream()).filter(VariableDeclarationExpr.class::isInstance)
                     .flatMap(first -> ((VariableDeclarationExpr) first).getVariables().stream())
                     .anyMatch(variable -> variable.getNameAsString().equals(name));
    }

    private void statement(Statement stmt) {
        Node parent = stmt.getParentNode().orElse(null);
        boolean isValue = parent instanceof LambdaExpr && !stmt.isBlockStmt()
                          || parent instanceof SwitchEntry entry && entry.getType() == SwitchEntry.Type.EXPRESSION
                             && entry.getParentNode().orElse(null) instanceof SwitchExpr owner
                             && !(owner.getParentNode().orElse(null) instanceof ExpressionStmt); // which has no place for a declaration
        if (!scope.hasOtherNames && !isValue && !(stmt instanceof AbstractContextStatement)) {
            for (Node child : stmt.getChildNodes()) {
                if (child instanceof Expression) {declareAssigned(child, stmt instanceof ExpressionStmt);}
            }
        }
        if (stmt instanceof BlockStmt block) {
            inScope(() -> block.getStatements().forEach(this::statement));
        } else if (stmt instanceof ExpressionStmt expressionStmt) {
            if (!isOnlyForUnset) {
                checkIsStatement(expressionStmt);
            }
            expression(expressionStmt.getExpression());
        } else if (stmt instanceof IfStmt ifStmt) {
            inScope(() -> { // of a pattern in the condition
                Unset condition = test(ifStmt.getCondition());
                Boolean constant = constantOf(ifStmt.getCondition());
                unset = new HashSet<>(condition.ifTrue());
                inBranch(Boolean.FALSE.equals(constant), ifStmt.getThenStmt());
                Set<Variable> afterThen = unset;
                unset = new HashSet<>(condition.ifFalse());
                ifStmt.getElseStmt().ifPresent(other -> inBranch(Boolean.TRUE.equals(constant), other));
                unset.addAll(afterThen);
            });
            if (Reachability.isEnd(ifStmt.getThenStmt())) { // 'if (!(x instanceof String s)) {return;}' leaves s
                ifStmt.getCondition().findAll(TypePatternExpr.class).forEach(pattern -> scope.variables.putIfAbsent(
                        pattern.getNameAsString(), new Variable(false, typeOf(pattern.getType())).withGeneric(genericOf(pattern.getType()))));
            }
        } else if (stmt instanceof WhileStmt whileStmt) {
            checkRuns(whileStmt.getCondition(), stmt);
            inScope(() -> {
                Unset condition = test(whileStmt.getCondition());
                unset = new HashSet<>(condition.ifTrue());
                inScope(() -> statement(whileStmt.getBody()));
                unset = new HashSet<>(condition.ifFalse());
            });
            addBreaks(stmt);
        } else if (stmt instanceof DoStmt doStmt) {
            inScope(() -> statement(doStmt.getBody()));
            unset = new HashSet<>(test(doStmt.getCondition()).ifFalse());
            addBreaks(stmt);
        } else if (stmt instanceof ForStmt forStmt) {
            forStmt.getCompare().ifPresent(compare -> checkRuns(compare, stmt));
            inScope(() -> {
                forStmt.getInitialization().forEach(this::expression);
                Unset condition = forStmt.getCompare().map(this::test).orElseGet(() -> new Unset(new HashSet<>(unset), Set.of()));
                unset = new HashSet<>(condition.ifTrue());
                inScope(() -> statement(forStmt.getBody()));
                forStmt.getUpdate().forEach(this::expression);
                unset = new HashSet<>(condition.ifFalse());
            });
            addBreaks(stmt);
        } else if (stmt instanceof ForEachStmt forEachStmt) {
            expression(forEachStmt.getIterable());
            Set<Variable> before = new HashSet<>(unset);
            inScope(() -> {
                VariableDeclarationExpr variable = forEachStmt.getVariable();
                Type type = forEachStmt.getVariableDeclarator().getType();
                Variable element = declare(variable, forEachStmt.getVariableDeclarator().getNameAsString(), variable.isFinal(), type);
                if (element != null && type.isVarType()) {
                    element.genericType = GenericTypes.looped(valueType(forEachStmt.getIterable()));
                }
                inScope(() -> statement(forEachStmt.getBody()));
            });
            unset = before;
            addBreaks(stmt);
        } else if (stmt instanceof LabeledStmt labeled) {
            statement(labeled.getStatement());
            addBreaks(stmt);
        } else if (stmt instanceof SwitchStmt switchStmt) {
            switchOver(switchStmt, switchStmt.getSelector(), switchStmt.getEntries());
            addBreaks(stmt);
        } else if (stmt instanceof TryStmt tryStmt) {
            tryStatement(tryStmt);
        } else if (stmt instanceof BreakStmt breakStmt) {
            Node target = Reachability.targetOf(breakStmt);
            if (target != null) {
                unsetAtBreak.computeIfAbsent(target, key -> new HashSet<>()).addAll(unset);
            }
            unset = new HashSet<>();
        } else if (stmt instanceof YieldStmt yieldStmt) {
            expression(yieldStmt.getExpression());
            stmt.findAncestor(SwitchExpr.class).ifPresent(
                    target -> unsetAtBreak.computeIfAbsent(target, key -> new HashSet<>()).addAll(unset));
            unset = new HashSet<>();
        } else if (stmt instanceof AssertStmt assertStmt) {
            Set<Variable> before = new HashSet<>(unset);
            expression(assertStmt.getCheck());
            assertStmt.getMessage().ifPresent(this::expression);
            unset = before;
        } else if (stmt instanceof ExplicitConstructorInvocationStmt call) {
            call.getArguments().forEach(this::expression);
        } else if (stmt instanceof LocalClassDeclarationStmt local) {
            typeDeclaration(local.getClassDeclaration(), local.getClassDeclaration().getTypeParameters(), List.of(),
                            local.getClassDeclaration().getExtendedTypes());
        } else if (stmt instanceof LocalRecordDeclarationStmt local) {
            typeDeclaration(local.getRecordDeclaration(), local.getRecordDeclaration().getTypeParameters(),
                            local.getRecordDeclaration().getParameters(), List.of());
        } else if (stmt instanceof LocalEnumDeclarationStmt local) {
            typeDeclaration(local.getEnumDeclaration(), List.of(), List.of(), List.of());
        } else if (stmt instanceof AbstractContextStatement<?, ?> with) {
            expression(with.getTarget());
            inScope(false, true, () -> with.getExpressions().forEach(this::statement));
        } else {
            children(stmt);
            if (stmt.isReturnStmt() || stmt.isThrowStmt() || stmt.isContinueStmt()) {
                unset = new HashSet<>();
            }
        }
    }

    private void addBreaks(Node target) {
        Set<Variable> atBreak = unsetAtBreak.remove(target);
        if (atBreak != null) {
            unset.addAll(atBreak);
        }
    }

    private void switchOver(Node owner, Expression selector, List<SwitchEntry> entries) {
        expression(selector);
        Set<Variable> before = new HashSet<>(unset);
        Set<Variable> after  = new HashSet<>();
        unset = new HashSet<>();
        inScope(() -> {
            for (SwitchEntry entry : entries) {
                boolean isGroup = entry.getType() == SwitchEntry.Type.STATEMENT_GROUP;
                if (!isGroup) {
                    after.addAll(unset);
                    unset = new HashSet<>();
                }
                unset.addAll(before);
                Runnable body = () -> {
                    for (Expression label : entry.getLabels()) {
                        if (!isName(label)) {expression(label);} // a name can be a constant of the enum
                    }
                    entry.getGuard().ifPresent(this::expression);
                    entry.getStatements().forEach(this::statement);
                };
                if (isGroup) {
                    body.run();
                } else {
                    inScope(body);
                }
            }
        });
        unset.addAll(after);
        boolean hasDefault = entries.stream().anyMatch(entry -> entry.isDefault() || entry.getLabels().isEmpty());
        if (!hasDefault && owner instanceof SwitchStmt) {
            unset.addAll(before);
        }
    }

    private void tryStatement(TryStmt tryStmt) {
        Set<Variable> before = new HashSet<>(unset);
        inScope(() -> {
            tryStmt.getResources().forEach(this::expression);
            statement(tryStmt.getTryBlock());
        });
        Set<Variable> after = unset;
        for (CatchClause clause : tryStmt.getCatchClauses()) {
            unset = new HashSet<>(before);
            inScope(() -> {
                Parameter parameter = clause.getParameter();
                declare(parameter, parameter.getNameAsString(), parameter.isFinal() || parameter.getType().isUnionType(),
                        parameter.getType());
                statement(clause.getBody());
            });
            after.addAll(unset);
        }
        unset = after;
        tryStmt.getFinallyBlock().ifPresent(block -> {
            unset = new HashSet<>(before);
            statement(block);
            after.retainAll(unset);
            unset = after;
        });
    }

    private void checkRuns(Expression condition, Statement loop) {
        if (Boolean.FALSE.equals(constantOf(condition))) {
            throw error("Unreachable statement: the loop never runs", loop);
        }
    }

    /** Whether Java does not allow the expression as a statement. */
    static boolean isOnlyValue(Expression expr) {
        return expr instanceof LiteralExpr || expr instanceof NameExpr || expr instanceof DrlNameExpr
               || expr instanceof BinaryExpr || expr instanceof FieldAccessExpr || expr instanceof ArrayAccessExpr
               || expr instanceof ConditionalExpr || expr instanceof EnclosedExpr || expr instanceof CastExpr
               || expr instanceof InstanceOfExpr || expr instanceof ClassExpr
               || expr instanceof UnaryExpr unary && !isIncrement(unary);
    }

    private boolean isResult(Statement stmt) {
        Node parent = stmt.getParentNode().orElse(null);
        if (parent instanceof LambdaExpr || parent instanceof SwitchEntry entry && entry.getType() == SwitchEntry.Type.EXPRESSION
                                            && entry.getParentNode().orElse(null) instanceof SwitchExpr) {
            return true;
        }
        return result != null && LastValue.isLast(stmt, result);
    }

    private static boolean isIncrement(UnaryExpr unary) {
        return switch (unary.getOperator()) {
            case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> true;
            default -> false;
        };
    }

    // ---- expressions

    private void children(Node node) {
        for (Node child : new ArrayList<>(node.getChildNodes())) {
            visit(child);
        }
    }

    private void visit(Node node) {
        if (node instanceof Expression expr) {
            expression(expr);
        } else if (node instanceof Statement stmt) {
            statement(stmt);
        } else if (!(node instanceof Type || node instanceof SimpleName || node instanceof Name)) {
            children(node);
        }
    }

    private void inBranch(boolean isNeverRun, Statement branch) {
        boolean outer = this.isNeverRun;
        this.isNeverRun |= isNeverRun;
        inScope(() -> statement(branch));
        this.isNeverRun = outer;
    }

    /** The value of a condition such as !false, or null if it is only known when the code runs. */
    private Boolean constantOf(Expression condition) {
        if (condition instanceof BooleanLiteralExpr literal) {return literal.getValue();}
        if (condition instanceof EnclosedExpr enclosed) {return constantOf(enclosed.getInner());}
        if (isName(condition)) {
            Variable variable = scope.find(nameOf(condition));
            return variable == null ? null : variable.constant;
        }
        if (condition instanceof UnaryExpr unary && unary.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
            Boolean value = constantOf(unary.getExpression());
            return value == null ? null : !value;
        }
        if (condition instanceof BinaryExpr binary && (binary.getOperator() == BinaryExpr.Operator.AND || binary.getOperator() == BinaryExpr.Operator.OR)) {
            Boolean left  = constantOf(binary.getLeft());
            Boolean right = constantOf(binary.getRight());
            boolean decides = binary.getOperator() == BinaryExpr.Operator.OR; // the value of one side that decides
            return left == null || right == null ? null : left == decides || right == decides ? decides : (Boolean) !decides;
        }
        return null;
    }

    /** The condition of a statement or of <code>? :</code>. */
    private Unset test(Expression expr) {
        Unset result = condition(expr);
        refuse(OperandRules.conditionProblem(valueClass(expr)), expr);
        return result;
    }

    private Unset condition(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {
            return condition(enclosed.getInner());
        }
        if (expr instanceof BooleanLiteralExpr literal) {
            return literal.getValue() ? new Unset(new HashSet<>(unset), Set.of()) : new Unset(Set.of(), new HashSet<>(unset));
        }
        if (expr instanceof UnaryExpr unary && unary.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
            Unset inner = condition(unary.getExpression());
            checkOperand(unary);
            return new Unset(inner.ifFalse(), inner.ifTrue());
        }
        if (expr instanceof BinaryExpr binary
            && (binary.getOperator() == BinaryExpr.Operator.AND || binary.getOperator() == BinaryExpr.Operator.OR)) {
            boolean isAnd = binary.getOperator() == BinaryExpr.Operator.AND;
            Unset   left  = condition(binary.getLeft());
            unset = new HashSet<>(isAnd ? left.ifTrue() : left.ifFalse());
            Unset         right = condition(binary.getRight());
            checkOperands(binary);
            Set<Variable> both  = new HashSet<>(isAnd ? left.ifFalse() : left.ifTrue());
            both.addAll(isAnd ? right.ifFalse() : right.ifTrue());
            return isAnd ? new Unset(right.ifTrue(), both) : new Unset(both, right.ifFalse());
        }
        expression(expr);
        Boolean constant = constantOf(expr);
        return new Unset(Boolean.FALSE.equals(constant) ? Set.of() : new HashSet<>(unset), Boolean.TRUE.equals(constant) ? Set.of() : new HashSet<>(unset));
    }

    private void expression(Expression expr) {
        if (isName(expr)) {
            read(expr, nameOf(expr));
        } else if (expr instanceof VariableDeclarationExpr declaration) {
            declaration.getVariables().forEach(variable -> declare(variable, declaration.isFinal()));
        } else if (expr instanceof AssignExpr assign) {
            assign(assign);
        } else if (expr instanceof UnaryExpr unary && isIncrement(unary) && isName(unary.getExpression())) {
            read(unary.getExpression(), nameOf(unary.getExpression()));
            checkOperand(unary);
            write(unary.getExpression(), true, null);
        } else if (expr instanceof UnaryExpr unary && isIncrement(unary)) {
            children(expr);
            checkOperand(unary);
            writeOwnField(unary.getExpression());
        } else if (expr instanceof UnaryExpr unary) {
            children(expr);
            checkOperand(unary);
        } else if (expr instanceof ThisExpr || expr instanceof SuperExpr) {
            if (!isOnlyForUnset && scope.isWithoutObject()) {
                throw error(expr + " cannot be used from a static context", expr);
            }
        } else if (expr instanceof BinaryExpr binary) {
            if (binary.getOperator() == BinaryExpr.Operator.AND || binary.getOperator() == BinaryExpr.Operator.OR) {
                Unset both = condition(expr);
                unset = new HashSet<>(both.ifTrue());
                unset.addAll(both.ifFalse());
                return;
            }
            children(expr);
            checkOperands(binary);
        } else if (expr instanceof ConditionalExpr conditional) {
            Unset condition = test(conditional.getCondition());
            unset = new HashSet<>(condition.ifTrue());
            expression(conditional.getThenExpr());
            Set<Variable> afterThen = unset;
            unset = new HashSet<>(condition.ifFalse());
            expression(conditional.getElseExpr());
            unset.addAll(afterThen);
        } else if (expr instanceof SwitchExpr switchExpr) {
            switchOver(switchExpr, switchExpr.getSelector(), switchExpr.getEntries());
            addBreaks(switchExpr);
        } else if (expr instanceof LambdaExpr lambda) {
            Set<Variable> before = new HashSet<>(unset);
            inScope(() -> {
                for (int i = 0; i < lambda.getParameters().size(); i++) {
                    Parameter parameter = lambda.getParameter(i);
                    Variable  variable  = declare(parameter, parameter.getNameAsString(), parameter.isFinal(), parameter.getType());
                    if (variable != null && variable.genericType == null) {variable.genericType = parameterType(lambda, i);}
                }
                statement(lambda.getBody());
            });
            unset = before;
        } else if (expr instanceof InstanceOfExpr instanceOf) {
            expression(instanceOf.getExpression());
            checkInstanceOf(instanceOf);
        } else if (expr instanceof TypePatternExpr pattern) {
            declare(pattern, pattern.getNameAsString(), false, pattern.getType());
        } else if (expr instanceof RecordPatternExpr recordPattern) {
            recordPattern.getPatternList().forEach(this::expression);
        } else if (expr instanceof CastExpr cast) {
            checkType(cast.getType());
            expression(cast.getExpression());
        } else if (expr instanceof FieldAccessExpr access) {
            if (!isTypeOrPackage(access)) {
                expression(access.getScope());
            }
        } else if (expr instanceof MethodCallExpr call) {
            call.getScope().filter(target -> !isTypeOrPackage(target)).ifPresent(this::expression);
            call.getArguments().forEach(this::expression);
            if (!isOnlyForUnset) {checkReach(call);}
            if (call.containsData(PowerExpressionConverter.IS_POWER)) {
                refuse(OperandRules.powerProblem(valueClass(call.getArgument(0)), valueClass(call.getArgument(1))), call);
            }
            checkMethod(call);
        } else if (expr instanceof MethodReferenceExpr reference) {
            if (!(reference.getScope() instanceof TypeExpr) && !isTypeOrPackage(reference.getScope())) {
                expression(reference.getScope());
            }
        } else if (expr instanceof ObjectCreationExpr creation) {
            creation.getArguments().forEach(this::expression);
            boolean isOfObject = creation.getScope().isPresent(); // order.new Line(), whose type is known when the code runs
            creation.getScope().ifPresent(this::expression);
            if (!isOfObject) {checkType(creation.getType());}
            if (!isOfObject && !isOnlyForUnset && scope.isClassOutOfReach(creation.getType().getNameWithScope())) {
                throw error("The local class " + creation.getType() + " cannot be created from a static context", creation);
            }
            creation.getAnonymousClassBody().ifPresent(body -> classBody(body, List.of(), creation.getType(), null));
        } else if (expr instanceof RangeExpr range) {
            children(expr);
            if (range.getLeft().isPresent() && range.getRight().isPresent()) {
                refuse(OperandRules.rangeProblem(valueClass(range.getLeft().get()), valueClass(range.getRight().get())), range);
            }
        } else if (hasOwnNames(expr)) {
            inScope(false, true, () -> children(expr));
        } else {
            children(expr);
        }
    }

    private void typeDeclaration(TypeDeclaration<?> type, List<TypeParameter> parameters, List<Parameter> components,
                                 List<ClassOrInterfaceType> parents) {
        scope.declare(type);
        if (!isOnlyForUnset && (type.hasModifier(Modifier.Keyword.SEALED) || type.hasModifier(Modifier.Keyword.NON_SEALED))) {
            throw error("A class or interface in a script cannot be sealed or non-sealed, as Java allows neither in a method", type);
        }
        inScope(true, false, () -> {
            scope.isStatic = isStatic(type);
            parameters.forEach(parameter -> scope.types.add(parameter.getNameAsString()));
            parentsOf(type).forEach(this::checkType);
            parentsOf(type).forEach(parent -> checkParent(type, parent));
            ClassOrInterfaceType parent = parents.isEmpty() ? null : parents.get(0);
            if (!isOnlyForUnset && parent != null) {
                ClassOrInterfaceDeclaration extended = scope.findClass(parent.getNameWithScope());
                if (extended != null) {checkConstructors(type, extended);}
            }
            classBody(type.getMembers(), components, parent, type);
        });
    }

    private void checkParent(TypeDeclaration<?> type, ClassOrInterfaceType parent) {
        TypeDeclaration<?> declared = isOnlyForUnset ? null : findDeclared(parent.getNameWithScope());
        if (declared != null) {
            if (declared instanceof EnumDeclaration || declared instanceof RecordDeclaration) {
                throw error((declared instanceof EnumDeclaration ? "The enum " : "The record ") + parent + " cannot be extended", parent);
            }
            boolean isExtended = type instanceof ClassOrInterfaceDeclaration declaration && declaration.getExtendedTypes().contains(parent);
            boolean mustBeInterface = !isExtended || ((ClassOrInterfaceDeclaration) type).isInterface();
            if (declared.asClassOrInterfaceDeclaration().isInterface() != mustBeInterface) {
                throw error(parent + (mustBeInterface ? " is not an interface" : " is an interface, which a class implements"), parent);
            }
        }
    }

    /** The types that it extends or implements. */
    private static List<ClassOrInterfaceType> parentsOf(TypeDeclaration<?> type) {
        List<ClassOrInterfaceType> result = new ArrayList<>();
        if (type instanceof ClassOrInterfaceDeclaration declaration) {
            result.addAll(declaration.getExtendedTypes());
            result.addAll(declaration.getImplementedTypes());
        } else if (type instanceof RecordDeclaration declaration) {
            result.addAll(declaration.getImplementedTypes());
        } else if (type instanceof EnumDeclaration declaration) {
            result.addAll(declaration.getImplementedTypes());
        }
        return result;
    }

    /** The declaration in the script for a name such as <code>Order.Line</code>, or null if there is none. */
    private TypeDeclaration<?> findDeclared(String name) {
        String[]           parts = name.split("\\.");
        TypeDeclaration<?> found = scope.findDeclared(parts[0]);
        for (int i = 1; i < parts.length && found != null; i++) {
            found = memberType(found, parts[i], new HashSet<>());
        }
        return found;
    }

    private TypeDeclaration<?> memberType(TypeDeclaration<?> type, String name, Set<TypeDeclaration<?>> seen) {
        if (type == null || !seen.add(type)) {return null;}
        for (BodyDeclaration<?> member : type.getMembers()) {
            if (member instanceof TypeDeclaration<?> inner && inner.getNameAsString().equals(name)) {return inner;}
        }
        return parentsOf(type).stream().map(parent -> memberType(findDeclared(parent.getNameWithScope()), name, seen))
                              .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    /** Makes the types known that a class gets from the one that it extends. */
    private void declareInherited(TypeDeclaration<?> type, Set<TypeDeclaration<?>> seen) {
        if (type == null || !seen.add(type)) {return;}
        type.getMembers().forEach(member -> {
            if (member instanceof TypeDeclaration<?> inner && !scope.types.contains(inner.getNameAsString())) {scope.declare(inner);}
        });
        parentsOf(type).forEach(parent -> declareInherited(findDeclared(parent.getNameWithScope()), seen));
    }

    /** Whether the type cannot use the variables around it, or the object. */
    private static boolean isStatic(TypeDeclaration<?> type) {
        return !(type instanceof ClassOrInterfaceDeclaration declaration) || declaration.isInterface() || declaration.isStatic()
               || type.getParentNode().orElse(null) instanceof ClassOrInterfaceDeclaration around && around.isInterface();
    }

    /** @param type the declaration with this body, or null for an anonymous class */
    private void classBody(List<BodyDeclaration<?>> body, List<Parameter> components, ClassOrInterfaceType parent, TypeDeclaration<?> type) {
        Set<Variable> before     = new HashSet<>(unset);
        Class<?>      superclass = parent == null ? Object.class : typeOf(parent);
        List<ClassOrInterfaceType> parents = type != null ? parentsOf(type) : parent != null ? List.of(parent) : List.of();
        boolean hasOtherNames = superclass == null || parents.stream().anyMatch(other -> findDeclared(other.getNameWithScope()) != null);
        inScope(true, hasOtherNames, () -> {
            parents.forEach(other -> declareInherited(findDeclared(other.getNameWithScope()), new HashSet<>()));
            for (Class<?> c = superclass; c != null; c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if ((field.getModifiers() & (java.lang.reflect.Modifier.PUBLIC | java.lang.reflect.Modifier.PROTECTED)) != 0) {
                        scope.variables.putIfAbsent(field.getName(), inherited(field));
                    }
                }
            }
            if (superclass != null) {
                for (var field : superclass.getFields()) { // the constants of its interfaces
                    scope.variables.putIfAbsent(field.getName(), inherited(field));
                }
            }
            parents.stream().map(this::typeOf).filter(other -> other != null && other.isInterface()).forEach(other -> {
                for (var field : other.getFields()) {scope.variables.putIfAbsent(field.getName(), inherited(field));}
            });
            components.forEach(component -> scope.variables.put(component.getNameAsString(), new Variable(false, typeOf(component.getType())).withGeneric(genericOf(component.getType()))));
            boolean isInterface = type instanceof ClassOrInterfaceDeclaration declaring && declaring.isInterface();
            if (type instanceof EnumDeclaration declaring) {
                for (EnumConstantDeclaration constant : declaring.getEntries()) {
                    Variable variable = new Variable(true, null).withGeneric(OperandRules.Declared.class);
                    variable.isStatic = true;
                    variable.isField  = true;
                    if (scope.variables.put(constant.getNameAsString(), variable) != null && !isOnlyForUnset) {
                        throw error("Variable " + constant.getNameAsString() + " is already defined", constant);
                    }
                }
            }
            Map<FieldDeclaration, List<Variable>> fields       = new java.util.LinkedHashMap<>();
            Map<Variable, VariableDeclarator>     blankStatic  = new java.util.LinkedHashMap<>();
            Map<Variable, VariableDeclarator>     blankFields  = new java.util.LinkedHashMap<>();
            for (BodyDeclaration<?> member : body) {
                if (member instanceof TypeDeclaration<?> inner) {scope.declare(inner);} // known before any field or method uses it
            }
            for (BodyDeclaration<?> member : body) {
                if (member instanceof FieldDeclaration declaration) {
                    List<Variable> declared = new ArrayList<>();
                    declaration.getVariables().forEach(field -> {
                        checkType(field.getType());
                        boolean  isBlank  = declaration.isFinal() && field.getInitializer().isEmpty() && !isOnlyForUnset;
                        Variable variable = new Variable(declaration.isFinal() && (isBlank || field.getInitializer().isPresent()), typeOf(field.getType()))
                                .withGeneric(genericOf(field.getType()));
                        variable.isStatic = declaration.isStatic() || isInterface;
                        variable.isField  = true;
                        if (variable.isFinal && field.getType().toString().equals("boolean") && !isBlank) {
                            variable.constant = constantOf(field.getInitializer().get());
                        }
                        scope.variables.put(field.getNameAsString(), variable);
                        declared.add(variable);
                        if (isBlank) {(declaration.isStatic() ? blankStatic : blankFields).put(variable, field);}
                    });
                    fields.put(declaration, declared);
                }
            }
            ClassOrInterfaceDeclaration extended = parent == null ? null : scope.parent.findClass(parent.getNameWithScope());
            scope.body = new ClassBody(body, parent, extended);
            if (!isOnlyForUnset) {
                if (extended != null && extended.isFinal()) {
                    throw error("Class " + extended.getNameAsString() + " is final and cannot be extended", parent);
                }
                checkOverriding(body, extended);
            }

            Set<Variable> outerLater = laterFields;
            unset.removeIf(variable -> variable.isField); // those of a class around this one have a value when its methods run
            Set<Variable> outside = new HashSet<>(unset);
            if (type instanceof EnumDeclaration declaring) {
                for (EnumConstantDeclaration constant : declaring.getEntries()) {
                    inScope(true, false, () -> {
                        scope.isStatic = true;
                        constant.getArguments().forEach(this::expression);
                    });
                    if (!constant.getClassBody().isEmpty()) {classBody(constant.getClassBody(), List.of(), null, null);}
                }
            }
            initializers(body, true, fields, blankStatic);
            checkAssigned(blankStatic);
            unset = new HashSet<>(outside);
            initializers(body, false, fields, blankFields);
            Set<Variable> initialized = unset;
            boolean hasConstructor = false;
            for (BodyDeclaration<?> member : body) {
                if (member instanceof FieldDeclaration || member instanceof InitializerDeclaration) {continue;}
                unset = new HashSet<>(outside);
                boolean isConstructor = member instanceof ConstructorDeclaration constructor && !callsOther(constructor);
                if (isConstructor) {unset = new HashSet<>(initialized);}
                hasConstructor |= member instanceof ConstructorDeclaration;
                member(member, components);
                if (isConstructor) {checkAssigned(blankFields);}
            }
            if (!hasConstructor) {
                unset = initialized;
                checkAssigned(blankFields);
            }
            laterFields = outerLater;
        });
        unset = before;
    }

    /** Whether the constructor starts with a call of another one of the class, which sets the fields. */
    private static boolean callsOther(ConstructorDeclaration constructor) {
        return constructor.getBody().getStatements().getFirst().filter(
                first -> first instanceof ExplicitConstructorInvocationStmt call && call.isThis()).isPresent();
    }

    private void checkAssigned(Map<Variable, VariableDeclarator> blank) {
        blank.forEach((variable, field) -> {
            if (unset.contains(variable)) {
                throw error("Variable " + field.getNameAsString() + " might not have been initialized: it is final and gets no value", field);
            }
        });
    }

    /** Checks the code that gives the fields their values, which runs in the order in which it is written. */
    private void initializers(List<BodyDeclaration<?>> body, boolean isStatic, Map<FieldDeclaration, List<Variable>> fields,
                              Map<Variable, VariableDeclarator> blank) {
        laterFields = new HashSet<>();
        if (!isOnlyForUnset) {
            unset.addAll(blank.keySet());
            fields.forEach((declaration, variables) -> {
                if (declaration.isStatic() == isStatic) {laterFields.addAll(variables);}
            });
        }
        for (BodyDeclaration<?> member : body) {
            if (member instanceof FieldDeclaration field && field.isStatic() == isStatic
                || member instanceof InitializerDeclaration block && block.isStatic() == isStatic) {
                member(member, List.of());
                if (member instanceof FieldDeclaration field) {laterFields.removeAll(fields.get(field));}
            }
        }
        laterFields = Set.of();
    }

    private void member(BodyDeclaration<?> member, List<Parameter> components) {
        inScope(true, false, () -> {
            scope.isStatic = member instanceof NodeWithStaticModifier<?> modified && modified.isStatic()
                             || member instanceof InitializerDeclaration block && block.isStatic();
            if (member instanceof NodeWithTypeParameters<?> generic) {
                generic.getTypeParameters().forEach(parameter -> scope.types.add(parameter.getNameAsString()));
            }
            if (member instanceof CallableDeclaration<?> callable) {
                callable.getParameters().forEach(parameter -> checkType(parameter.getType()));
            }
            if (member instanceof FieldDeclaration field) {
                field.getVariables().forEach(variable -> {
                    variable.getInitializer().ifPresent(this::expression);
                    if (!laterFields.isEmpty()) {laterFields.remove(scope.find(variable.getNameAsString()));}
                });
            } else if (member instanceof CompactConstructorDeclaration constructor) {
                components.forEach(p -> declare(p, p.getNameAsString(), false, p.getType()));
                statement(constructor.getBody());
            } else if (member instanceof MethodDeclaration method) {
                method.getParameters().forEach(p -> declare(p, p.getNameAsString(), p.isFinal(), p.getType()));
                method.getBody().ifPresent(this::statement);
            } else if (member instanceof ConstructorDeclaration constructor) {
                constructor.getParameters().forEach(p -> declare(p, p.getNameAsString(), p.isFinal(), p.getType()));
                statement(constructor.getBody());
            } else if (member instanceof InitializerDeclaration initializer) {
                statement(initializer.getBody());
            }
        });
        if (member instanceof TypeDeclaration<?> type) {innerType(type);}
    }

    private void innerType(TypeDeclaration<?> type) {
        if (type instanceof ClassOrInterfaceDeclaration declaration) {
            typeDeclaration(type, declaration.getTypeParameters(), List.of(), declaration.isInterface() ? List.of() : declaration.getExtendedTypes());
        } else if (type instanceof RecordDeclaration declaration) {
            typeDeclaration(type, declaration.getTypeParameters(), declaration.getParameters(), List.of());
        } else if (type instanceof EnumDeclaration) {
            typeDeclaration(type, List.of(), List.of(), List.of());
        }
    }

    // ---- a class and the one it extends, if both are in the script

    private void checkConstructors(TypeDeclaration<?> type, ClassOrInterfaceDeclaration parent) {
        List<ConstructorDeclaration> all = parent.getConstructors();
        if (all.isEmpty() || all.stream().anyMatch(constructor -> constructor.getParameters().isEmpty()
                                                                  || constructor.getParameters().size() == 1 && constructor.getParameter(0).isVarArgs())) {
            return;
        }
        String reason = "The constructor of " + parent.getNameAsString() + " takes arguments, so that of " + type.getNameAsString()
                        + " has to start with super(...)";
        if (type.getConstructors().isEmpty()) {throw error(reason, type);}
        for (ConstructorDeclaration constructor : type.getConstructors()) {
            if (constructor.getBody().getStatements().getFirst().filter(Statement::isExplicitConstructorInvocationStmt).isEmpty()) {
                throw error(reason, constructor);
            }
        }
    }

    private void checkOverriding(List<BodyDeclaration<?>> body, ClassOrInterfaceDeclaration parent) {
        for (BodyDeclaration<?> member : body) {
            if (!(member instanceof MethodDeclaration method)) {continue;}
            if (method.isStatic() && method.getAnnotationByName("Override").isPresent()) {
                throw error("The static method " + method.getNameAsString() + "() overrides nothing", method);
            }
            Set<ClassOrInterfaceDeclaration> seen = new HashSet<>();
            for (var c = parent; c != null && seen.add(c); c = parentOf(c)) {
                for (MethodDeclaration other : c.getMethodsByName(method.getNameAsString())) {
                    if (!other.isPrivate() && hasSameParameters(method, other)) {checkOverriding(method, other, c.getNameAsString());}
                }
            }
        }
    }

    private ClassOrInterfaceDeclaration parentOf(ClassOrInterfaceDeclaration type) {
        return type.getExtendedTypes().isEmpty() ? null : scope.findClass(type.getExtendedTypes(0).getNameWithScope());
    }

    private static boolean hasSameParameters(MethodDeclaration method, MethodDeclaration other) {
        return method.getParameters().stream().map(p -> p.getTypeAsString() + p.isVarArgs()).toList()
                     .equals(other.getParameters().stream().map(p -> p.getTypeAsString() + p.isVarArgs()).toList());
    }

    private void checkOverriding(MethodDeclaration method, MethodDeclaration other, String owner) {
        String name = method.getNameAsString() + "()";
        if (method.isStatic() != other.isStatic()) {
            throw error(name + " cannot override " + name + " in " + owner + ": one of them is static", method);
        }
        if (other.isFinal()) {
            throw error(name + " cannot override " + name + " in " + owner + ", which is final", method);
        }
        if (visibilityOf(method) < visibilityOf(other)) {
            throw error(name + " cannot override " + name + " in " + owner + ", which can be called from more places", method);
        }
        Type type = method.getType(), otherType = other.getType();
        if (!type.equals(otherType) && (isWithoutSubtypes(type) || isWithoutSubtypes(otherType))) {
            throw error(name + " cannot override " + name + " in " + owner + ", which returns " + otherType + " and not " + type, method);
        }
    }

    private static boolean isWithoutSubtypes(Type type) {
        return type.isPrimitiveType() || type.isVoidType();
    }

    private static int visibilityOf(MethodDeclaration method) {
        return method.isPublic() ? 3 : method.isProtected() ? 2 : method.isPrivate() ? 0 : 1;
    }

    /** Reports a call without an object in static code, and one of an abstract method through super. */
    private void checkReach(MethodCallExpr call) {
        String     name   = call.getNameAsString();
        Expression target = call.getScope().orElse(null);
        if (target instanceof SuperExpr && scope.findBody().body != null) {
            Set<ClassOrInterfaceDeclaration> seen = new HashSet<>();
            for (var c = scope.findBody().body.parent(); c != null && seen.add(c); c = parentOf(c)) {
                List<MethodDeclaration> methods = c.getMethodsByName(name).stream()
                                                   .filter(method -> method.getParameters().size() == call.getArguments().size()).toList();
                if (methods.stream().anyMatch(method -> !method.isAbstract())) {return;}
                if (!methods.isEmpty()) {
                    throw error("super." + name + "() is abstract in " + c.getNameAsString(), call);
                }
            }
        }
        if (target != null) {return;}
        boolean isInStatic = false;
        for (Scope s = scope; s != null; s = s.parent) {
            isInStatic |= s.isStatic;
            if (s.body == null) {continue;}
            List<MethodDeclaration> methods = s.body.members().stream().filter(MethodDeclaration.class::isInstance).map(MethodDeclaration.class::cast)
                                                    .filter(method -> method.getNameAsString().equals(name)).toList();
            if (s.body.parentType() != null) {return;} // which may have the method, or another one of this name
            if (!methods.isEmpty()) {
                if (isInStatic && methods.stream().noneMatch(MethodDeclaration::isStatic)) {
                    throw error("The method " + name + "(), which is not static, cannot be called from a static context", call);
                }
                return;
            }
        }
    }

    private static boolean isName(Expression expr) {
        return expr instanceof NameExpr || expr instanceof DrlNameExpr;
    }

    private static String nameOf(Expression expr) {
        return expr instanceof DrlNameExpr drlName ? drlName.getNameAsString() : ((NameExpr) expr).getNameAsString();
    }

    private void read(Node node, String name) {
        Variable variable = scope.find(name);
        checkReach(node, name);
        if (variable != null) {
            if (laterFields.contains(variable)) {
                throw error("Illegal forward reference: " + name + " gets its value later", node);
            }
            if (unset.contains(variable)) {
                throw error("Variable " + name + " might not have been initialized", node);
            }
            return;
        }
        if (areNamesKnown && !scope.hasOtherNames && !name.equals("_") && !scope.isType(name) && !names.isConstant(name)
            && names.findClass(name) == null) {
            throw error("Undefined variable: " + name, node);
        }
    }

    private static Variable inherited(java.lang.reflect.Field field) {
        Variable variable = new Variable(false, field.getType()).withGeneric(field.getGenericType() instanceof java.lang.reflect.TypeVariable<?> ? null : field.getGenericType());
        variable.isStatic = java.lang.reflect.Modifier.isStatic(field.getModifiers());
        return variable;
    }

    private void checkReach(Node node, String name) {
        if (!isOnlyForUnset && scope.isOutOfReach(name)) {
            throw error("The variable " + name + ", which is not static, cannot be used from a static context", node);
        }
    }

    /** @param value the value, if this may declare the variable */
    private void write(Expression target, boolean isRead, Expression value) {
        String   name     = nameOf(target);
        Variable variable = scope.find(name);
        if (variable == null) {
            if (!isRead && !scope.hasOtherNames) {
                if (areNamesKnown && !(target.getParentNode().flatMap(Node::getParentNode).orElse(null) instanceof ExpressionStmt)) {
                    throw error(notDeclared(name), target);
                }
                scope.variables.put(name, new Variable(false, typeOf(value)).withGeneric(valueType(value))); // the assignment declares it
            }
            return;
        }
        checkReach(target, name);
        if (variable.isFinal && !isOnlyForUnset && !isNeverRun && !scope.hasOtherNames && !unset.contains(variable)) {
            throw error("Cannot assign a value to final variable " + name, target);
        }
        unset.remove(variable);
    }

    private void declare(VariableDeclarator declarator, boolean isFinal) {
        checkType(declarator.getType());
        // The name is known in its own initializer, though it has no value there.
        Class<?> type     = declarator.getType().isVarType()
                            ? declarator.getInitializer().map(this::typeOf).orElse(null)
                            : typeOf(declarator.getType());
        Variable variable = declare(declarator, declarator.getNameAsString(), isFinal, type);
        if (variable != null) {
            variable.genericType = declarator.getType().isVarType() ? declarator.getInitializer().map(this::valueType).orElse(null)
                                                                    : genericOf(declarator.getType());
            unset.add(variable);
        }
        if (declarator.getInitializer().isPresent()) {
            expression(declarator.getInitializer().get());
            unset.remove(variable);
            if (variable != null && isFinal && (type == boolean.class || declarator.getType().toString().equals("boolean"))) {
                variable.constant = constantOf(declarator.getInitializer().get());
            }
        }
    }

    private void assign(AssignExpr assign) {
        boolean isCompound = assign.getOperator() != AssignExpr.Operator.ASSIGN;
        if (!isName(assign.getTarget())) {
            expression(assign.getTarget());
            expression(assign.getValue());
            checkOperands(assign);
            writeOwnField(assign.getTarget());
            return;
        }
        if (isCompound) {
            read(assign.getTarget(), nameOf(assign.getTarget()));
        }
        expression(assign.getValue());
        checkOperands(assign);
        write(assign.getTarget(), isCompound, assign.getValue());
    }

    /** For a field that is assigned as <code>this.count</code>. */
    private void writeOwnField(Expression target) {
        if (isOnlyForUnset || !(target instanceof FieldAccessExpr access) || !(access.getScope() instanceof ThisExpr self) || self.getTypeName().isPresent()) {
            return;
        }
        Variable variable = scope.findBody().variables.get(access.getNameAsString());
        if (variable == null || !variable.isField) {return;}
        if (variable.isFinal && !isNeverRun && !unset.contains(variable)) {
            throw error("Cannot assign a value to final variable " + access.getNameAsString(), target);
        }
        unset.remove(variable);
    }

    /** Whether it is a name such as java.util.List, or only the start of one that ends further out. */
    private boolean isTypeOrPackage(Expression expr) {
        String text = MvelTypeExtractor.qualifiedName(expr);
        if (text == null || scope.find(text.contains(".") ? text.substring(0, text.indexOf('.')) : text) != null) {
            return false;
        }
        if (scope.isType(text) || findDeclared(text) != null) {return true;}
        Expression name = expr;
        while (names.findClass(MvelTypeExtractor.qualifiedName(name)) == null) {
            if (!(name.getParentNode().orElse(null) instanceof FieldAccessExpr access) || access.getScope() != name) {
                return false;
            }
            name = access;
        }
        return true;
    }

    // ---- types

    /** Reports the name of a class that does not exist. */
    private void checkType(Type type) {
        if (!areNamesKnown || !names.areTypesKnown()) {return;}
        if (type instanceof ClassOrInterfaceType named) {
            String name = named.getNameWithScope();
            if (!scope.isType(name) && findDeclared(name) == null && names.findClass(name) == null) {
                throw error("Cannot find class " + name, type);
            }
            named.getTypeArguments().ifPresent(arguments -> arguments.forEach(this::checkType));
        } else if (type.isArrayType()) {
            checkType(type.asArrayType().getComponentType());
        }
    }

    private Class<?> typeOf(Type type) {
        if (type.isVarType() || type.isUnknownType() || type.isUnionType()) {return null;}
        String name = type instanceof ClassOrInterfaceType named ? named.getNameWithScope() : type.asString();
        if (scope.isType(name) || findDeclared(name) != null) {return null;}
        return type instanceof ClassOrInterfaceType || type.isPrimitiveType() ? names.findClass(name) : null;
    }

    private java.lang.reflect.Type genericOf(org.mvel3.Type<?> type) {
        if (type.getGenerics() == null || type.getGenerics().isEmpty()) {return type.getClazz();}
        var parsed = new Antlr4MvelParser().parseType("T" + type.getGenerics());
        java.lang.reflect.Type[] arguments = new java.lang.reflect.Type[type.getClazz().getTypeParameters().length];
        parsed.getResult().filter(ClassOrInterfaceType.class::isInstance).map(ClassOrInterfaceType.class::cast)
              .flatMap(ClassOrInterfaceType::getTypeArguments).ifPresent(types -> {
                  for (int i = 0; i < Math.min(arguments.length, types.size()); i++) {arguments[i] = genericOf(types.get(i));}
              });
        return GenericTypes.of(type.getClazz(), arguments);
    }

    /** The type with its arguments. */
    private java.lang.reflect.Type genericOf(Type type) {
        if (type.isArrayType()) {
            Class<?> component = GenericTypes.classOf(genericOf(type.asArrayType().getComponentType()));
            return component == null ? null : component.arrayType();
        }
        if (type instanceof ClassOrInterfaceType named && findDeclared(named.getNameWithScope()) != null) {return OperandRules.Declared.class;}
        Class<?> raw = typeOf(type);
        if (raw == null || !(type instanceof ClassOrInterfaceType named) || named.getTypeArguments().isEmpty()) {return raw;}
        java.lang.reflect.Type[] arguments = named.getTypeArguments().get().stream().map(
                argument -> argument instanceof WildcardType wildcard ? wildcard.getExtendedType().map(this::genericOf).orElse(Object.class)
                                                                      : genericOf(argument)).toArray(java.lang.reflect.Type[]::new);
        return GenericTypes.of(raw, arguments.length > 0 ? arguments : new java.lang.reflect.Type[raw.getTypeParameters().length]);
    }

    private Class<?> valueClass(Expression expr) {
        return GenericTypes.classOf(valueType(expr));
    }

    /** As {@link #typeOf(Expression)}, but it also looks into the classes, for the types of properties, methods and elements. */
    private java.lang.reflect.Type valueType(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {return valueType(enclosed.getInner());}
        if (expr instanceof NullLiteralExpr) {return OperandRules.Null.class;}
        if (expr instanceof BigDecimalLiteralExpr) {return java.math.BigDecimal.class;}
        if (expr instanceof BigIntegerLiteralExpr) {return java.math.BigInteger.class;}
        if (expr instanceof TextBlockLiteralExpr) {return String.class;}
        if (expr instanceof CastExpr cast) {return genericOf(cast.getType());}
        if (expr instanceof ObjectCreationExpr creation && creation.getAnonymousClassBody().isEmpty()) {return genericOf(creation.getType());}
        if (expr instanceof ArrayCreationExpr array) {return genericOf(array.createdType());}
        if (expr instanceof AssignExpr assign) {return valueType(assign.getTarget());}
        if (expr instanceof BinaryExpr binary) {return resultOf(binary.getOperator(), valueClass(binary.getLeft()), valueClass(binary.getRight()));}
        if (expr instanceof UnaryExpr unary) {
            if (unary.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
                return isBoolean(valueClass(unary.getExpression())) ? boolean.class : null;
            }
            return isIncrement(unary) ? valueType(unary.getExpression())
                                      : GenericTypes.calculated(valueClass(unary.getExpression()), int.class, false);
        }
        if (expr instanceof ConditionalExpr conditional) {
            java.lang.reflect.Type then = valueType(conditional.getThenExpr());
            return then != null && then != OperandRules.Null.class && then.equals(valueType(conditional.getElseExpr())) ? then : null;
        }
        if (isName(expr)) {
            Variable variable = scope.hasOtherNames ? null : scope.find(nameOf(expr)); // else it may be a property
            return variable == null ? null : variable.genericType;
        }
        if (expr.getClass() == FieldAccessExpr.class) {
            FieldAccessExpr access = (FieldAccessExpr) expr;
            String          owned  = MvelTypeExtractor.qualifiedName(access.getScope());
            if (owned != null && scope.find(owned) == null && findDeclared(owned) instanceof EnumDeclaration declared) {
                boolean isConstant = declared.getEntries().stream().anyMatch(entry -> entry.getNameAsString().equals(access.getNameAsString()));
                return isConstant ? OperandRules.Declared.class : null;
            }
            Class<?>        owner  = classNamed(access.getScope());
            return owner != null ? GenericTypes.field(owner, access.getNameAsString())
                                 : GenericTypes.property(valueType(access.getScope()), access.getNameAsString());
        }
        if (expr.getClass() == MethodCallExpr.class && ((MethodCallExpr) expr).getScope().isPresent()) {
            MethodCallExpr call  = (MethodCallExpr) expr;
            Class<?>       owner = classNamed(call.getScope().get());
            return GenericTypes.method(owner != null ? owner : valueType(call.getScope().get()), call.getNameAsString(), call.getArguments().size());
        }
        if (expr instanceof ArrayAccessExpr access) {return GenericTypes.element(valueType(access.getName()));}
        return typeOf(expr);
    }

    /** The type that the parameter of a lambda gets from the method that it is passed to, as in <code>names.forEach(name -> ...)</code>. */
    private java.lang.reflect.Type parameterType(LambdaExpr lambda, int index) {
        if (!(lambda.getParentNode().orElse(null) instanceof MethodCallExpr call) || call.getClass() != MethodCallExpr.class || call.getScope().isEmpty()
            || classNamed(call.getScope().get()) != null) {
            return null;
        }
        return GenericTypes.lambdaParameter(valueType(call.getScope().get()), call.getNameAsString(), call.getArguments().size(),
                                            call.getArguments().indexOf(lambda), lambda.getParameters().size(), index);
    }

    /** The class if the expression is the name of one, or null. */
    private Class<?> classNamed(Expression expr) {
        String name = MvelTypeExtractor.qualifiedName(expr);
        return name == null || scope.hasOtherNames || scope.isType(name) || scope.find(name.contains(".") ? name.substring(0, name.indexOf('.')) : name) != null
               ? null : names.findClass(name);
    }

    private static Class<?> resultOf(BinaryExpr.Operator operator, Class<?> left, Class<?> right) {
        return switch (operator) {
            case EQUALS, NOT_EQUALS, LESS, LESS_EQUALS, GREATER, GREATER_EQUALS -> boolean.class;
            case AND, OR -> isBoolean(left) && isBoolean(right) ? boolean.class : null;
            case BINARY_AND, BINARY_OR, XOR -> isBoolean(left) && isBoolean(right) ? boolean.class : GenericTypes.calculated(left, right, false);
            case LEFT_SHIFT, SIGNED_RIGHT_SHIFT, UNSIGNED_RIGHT_SHIFT -> GenericTypes.calculated(left, right, true);
            case PLUS -> left == String.class || right == String.class ? String.class : GenericTypes.calculated(left, right, false);
            default -> GenericTypes.calculated(left, right, false);
        };
    }

    private static boolean isBoolean(Class<?> type) {
        return type == boolean.class || type == Boolean.class;
    }

    /** The type of the expression, or null if it takes more than the names and types in the code to know it. */
    private Class<?> typeOf(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {return typeOf(enclosed.getInner());}
        if (expr instanceof BooleanLiteralExpr || expr instanceof InstanceOfExpr) {return boolean.class;}
        if (expr instanceof IntegerLiteralExpr) {return int.class;}
        if (expr instanceof LongLiteralExpr) {return long.class;}
        if (expr instanceof DoubleLiteralExpr) {return double.class;}
        if (expr instanceof CharLiteralExpr) {return char.class;}
        if (expr instanceof StringLiteralExpr) {return String.class;}
        if (expr instanceof CastExpr cast) {return typeOf(cast.getType());}
        if (expr instanceof ObjectCreationExpr creation && creation.getAnonymousClassBody().isEmpty()) {
            return typeOf(creation.getType());
        }
        if (expr instanceof UnaryExpr unary && unary.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
            return boolean.class;
        }
        if (expr instanceof BinaryExpr binary) {
            return switch (binary.getOperator()) {
                case EQUALS, NOT_EQUALS, LESS, LESS_EQUALS, GREATER, GREATER_EQUALS -> boolean.class;
                default -> null;
            };
        }
        if (isName(expr)) {
            Variable variable = scope.find(nameOf(expr));
            return variable == null ? null : variable.type;
        }
        return null;
    }

    private void refuse(String problem, Node node) {
        if (problem != null && !isOnlyForUnset) {throw error(problem, node);}
    }

    private void addsText(Expression addition) {
        if (addition.containsData(BinaryOperatorExpressionConverter.SOURCE)) {textAdditions.add(addition.getData(BinaryOperatorExpressionConverter.SOURCE));}
    }

    private void checkOperands(BinaryExpr binary) {
        Class<?> left  = valueClass(binary.getLeft());
        Class<?> right = valueClass(binary.getRight());
        refuse(OperandRules.problem(binary.getOperator(), left, right), binary);
        if (binary.getOperator() == BinaryExpr.Operator.PLUS && (left == String.class || right == String.class)) {addsText(binary);}
    }

    private void checkOperands(AssignExpr assign) {
        Class<?> target = valueClass(assign.getTarget());
        if (assign.getOperator() != AssignExpr.Operator.ASSIGN && !isOnlyForUnset && valueClass(assign.getValue()) == String.class
            && (target == Character.class || target == Byte.class || target == Short.class)) { // the sum is an int, which javac does not box
            throw error("Cannot assign the result of " + assign.getOperator().asString() + " with a text to " + target.getSimpleName(), assign);
        }
        assign.getOperator().toBinaryOperator().ifPresent(operator -> refuse(
                OperandRules.compoundProblem(operator, valueClass(assign.getTarget()), valueClass(assign.getValue())), assign));
        if (assign.getOperator() == AssignExpr.Operator.PLUS && (target == String.class || target != null && !OperandRules.isNumber(target)
                                                                 && valueClass(assign.getValue()) == String.class)) {addsText(assign);}
    }

    private void checkOperand(UnaryExpr unary) {
        refuse(OperandRules.problem(unary.getOperator(), valueClass(unary.getExpression())), unary);
    }

    private void checkInstanceOf(InstanceOfExpr instanceOf) {
        Type type = instanceOf.getType();
        if (instanceOf.getPattern().isPresent()) {
            expression(instanceOf.getPattern().get());
        }
        checkType(type);
        if (typeOf(instanceOf.getExpression()) == Object.class && type instanceof ClassOrInterfaceType named && named.getTypeArguments().isPresent()
            && named.getTypeArguments().get().stream().anyMatch(arg -> !(arg.isWildcardType() && arg.toString().equals("?")))) {
            throw error("The type arguments of " + type + " are not known when the code runs. Use "
                        + named.getNameWithScope() + " or " + named.getNameWithScope() + "<?>", instanceOf);
        }
    }

    /** A value that is declared as Object has the methods of Object, whatever it is when the code runs. */
    private void checkMethod(MethodCallExpr call) {
        Expression target = call.getScope().orElse(null);
        if (target == null) {return;}
        Class<?> type = typeOf(target);
        String   name = call.getNameAsString();
        if (type == Object.class) {
            for (var method : Object.class.getMethods()) {
                if (method.getName().equals(name)) {return;}
            }
            throw error("No method " + name + "() in Object, the declared type of " + PrintUtil.printNode(target) + ". Cast it first", call);
        }
        if (type == null || type.isPrimitive() || call.getArguments().isEmpty()) {return;}
        List<java.lang.reflect.Method> methods = new ArrayList<>();
        for (var method : type.getMethods()) {
            if (method.getName().equals(name) && (method.isVarArgs() || method.getParameterCount() == call.getArguments().size())) {
                methods.add(method);
            }
        }
        for (int i = 0; i < call.getArguments().size(); i++) {
            int index = i;
            if (!methods.isEmpty() && typeOf(call.getArgument(i)) == Object.class
                && methods.stream().noneMatch(method -> method.isVarArgs() || takesObject(method, index))) {
                throw error("Object cannot be converted to " + methods.get(0).getParameterTypes()[i].getSimpleName()
                            + ", the parameter of " + name + "(). Cast " + PrintUtil.printNode(call.getArgument(i)) + " first", call);
            }
        }
    }

    private static boolean takesObject(java.lang.reflect.Method method, int index) {
        return method.getParameterTypes()[index] == Object.class;
    }

    private MVELCompilationException error(String message, Node node) {
        Position position = node.getRange().map(range -> range.begin).orElse(new Position(0, 0));
        return new MVELCompilationException("Compilation failed: " + message, expression, position.line, position.column, message);
    }
}
