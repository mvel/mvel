package org.mvel3.transpiler;

import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.BinaryExpr.Operator;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.resolution.Solver;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.transpiler.context.TranspilerContext;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.mvel3.transpiler.MVELToJavaRewriter.getArgumentsWithUnwrap;
import static org.mvel3.transpiler.MVELTranspiler.handleParserResult;

/**
 * the Expression being coerced must be cloned, rather than added. There are times that adding it doesn't always remove it from previous location.
 * So it sits in both locations and then removal from the oroginal location null's it's parent field.
 */
public class OverloadRewriter {
    TranspilerContext context;

    private Map<String, Function<Holder, Expression> > overloads = new HashMap<>();

    private ResolvedType bigDecimalType;
    private ResolvedType bigIntegerType;

    private Expression mathContext;

    public OverloadRewriter(TranspilerContext context) {
        this.context = context;

        Solver solver = context.getFacade().getSymbolSolver();

        bigDecimalType = solver.classToResolvedType(BigDecimal.class);
        bigIntegerType = solver.classToResolvedType(BigInteger.class);
        mathContext    = handleParserResult(context.getParser().parseExpression("MathContext.DECIMAL128"));

        bigDecimalOverload();
        quantityOverload();
        pointOverload();
        uncertainQuantityOverload();
        fuzzyValueOverload();
    }


    private void bigDecimalOverload() {
        Function<Holder, Expression> overloadBigDecimal = e -> {
            if (isQuantityType(e.getRightType()) && e.getOperator() == BinaryExpr.Operator.MULTIPLY) {
                MethodCallExpr siValue = new MethodCallExpr("siValue");
                siValue.setScope(e.getRight().clone());
                MethodCallExpr multiply = new MethodCallExpr("multiply", siValue);
                multiply.setScope(e.getLeft().clone());
                return multiply;
            }
            return rewriteBigNumberOperator(e.getLeft(), e.getRight(), e.getOperator(), true, BigDecimal.class.getSimpleName(), e.needsCast());
        };

        Function<Holder, Expression> overloadBigInteger = e -> {
            return rewriteBigNumberOperator(e.getLeft(), e.getRight(), e.getOperator(), false, BigInteger.class.getSimpleName(), e.needsCast());
        };

        String bigDecimal = BigDecimal.class.getCanonicalName();
        String bigInteger = BigInteger.class.getCanonicalName();

        overloads.put(bigDecimal, overloadBigDecimal);
        overloads.put(bigInteger, overloadBigInteger);
    }


    private static final String QUANTITY_NAME = org.mvel3.units.Quantity.class.getCanonicalName();

    private void quantityOverload() {
        Function<Holder, Expression> overloadQuantity = e -> {
            String  method;
            boolean rightIsQuantity = isQuantityType(e.getRightType());
            boolean rightIsUQ = isUncertainQuantityType(e.getRightType());

            if (rightIsUQ) {
                MethodCallExpr exact = new MethodCallExpr("exact", e.getLeft().clone());
                exact.setScope(new NameExpr("UncertainQuantity"));
                switch (e.getOperator()) {
                    case PLUS: method = "add"; break;
                    case MINUS: method = "subtract"; break;
                    case MULTIPLY: method = "multiplyBy"; break;
                    case DIVIDE: method = "divideBy"; break;
                    default: throw new RuntimeException("Overloading not supported for the operator: " + e.getOperator());
                }
                List<Expression> args = getArgumentsWithUnwrap(e.getRight().clone());
                MethodCallExpr call = new MethodCallExpr(method, args.toArray(new Expression[0]));
                call.setScope(exact);
                return call;
            }

            if ((e.getOperator() == BinaryExpr.Operator.PLUS || e.getOperator() == BinaryExpr.Operator.MINUS)
                    && isCurrencyQuantityType(e.getLeftType()) && isCurrencyQuantityType(e.getRightType())) {
                String leftCurrency = extractCurrencyAlias(e.getLeft());
                String rightCurrency = extractCurrencyAlias(e.getRight());
                if (leftCurrency != null && rightCurrency != null && !leftCurrency.equals(rightCurrency)) {
                    String op = e.getOperator() == BinaryExpr.Operator.PLUS ? "add" : "subtract";
                    throw new RuntimeException("Cannot " + op + " different currencies ("
                        + leftCurrency + " and " + rightCurrency
                        + "). Use # for explicit conversion, e.g. " + rightCurrency + "#" + leftCurrency);
                }
            }

            switch (e.getOperator()) {
                case PLUS:
                    method = "add";
                    break;
                case MINUS:
                    method = "subtract";
                    break;
                case MULTIPLY:
                    method = rightIsQuantity ? "multiplyBy" : "multiply";
                    break;
                case DIVIDE:
                    method = rightIsQuantity ? "divideBy" : "divide";
                    break;
                default:
                    throw new RuntimeException("Overloading not supported for the operator: " + e.getOperator());
            }

            List<Expression> children       = getArgumentsWithUnwrap(e.getRight().clone());
            MethodCallExpr   methodCallExpr = new MethodCallExpr(method, children.toArray(new Expression[0]));
            methodCallExpr.setScope(e.getLeft().clone());
            return methodCallExpr;
        };

        overloads.put(QUANTITY_NAME, overloadQuantity);
    }

