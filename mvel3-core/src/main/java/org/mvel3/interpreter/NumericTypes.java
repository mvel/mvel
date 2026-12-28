package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Tells the primitive numeric type that an expression has before it is evaluated. A conditional converts its value to a
 * type that both branches have in common, also the value of the branch that is not evaluated: <code>small ? 1 : 2.5</code>
 * is 1.0 (JLS 15.25). So does a switch, but only where the value is not assigned or passed to something (JLS 15.28.1).
 */
final class NumericTypes {

    private static final List<Class<?>> WIDENING   = List.of(int.class, long.class, float.class, double.class);
    private static final Set<String>    ARITHMETIC = Set.of("+", "-", "*", "/", "%", "&", "|", "^");

    private final EvalContext context;

    NumericTypes(EvalContext context) {
        this.context = context;
    }

    /** The primitive type of an expression, or null if it has none, or if only its evaluation can tell. */
    Class<?> of(ParseTree expression) {
        if (expression instanceof Mvel3Parser.PrimaryExpressionContext primary) {return of(primary.primary());}
        if (expression instanceof Mvel3Parser.CastExpressionContext cast) {
            return cast.typeType().size() == 1 ? named(cast.typeType(0).getText()) : null;
        }
        if (expression instanceof Mvel3Parser.PostIncrementDecrementOperatorExpressionContext post) {return of(post.expression());}
        if (expression instanceof Mvel3Parser.UnaryOperatorExpressionContext unary) {
            Class<?> operand = of(unary.expression());
            return unary.prefix.getText().length() == 2 ? operand : promote(operand, operand);
        }
        if (expression instanceof Mvel3Parser.BinaryOperatorExpressionContext binary) {
            if (isShift(binary)) {
                Class<?> shifted = of(binary.expression(0));
                return promote(shifted, shifted);
            }
            return binary.bop != null && ARITHMETIC.contains(binary.bop.getText())
                   ? promote(of(binary.expression(0)), of(binary.expression(1)))
                   : null;
        }
        if (expression instanceof Mvel3Parser.MemberReferenceExpressionContext || expression instanceof Mvel3Parser.SquareBracketExpressionContext) {
            Class<?> type = new DeclaredTypes(context).classOf(expression);
            return type == null ? null : primitive(type);
        }
        if (expression instanceof Mvel3Parser.ExpressionSwitchContext value) {return of(value.switchExpression());}
        if (expression instanceof Mvel3Parser.SwitchExpressionContext value) {return ofSwitch(value);}
        return expression instanceof Mvel3Parser.TernaryExpressionContext conditional
               ? common(List.of(conditional.expression(1), conditional.expression(2)))
               : null;
    }

    private static boolean isShift(Mvel3Parser.BinaryOperatorExpressionContext binary) {
        return binary.bop == null; // the grammar has no single sign for it
    }

    /** The type that the values of a switch have in common. */
    private Class<?> ofSwitch(Mvel3Parser.SwitchExpressionContext value) {
        List<ParseTree> values = new ArrayList<>();
        for (Mvel3Parser.SwitchLabeledRuleContext rule : value.switchLabeledRule()) {
            Mvel3Parser.SwitchRuleOutcomeContext outcome = rule.switchRuleOutcome();
            if (rule.ARROW() != null && outcome.block() == null && outcome.blockStatement().size() == 1
                && outcome.blockStatement(0).statement() != null && outcome.blockStatement(0).statement().statementExpression != null) {
                values.add(outcome.blockStatement(0).statement().statementExpression);
            } else {
                addYielded(outcome, values);
            }
        }
        return common(values);
    }

    private static void addYielded(ParseTree tree, List<ParseTree> values) {
        if (tree instanceof Mvel3Parser.StatementContext statement && statement.YIELD() != null) {
            values.add(statement.expression(0));
        } else if (!(tree instanceof Mvel3Parser.SwitchExpressionContext || tree instanceof Mvel3Parser.LambdaBodyContext
                     || tree instanceof Mvel3Parser.ClassBodyContext)) { // these have their own
            for (int i = 0; i < tree.getChildCount(); i++) {
                addYielded(tree.getChild(i), values);
            }
        }
    }

