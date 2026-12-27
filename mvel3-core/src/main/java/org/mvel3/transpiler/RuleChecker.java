package org.mvel3.transpiler;

import com.github.javaparser.Position;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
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
import org.mvel3.MVELCompilationException;
import org.mvel3.MvelTypeExtractor;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.parser.ast.expr.AbstractContextStatement;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.OOPathExpr;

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
        boolean isStatic;

        Variable(boolean isFinal, Class<?> type) {
            this.isFinal = isFinal;
            this.type    = type;
        }
    }

    private static final class Scope {
        final Scope                 parent;
        final Map<String, Variable> variables = new HashMap<>();
        /** The local classes and the type parameters. */
        final Set<String> types = new HashSet<>();
        final Set<String> innerTypes = new HashSet<>();
        /** Whether this is in a static method or a record, from which the variables around it cannot be used. */
        boolean isStatic;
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

        boolean isType(String name) {
            return types.contains(name) || parent != null && parent.isType(name);
        }

        boolean isDeclared(String name) {
            return variables.containsKey(name) || !isClass && parent != null && parent.isDeclared(name);
        }
    }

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
    private final Map<Node, Set<Variable>> unsetAtBreak = new java.util.IdentityHashMap<>();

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
    public static void check(BlockStmt code, String expression, Map<String, Class<?>> inputs, Names names,
                             boolean areNamesKnown, boolean hasResult) {
        VariableAnalyser analyser = new VariableAnalyser(inputs.keySet());
        code.accept(analyser, null);

        RuleChecker checker = new RuleChecker(expression, names, areNamesKnown, hasResult ? code : null);
        Scope all = new Scope(null, true, false);
        inputs.forEach((name, type) -> all.variables.put(name, new Variable(false, type)));
        // Only an input that the code uses becomes a variable of the generated method, whose name is taken then.
        checker.scope = new Scope(all, true, false);
        analyser.getUsed().forEach(name -> checker.scope.variables.put(name, all.variables.get(name)));
        code.getStatements().forEach(checker::statement);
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
            && isName(assign.getTarget()) && scope.find(nameOf(assign.getTarget())) == null) {
            Variable variable = new Variable(false, typeOf(assign.getValue()));
            scope.variables.put(nameOf(assign.getTarget()), variable);
            unset.add(variable);
        }
        node.getChildNodes().forEach(child -> declareAssigned(child, false));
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
                Unset condition = condition(ifStmt.getCondition());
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
                        pattern.getNameAsString(), new Variable(false, typeOf(pattern.getType()))));
            }
        } else if (stmt instanceof WhileStmt whileStmt) {
            checkRuns(whileStmt.getCondition(), stmt);
            inScope(() -> {
                Unset condition = condition(whileStmt.getCondition());
                unset = new HashSet<>(condition.ifTrue());
                inScope(() -> statement(whileStmt.getBody()));
                unset = new HashSet<>(condition.ifFalse());
            });
            addBreaks(stmt);
        } else if (stmt instanceof DoStmt doStmt) {
            inScope(() -> statement(doStmt.getBody()));
            unset = new HashSet<>(condition(doStmt.getCondition()).ifFalse());
            addBreaks(stmt);
        } else if (stmt instanceof ForStmt forStmt) {
            forStmt.getCompare().ifPresent(compare -> checkRuns(compare, stmt));
            inScope(() -> {
                forStmt.getInitialization().forEach(this::expression);
                Unset condition = forStmt.getCompare().map(this::condition).orElseGet(() -> new Unset(new HashSet<>(unset), Set.of()));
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
                declare(variable, forEachStmt.getVariableDeclarator().getNameAsString(), variable.isFinal(),
                        typeOf(forEachStmt.getVariableDeclarator().getType()));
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
                        typeOf(parameter.getType()));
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
        if (condition instanceof BooleanLiteralExpr literal && !literal.getValue()) {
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
    private static Boolean constantOf(Expression condition) {
        if (condition instanceof BooleanLiteralExpr literal) {return literal.getValue();}
        if (condition instanceof EnclosedExpr enclosed) {return constantOf(enclosed.getInner());}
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

    private Unset condition(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {
            return condition(enclosed.getInner());
        }
        if (expr instanceof BooleanLiteralExpr literal) {
            return literal.getValue() ? new Unset(new HashSet<>(unset), Set.of()) : new Unset(Set.of(), new HashSet<>(unset));
        }
        if (expr instanceof UnaryExpr unary && unary.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
            Unset inner = condition(unary.getExpression());
            return new Unset(inner.ifFalse(), inner.ifTrue());
        }
        if (expr instanceof BinaryExpr binary
            && (binary.getOperator() == BinaryExpr.Operator.AND || binary.getOperator() == BinaryExpr.Operator.OR)) {
            boolean isAnd = binary.getOperator() == BinaryExpr.Operator.AND;
            Unset   left  = condition(binary.getLeft());
            unset = new HashSet<>(isAnd ? left.ifTrue() : left.ifFalse());
            Unset         right = condition(binary.getRight());
            Set<Variable> both  = new HashSet<>(isAnd ? left.ifFalse() : left.ifTrue());
            both.addAll(isAnd ? right.ifFalse() : right.ifTrue());
            return isAnd ? new Unset(right.ifTrue(), both) : new Unset(both, right.ifFalse());
        }
        expression(expr);
        return new Unset(new HashSet<>(unset), new HashSet<>(unset));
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
            write(unary.getExpression(), true, null);
        } else if (expr instanceof BinaryExpr binary) {
            if (binary.getOperator() == BinaryExpr.Operator.AND || binary.getOperator() == BinaryExpr.Operator.OR) {
                Unset both = condition(expr);
                unset = new HashSet<>(both.ifTrue());
                unset.addAll(both.ifFalse());
                return;
            }
            children(expr);
            checkComparable(binary);
        } else if (expr instanceof ConditionalExpr conditional) {
            Unset condition = condition(conditional.getCondition());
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
                lambda.getParameters().forEach(parameter -> declare(parameter, parameter.getNameAsString(), parameter.isFinal(),
                                                                    typeOf(parameter.getType())));
                statement(lambda.getBody());
            });
            unset = before;
        } else if (expr instanceof InstanceOfExpr instanceOf) {
            expression(instanceOf.getExpression());
            checkInstanceOf(instanceOf);
        } else if (expr instanceof TypePatternExpr pattern) {
            declare(pattern, pattern.getNameAsString(), false, typeOf(pattern.getType()));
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
            checkMethod(call);
        } else if (expr instanceof MethodReferenceExpr reference) {
            if (!(reference.getScope() instanceof TypeExpr) && !isTypeOrPackage(reference.getScope())) {
                expression(reference.getScope());
            }
        } else if (expr instanceof ObjectCreationExpr creation) {
            creation.getArguments().forEach(this::expression);
            checkType(creation.getType());
            if (!isOnlyForUnset && scope.isClassOutOfReach(creation.getType().getNameWithScope())) {
                throw error("The local class " + creation.getType() + " cannot be created from a static context", creation);
            }
            creation.getAnonymousClassBody().ifPresent(body -> classBody(body, List.of(), creation.getType()));
        } else if (hasOwnNames(expr)) {
            inScope(false, true, () -> children(expr));
        } else {
            children(expr);
        }
    }

    private void typeDeclaration(TypeDeclaration<?> type, List<TypeParameter> parameters, List<Parameter> components,
                                 List<ClassOrInterfaceType> parents) {
        scope.types.add(type.getNameAsString());
        if (!(type instanceof RecordDeclaration)) {
            scope.innerTypes.add(type.getNameAsString());
        }
        inScope(true, false, () -> {
            scope.isStatic = type instanceof RecordDeclaration;
            parameters.forEach(parameter -> scope.types.add(parameter.getNameAsString()));
            parents.forEach(this::checkType);
            classBody(type.getMembers(), components, parents.isEmpty() ? null : parents.get(0));
        });
    }

    private void classBody(List<BodyDeclaration<?>> body, List<Parameter> components, ClassOrInterfaceType parent) {
        Set<Variable> before     = new HashSet<>(unset);
        Class<?>      superclass = parent == null ? Object.class : typeOf(parent);
        inScope(true, superclass == null, () -> {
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
            components.forEach(component -> scope.variables.put(component.getNameAsString(), new Variable(false, typeOf(component.getType()))));
            for (BodyDeclaration<?> member : body) {
                if (member instanceof TypeDeclaration<?> type) {scope.types.add(type.getNameAsString());}
                if (member.isFieldDeclaration()) {
                    member.asFieldDeclaration().getVariables().forEach(field -> {
                        checkType(field.getType());
                        boolean isFinal = member.asFieldDeclaration().isFinal() && field.getInitializer().isPresent();
                        Variable variable = new Variable(isFinal, typeOf(field.getType()));
                        variable.isStatic = member.asFieldDeclaration().isStatic();
                        scope.variables.put(field.getNameAsString(), variable);
                    });
                }
            }
            for (BodyDeclaration<?> member : body) {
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
                        field.getVariables().forEach(variable -> variable.getInitializer().ifPresent(this::expression));
                    } else if (member instanceof CompactConstructorDeclaration constructor) {
                        components.forEach(p -> declare(p, p.getNameAsString(), false, typeOf(p.getType())));
                        statement(constructor.getBody());
                    } else if (member instanceof MethodDeclaration method) {
                        method.getParameters().forEach(p -> declare(p, p.getNameAsString(), p.isFinal(), typeOf(p.getType())));
                        method.getBody().ifPresent(this::statement);
                    } else if (member instanceof ConstructorDeclaration constructor) {
                        constructor.getParameters().forEach(p -> declare(p, p.getNameAsString(), p.isFinal(), typeOf(p.getType())));
                        statement(constructor.getBody());
                    } else if (member instanceof InitializerDeclaration initializer) {
                        statement(initializer.getBody());
                    }
                });
            }
        });
        unset = before;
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
        Variable variable = new Variable(false, field.getType());
        variable.isStatic = java.lang.reflect.Modifier.isStatic(field.getModifiers());
        return variable;
    }

    private void checkReach(Node node, String name) {
        if (!isOnlyForUnset && scope.isOutOfReach(name)) {
            throw error("The variable " + name + ", which is not static, cannot be used from a static context", node);
        }
    }

    /** @param type the type of the value, if this declares the variable */
    private void write(Expression target, boolean isRead, Class<?> type) {
        String   name     = nameOf(target);
        Variable variable = scope.find(name);
        if (variable == null) {
            if (!isRead && !scope.hasOtherNames) {
                if (areNamesKnown && !(target.getParentNode().flatMap(Node::getParentNode).orElse(null) instanceof ExpressionStmt)) {
                    throw error(notDeclared(name), target);
                }
                scope.variables.put(name, new Variable(false, type)); // the assignment declares it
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
            unset.add(variable);
        }
        if (declarator.getInitializer().isPresent()) {
            expression(declarator.getInitializer().get());
            unset.remove(variable);
        }
    }

    private void assign(AssignExpr assign) {
        boolean isCompound = assign.getOperator() != AssignExpr.Operator.ASSIGN;
        if (!isName(assign.getTarget())) {
            expression(assign.getTarget());
            expression(assign.getValue());
            return;
        }
        if (isCompound) {
            read(assign.getTarget(), nameOf(assign.getTarget()));
        }
        expression(assign.getValue());
        write(assign.getTarget(), isCompound, typeOf(assign.getValue()));
    }

    /** Whether it is a name such as java.util.List, or only the start of one that ends further out. */
    private boolean isTypeOrPackage(Expression expr) {
        String text = MvelTypeExtractor.qualifiedName(expr);
        if (text == null || scope.find(text.contains(".") ? text.substring(0, text.indexOf('.')) : text) != null) {
            return false;
        }
        if (scope.isType(text)) {return true;}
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
            if (!scope.isType(name) && names.findClass(name) == null) {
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
        if (scope.isType(name)) {return null;}
        return type instanceof ClassOrInterfaceType || type.isPrimitiveType() ? names.findClass(name) : null;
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
                case AND, OR, EQUALS, NOT_EQUALS, LESS, LESS_EQUALS, GREATER, GREATER_EQUALS -> boolean.class;
                default -> null;
            };
        }
        if (isName(expr)) {
            Variable variable = scope.find(nameOf(expr));
            return variable == null ? null : variable.type;
        }
        return null;
    }

    private static boolean isBoolean(Class<?> type) {
        return type == boolean.class || type == Boolean.class;
    }

    private static boolean isNumber(Class<?> type) {
        return type != null && (Number.class.isAssignableFrom(type) || type.isPrimitive() && type != boolean.class
                                || type == Character.class);
    }

    private void checkComparable(BinaryExpr binary) {
        switch (binary.getOperator()) {
            case EQUALS, NOT_EQUALS, LESS, LESS_EQUALS, GREATER, GREATER_EQUALS -> {
                Class<?> left  = typeOf(binary.getLeft());
                Class<?> right = typeOf(binary.getRight());
                if (isBoolean(left) && isNumber(right) || isNumber(left) && isBoolean(right)) {
                    throw error("Incomparable types: " + left.getSimpleName() + " and " + right.getSimpleName(), binary);
                }
            }
            default -> { }
        }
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