    private boolean isQuantityType(ResolvedType type) {
        if (type == null) {return false;}
        String desc = type.describe();
        return desc.equals(QUANTITY_NAME) || desc.startsWith(QUANTITY_NAME + "<");
    }

    private static boolean isCurrencyQuantityType(ResolvedType type) {
        if (type == null) {return false;}
        String desc = type.describe();
        return desc.startsWith("org.mvel3.units.Quantity<") && desc.contains("org.mvel3.units.currency.Currency");
    }

    private static String extractCurrencyAlias(Expression expr) {
        if (expr instanceof MethodCallExpr) {
            MethodCallExpr mce = (MethodCallExpr) expr;
            if (!mce.getScope().isPresent()) {
                return mce.getNameAsString();
            }
            if (mce.getNameAsString().equals("convert") && mce.getArguments().size() >= 2) {
                Expression targetArg = mce.getArgument(1);
                if (targetArg instanceof com.github.javaparser.ast.expr.FieldAccessExpr) {
                    return ((com.github.javaparser.ast.expr.FieldAccessExpr) targetArg).getScope().toString().toLowerCase();
                }
            }
        }
        return null;
    }


    private static final String POINT_NAME = org.mvel3.units.Point.class.getCanonicalName();

    private void pointOverload() {
        Function<Holder, Expression> overloadPoint = e -> {
            boolean rightIsPoint    = isPointType(e.getRightType());
            boolean rightIsQuantity = isQuantityType(e.getRightType());

            if (rightIsPoint) {
                switch (e.getOperator()) {
                    case MINUS:
                        return rewritePointMethodCall(e.getLeft(), "distance", e.getRight());
                    case EQUALS:
                    case NOT_EQUALS:
                    case GREATER:
                    case GREATER_EQUALS:
                    case LESS:
                    case LESS_EQUALS:
                        return rewriteCompareTo(e.getLeft(), e.getRight(), e.getOperator());
                    default:
                        throw new RuntimeException("Cannot " + e.getOperator()
                                                   + " two Points — did you mean to use #delta?");
                }
            } else if (rightIsQuantity) {
                switch (e.getOperator()) {
                    case PLUS:
                        return rewritePointMethodCall(e.getLeft(), "shift", e.getRight());
                    case MINUS:
                        return rewritePointMethodCall(e.getLeft(), "unshift", e.getRight());
                    default:
                        throw new RuntimeException("Cannot " + e.getOperator()
                                                   + " Point and Quantity");
                }
            }
            throw new RuntimeException("Cannot use " + e.getOperator()
                                       + " on Point with " + (e.getRightType() != null ? e.getRightType().describe() : "unknown"));
        };

        overloads.put(POINT_NAME, overloadPoint);
    }

    private boolean isPointType(ResolvedType type) {
        if (type == null) {return false;}
        String desc = type.describe();
        return desc.equals(POINT_NAME) || desc.startsWith(POINT_NAME + "<");
    }

    private static final String UNCERTAIN_QUANTITY_NAME = org.mvel3.units.UncertainQuantity.class.getCanonicalName();

