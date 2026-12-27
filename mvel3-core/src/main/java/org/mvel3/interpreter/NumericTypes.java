package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.util.List;
import java.util.Set;

/**
 * Tells the primitive numeric type that an expression has before it is evaluated. A conditional converts its value to a
 * type that both branches have in common, also the value of the branch that is not evaluated: <code>small ? 1 : 2.5</code>
 * is 1.0 (JLS 15.25).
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
            return binary.bop != null && ARITHMETIC.contains(binary.bop.getText())
                   ? promote(of(binary.expression(0)), of(binary.expression(1)))
                   : null;
        }
        return expression instanceof Mvel3Parser.TernaryExpressionContext conditional
               ? ofBranches(conditional.expression(1), conditional.expression(2))
               : null;
    }

    private Class<?> of(Mvel3Parser.PrimaryContext primary) {
        if (primary.literal() != null) {return primitive(literal(primary).getClass());}
        if (primary.identifier() != null) {
            Class<?> declared = context.getStaticType(primary.identifier().getText());
            return declared == null ? null : primitive(declared);
        }
        return primary.expression() != null ? of(primary.expression()) : null;
    }

    private Class<?> ofBranches(ParseTree left, ParseTree right) {
        Class<?> leftType  = of(left);
        Class<?> rightType = of(right);
        if (leftType == null || rightType == null || leftType == rightType) {return rightType == null ? null : leftType;}
        if (rightType == int.class && holds(leftType, right)) {return leftType;}
        if (leftType == int.class && holds(rightType, left)) {return rightType;}
        boolean isShort = Set.of(byte.class, short.class).equals(Set.of(leftType, rightType));
        return isShort ? short.class : promote(leftType, rightType);
    }

    /** Whether the expression is an int literal that fits into the smaller type. */
    private static boolean holds(Class<?> smaller, ParseTree expression) {
        while (expression instanceof Mvel3Parser.PrimaryExpressionContext nested && nested.primary().expression() != null) {
            expression = nested.primary().expression();
        }
        boolean isNegative = expression instanceof Mvel3Parser.UnaryOperatorExpressionContext unary && "-".equals(unary.prefix.getText());
        if (isNegative) {expression = ((Mvel3Parser.UnaryOperatorExpressionContext) expression).expression();}
        if (!(expression instanceof Mvel3Parser.PrimaryExpressionContext primary) || primary.primary().literal() == null
            || !(literal(primary.primary()) instanceof Integer literal)) {
            return false;
        }
        int value = isNegative ? -literal : literal;
        if (smaller == char.class) {return value == (char) value;}
        return smaller == byte.class ? value == (byte) value : smaller == short.class && value == (short) value;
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