    /** Whether something depends on the type of the expression, instead of giving it one, as what it is assigned to does. */
    static boolean isStandalone(ParseTree expression) {
        ParseTree user = expression.getParent();
        while (user instanceof Mvel3Parser.PrimaryContext || user instanceof Mvel3Parser.PrimaryExpressionContext) {
            user = user.getParent();
        }
        return user instanceof Mvel3Parser.BinaryOperatorExpressionContext || user instanceof Mvel3Parser.UnaryOperatorExpressionContext
               || user instanceof Mvel3Parser.CastExpressionContext
               || (user instanceof Mvel3Parser.LocalVariableDeclarationContext declaration && declaration.VAR() != null);
    }

    private Class<?> of(Mvel3Parser.PrimaryContext primary) {
        if (primary.literal() != null) {return primitive(literal(primary).getClass());}
        if (primary.identifier() != null) {
            String   name     = primary.identifier().getText();
            Class<?> declared = context.getStaticType(name);
            return declared == null ? declaredBefore(primary, name) : primitive(declared);
        }
        return primary.expression() != null ? of(primary.expression()) : null;
    }

    /** The type of a variable whose scope is over, or never began: one that a branch of a switch declares for itself. */
    private Class<?> declaredBefore(ParseTree user, String name) {
        for (ParseTree inner = user, block = user.getParent(); block != null; inner = block, block = block.getParent()) {
            for (int i = 0; i < block.getChildCount() && block.getChild(i) != inner; i++) {
                if (!(block.getChild(i) instanceof Mvel3Parser.BlockStatementContext statement) || statement.localVariableDeclaration() == null) {
                    continue;
                }
                Mvel3Parser.LocalVariableDeclarationContext declaration = statement.localVariableDeclaration();
                if (declaration.variableDeclarators() == null) {
                    if (declaration.identifier().size() == 1 && declaration.identifier(0).getText().equals(name)) {return of(declaration.expression());}
                } else if (declaration.variableDeclarators().variableDeclarator().stream()
                                      .anyMatch(variable -> variable.variableDeclaratorId().getText().equals(name))) {
                    return named(declaration.typeType().getText());
                }
            }
        }
        return null;
    }

    private Class<?> common(List<ParseTree> values) {
        List<Class<?>> types = new ArrayList<>();
        for (ParseTree value : values) {
            types.add(of(value));
        }
        if (types.isEmpty() || types.contains(null)) {return null;}
        if (Set.copyOf(types).size() == 1) {return types.get(0);}
        for (Class<?> small : List.of(char.class, short.class, byte.class)) {
            boolean fits = types.contains(small);
            for (int i = 0; fits && i < types.size(); i++) {
                Class<?> type = types.get(i);
                fits = type == small || (type == byte.class && small == short.class) || (type == int.class && holds(small, values.get(i)));
            }
            if (fits) {return small;}
        }
        return types.stream().reduce(int.class, NumericTypes::promote);
    }

    /** Whether the expression is a constant of the type int whose value fits into the smaller type. */
    private boolean holds(Class<?> smaller, ParseTree expression) {
        if (!Constants.isConstant(expression, context)) {return false;}
        Object constant;
        try {
            constant = new Mvel3InterpreterVisitor("").evaluate(expression, context);
        } catch (RuntimeException e) {
            return false; // such as a division by zero
        }
        if (!(constant instanceof Integer value)) {return false;}
        if (smaller == char.class) {return value == (char) value.intValue();}
        return smaller == byte.class ? value == value.byteValue() : smaller == short.class && value == value.shortValue();
    }

    private static Object literal(Mvel3Parser.PrimaryContext primary) {
        Object value = new Mvel3InterpreterVisitor("").visit(primary.literal());
        return value == null ? Void.class : value;
    }

    private static Class<?> promote(Class<?> left, Class<?> right) {
        if (left == null || right == null) {return null;}
        return WIDENING.get(Math.max(0, Math.max(WIDENING.indexOf(left), WIDENING.indexOf(right))));
    }

    private static Class<?> named(String type) {
        return switch (type) {
            case "int", "Integer" -> int.class;
            case "long", "Long" -> long.class;
            case "double", "Double" -> double.class;
            case "float", "Float" -> float.class;
            case "char", "Character" -> char.class;
            case "short", "Short" -> short.class;
            case "byte", "Byte" -> byte.class;
            default -> null;
        };
    }

    private static Class<?> primitive(Class<?> type) {
        return type.isPrimitive() || type.getPackageName().equals("java.lang") ? named(type.getSimpleName()) : null;
    }
}