    private void uncertainQuantityOverload() {
        Function<Holder, Expression> overload = e -> {
            boolean rightIsUQ = isUncertainQuantityType(e.getRightType());
            boolean rightIsQuantity = isQuantityType(e.getRightType());

            switch (e.getOperator()) {
                case PLUS:
                case MINUS: {
                    String method = e.getOperator() == BinaryExpr.Operator.PLUS ? "add" : "subtract";
                    List<Expression> args = getArgumentsWithUnwrap(e.getRight().clone());
                    MethodCallExpr call = new MethodCallExpr(method, args.toArray(new Expression[0]));
                    call.setScope(e.getLeft().clone());
                    return call;
                }
                case MULTIPLY:
                case DIVIDE: {
                    String method;
                    if (rightIsUQ || rightIsQuantity) {
                        method = e.getOperator() == BinaryExpr.Operator.MULTIPLY ? "multiplyBy" : "divideBy";
                    } else {
                        method = e.getOperator() == BinaryExpr.Operator.MULTIPLY ? "multiply" : "divide";
                    }
                    List<Expression> args = getArgumentsWithUnwrap(e.getRight().clone());
                    MethodCallExpr call = new MethodCallExpr(method, args.toArray(new Expression[0]));
                    call.setScope(e.getLeft().clone());
                    return call;
                }
                case EQUALS:
                case NOT_EQUALS:
                case GREATER:
                case GREATER_EQUALS:
                case LESS:
                case LESS_EQUALS:
                    return rewriteCompareTo(e.getLeft(), e.getRight(), e.getOperator());
                default:
                    throw new RuntimeException("Overloading not supported for the operator: " + e.getOperator());
            }
        };

        overloads.put(UNCERTAIN_QUANTITY_NAME, overload);
    }

    private boolean isUncertainQuantityType(ResolvedType type) {
        if (type == null) { return false; }
        String desc = type.describe();
        return desc.equals(UNCERTAIN_QUANTITY_NAME) || desc.startsWith(UNCERTAIN_QUANTITY_NAME + "<");
    }

    private static final String FUZZY_VALUE_NAME = "org.mvel3.imperfect.FuzzyValue";

    private void fuzzyValueOverload() {
        overloads.put(FUZZY_VALUE_NAME, h -> {
            context.getUnit().addImport("org.mvel3.imperfect.FuzzyValue");
            return switch (h.getOperator()) {
                case AND -> {
                    MethodCallExpr call = new MethodCallExpr("and", h.getLeft().clone(), h.getRight().clone());
                    call.setScope(new NameExpr("FuzzyValue"));
                    yield call;
                }
                case OR -> {
                    MethodCallExpr call = new MethodCallExpr("or", h.getLeft().clone(), h.getRight().clone());
                    call.setScope(new NameExpr("FuzzyValue"));
                    yield call;
                }
                case LESS, LESS_EQUALS, GREATER, GREATER_EQUALS, EQUALS, NOT_EQUALS -> {
                    if (h.getRightType() != null && h.getRightType().describe().equals(FUZZY_VALUE_NAME)) {
                        MethodCallExpr compareTo = new MethodCallExpr("compareTo", h.getRight().clone());
                        compareTo.setScope(h.getLeft().clone());
                        yield new BinaryExpr(compareTo, new IntegerLiteralExpr("0"), h.getOperator());
                    }
                    MethodCallExpr degreeCall = new MethodCallExpr("degree");
                    degreeCall.setScope(h.getLeft().clone());
                    yield new BinaryExpr(degreeCall, h.getRight().clone(), h.getOperator());
                }
                default -> null;
            };
        });
    }

    private Expression rewritePointMethodCall(Expression scope, String method, Expression arg) {
        List<Expression> children       = getArgumentsWithUnwrap(arg.clone());
        MethodCallExpr   methodCallExpr = new MethodCallExpr(method, children.toArray(new Expression[0]));
        methodCallExpr.setScope(scope.clone());
        return methodCallExpr;
    }

    private Expression rewriteCompareTo(Expression left, Expression right, BinaryExpr.Operator op) {
        MethodCallExpr leftSiValue = new MethodCallExpr("siValue");
        leftSiValue.setScope(left.clone());
        MethodCallExpr rightSiValue = new MethodCallExpr("siValue");
        rightSiValue.setScope(right.clone());
        MethodCallExpr compareTo = new MethodCallExpr("compareTo", rightSiValue);
        compareTo.setScope(leftSiValue);
        return new BinaryExpr(compareTo, new IntegerLiteralExpr("0"), op);
    }


//
//    public void bigDecimalCoercion() {
//        Function<Expression, Expression> toBigDecimal = e -> {
//            List<Expression> args = getArgumentsWithUnwrap(e.clone());
//
//            MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(BigDecimal.class.getSimpleName()), "valueOf", NodeList.nodeList(args));
//
//            return methodCallExpr;
//        };
//
//        String bigDecimal = BigDecimal.class.getCanonicalName();
//
//        Arrays.stream(FLOAT_PRIMITIVES).forEach(p -> {
//            overloads.put(key(p.name().toUpperCase(), bigDecimal), toBigDecimal);
//            overloads.put(key("java.lang." + p.toBoxedType(), bigDecimal), toBigDecimal);
//        });
//    }
//
//    public void bigIntegerCoercion() {
//        Function<Expression, Expression> toBigInteger = e -> {
//            List<Expression> args = getArgumentsWithUnwrap(e.clone());
//
//            MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(BigInteger.class.getSimpleName()), "valueOf", NodeList.nodeList(args));
//
//            return methodCallExpr;
//        };
//
//
//        String bigInteger = BigInteger.class.getCanonicalName();
//
//        Arrays.stream(INTEGER_PRIMITIVES).forEach(p -> {
//            overloads.put(key(p.name().toUpperCase(), bigInteger), toBigInteger);
//            overloads.put(key("java.lang." + p.toBoxedType(), bigInteger), toBigInteger);
//        });
//
//    }
//
//    public void integerToDateCoercion() {
//        ParseResult<ClassOrInterfaceType> result = context.getParser().parseClassOrInterfaceType("java.util.Date");
//        if (!result.isSuccessful()) {
//            throw new RuntimeException("Cannot resolve type:" + result.getProblems());
//        }
//
//        final ClassOrInterfaceType dateType = result.getResult().get();
//
//        Function<Expression, Expression> integerToDate = e -> {
//            ClassOrInterfaceType type = dateType.clone();
//
//            ObjectCreationExpr expr = new ObjectCreationExpr(null, type, NodeList.nodeList(e.clone()));
//
//            return expr;
//        };
//
//        String date = Date.class.getCanonicalName();
//
//        Arrays.stream(INTEGER_PRIMITIVES).forEach(p -> {
//            overloads.put(key(p.name().toUpperCase(), date), integerToDate);
//            overloads.put(key("java.lang." + p.toBoxedType(), date), integerToDate);
//        });
//    }
//
//
//    /**
//     * As MVEL3 does not narrow types, Date can only be coerced to long and Long.
//     */
//    public void dateToLongCoercion() {
//        String date = Date.class.getCanonicalName();
//
//        Function<Expression, Expression> toLong = e -> {
//            MethodCallExpr getTimeCall = new MethodCallExpr(e.clone(), "getTime");
//            return getTimeCall;
//        };
//
//        Arrays.stream(new Primitive[] {Primitive.LONG}).forEach(p -> {
//            overloads.put(key(date, p.name().toUpperCase()), toLong);
//            overloads.put(key(date, "java.lang." + p.toBoxedType()), toLong);
//        });
//
//    }
//
//    Function<Expression, Expression> toString = e -> {
//        MethodCallExpr methodCallExpr = new MethodCallExpr(e, "toString");
//        methodCallExpr.addArgument(e);
//        return methodCallExpr;
//    };

    public Expression overload(ResolvedType subject, Expression left, Expression right, BinaryExpr.Operator op) {
        return overload(subject, left, right, op, null);
    }

    public Expression overload(ResolvedType subject, Expression left, Expression right, BinaryExpr.Operator op, ResolvedType rightType) {
        String                       key      = describe(subject);
        Function<Holder, Expression> overload = overloads.get(key);

        if (overload == null) {
            int idx = key.indexOf('<');
            if (idx > 0) {
                overload = overloads.get(key.substring(0, idx));
            }
        }

        if (overload != null) {
            boolean needsCast = rightType != null && !subject.equals(rightType);
            return overload.apply(new Holder(left, right, op, needsCast, subject, rightType));
        }

        return null;
    }

    static class Holder {
        Expression          left;
        Expression          right;
        BinaryExpr.Operator op;
        boolean             needsCast;
        ResolvedType        leftType;
        ResolvedType        rightType;

        public Holder(Expression left, Expression right, Operator op, boolean needsCast, ResolvedType leftType, ResolvedType rightType) {
            this.left      = left;
            this.right     = right;
            this.op        = op;
            this.needsCast = needsCast;
            this.leftType  = leftType;
            this.rightType = rightType;
        }

        public Expression getLeft() {
            return left;
        }

        public Expression getRight() {
            return right;
        }

        public Operator getOperator() {
            return op;
        }

        public boolean needsCast() {
            return needsCast;
        }

        public ResolvedType getLeftType() {
            return leftType;
        }

        public ResolvedType getRightType() {
            return rightType;
        }
    }

    public String describe(ResolvedType type) {
        return type.isPrimitive() ? type.describe().toUpperCase() : type.describe();
    }

    private Expression rewriteBigNumberOperator(Expression e1, Expression e2, BinaryExpr.Operator opEnum, boolean addMathContext, String typeName, boolean needsCast) {
        String     op;
        Expression result;

        switch (opEnum) {
            case MULTIPLY:
                op = "multiply";
                break;
            case DIVIDE:
                op = "divide";
                break;
            case PLUS:
                op = "add";
                break;
            case MINUS:
                op = "subtract";
                break;
            case REMAINDER:
                op = "remainder";
                break;
            case EQUALS:
                op = "compareTo";
                break;
            case NOT_EQUALS:
                op = "compareTo";
                break;
            case GREATER:
                op = "compareTo";
                break;
            case GREATER_EQUALS:
                op = "compareTo";
                break;
            case LESS:
                op = "compareTo";
                break;
            case LESS_EQUALS:
                op = "compareTo";
                break;
            default:
                throw new RuntimeException("Overloading not supported for the operator: " + opEnum);
        }

        Expression e2Clone = e2.clone();
        if (op.equals("compareTo") && needsCast) {
            e2Clone = new CastExpr(new ClassOrInterfaceType(null, typeName), e2Clone);
        }

        MethodCallExpr methodCallExpr;

        List<Expression> children = getArgumentsWithUnwrap(e2Clone);
        if (!op.equals("compareTo") && addMathContext) {
            if (context.getUnit() != null) {
                context.getUnit().addImport("java.math.MathContext");
            }
            children.add(mathContext.clone());
        }

        methodCallExpr = new MethodCallExpr(op, children.toArray(new Expression[0]));
        methodCallExpr.setScope(e1.clone());
        result = methodCallExpr;

        if (op.equals("compareTo")) {
            result = new BinaryExpr(methodCallExpr, new IntegerLiteralExpr("0"), opEnum);

            boolean isRelational = opEnum != BinaryExpr.Operator.EQUALS && opEnum != BinaryExpr.Operator.NOT_EQUALS;

            if (isRelational) {
                BinaryExpr e1Null    = new BinaryExpr(e1.clone(), new NullLiteralExpr(), BinaryExpr.Operator.EQUALS);
                BinaryExpr e2Null    = new BinaryExpr(e2.clone(), new NullLiteralExpr(), BinaryExpr.Operator.EQUALS);
                Expression nullCheck = new BinaryExpr(e1Null, e2Null, BinaryExpr.Operator.OR);
                result = new EnclosedExpr(new ConditionalExpr(nullCheck, new BooleanLiteralExpr(false), result));
            } else if (needsCast) {
                BinaryExpr e1Null     = new BinaryExpr(e1.clone(), new NullLiteralExpr(), BinaryExpr.Operator.EQUALS);
                BinaryExpr e2Null     = new BinaryExpr(e2.clone(), new NullLiteralExpr(), BinaryExpr.Operator.EQUALS);
                Expression nullCheck  = new BinaryExpr(e1Null, e2Null, BinaryExpr.Operator.OR);
                Expression refCompare = new BinaryExpr(e1.clone(), e2.clone(), opEnum);
                result = new EnclosedExpr(new ConditionalExpr(nullCheck, refCompare, result));
            }
        }

        return result;
    }


//    private Expression rewriteBigNumberOperator(Expression e1, ResolvedType e1Type, Expression e2, ResolvedType e2Type, BinaryExpr.Operator opEnum) {
//        String op = null;
//        Expression result = null;
//
//        switch (opEnum) {
//            case MULTIPLY : op = "multiply"; break;
//            case DIVIDE : op = "divide"; break;
//            case PLUS : op = "add"; break;
//            case MINUS : op = "subtract"; break;
//            case REMAINDER : op = "remainder"; break;
//            case EQUALS : op = "compareTo"; break;
//            case NOT_EQUALS : op = "compareTo"; break;
//            case GREATER : op = "compareTo"; break;
//            case GREATER_EQUALS : op = "compareTo"; break;
//            case LESS : op = "compareTo"; break;
//            case LESS_EQUALS : op = "compareTo"; break;
//        }
//
//        MethodCallExpr methodCallExpr;
//
//        List<Expression> children = getArgumentsWithUnwrap(e2);
//        if (!op.equals("compareTo") && e1Type.equals(bigDecimalType)) {
//            // an array is used, because BigDecimal takes a second argument for the mathContext
//            children.add(mathContext.clone());
//        }
//
//        methodCallExpr = new MethodCallExpr(op, children.toArray( new Expression[0]));
//        methodCallExpr.setScope(e1);
//        result = methodCallExpr;
//
//        if (op.equals("compareTo")) {
//            result = new BinaryExpr(methodCallExpr, new IntegerLiteralExpr("0"), opEnum);
//        }
//
//        return result;
//    }
}

