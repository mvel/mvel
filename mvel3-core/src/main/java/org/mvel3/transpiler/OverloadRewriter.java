package org.mvel3.transpiler;

import com.github.javaparser.ast.NodeList;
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
    }


    private static final Map<BinaryExpr.Operator, String> BIT_METHODS = Map.of(
            BinaryExpr.Operator.BINARY_AND, "and",
            BinaryExpr.Operator.BINARY_OR, "or",
            BinaryExpr.Operator.XOR, "xor",
            BinaryExpr.Operator.LEFT_SHIFT, "shiftLeft",
            BinaryExpr.Operator.SIGNED_RIGHT_SHIFT, "shiftRight");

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
            String bitMethod = BIT_METHODS.get(e.getOperator());
            if (bitMethod != null) {
                Expression right = e.getRight().clone();
                boolean isShift  = bitMethod.startsWith("shift");
                if (isShift && !e.getRightType().describe().equals("int")) {
                    right = new MethodCallExpr(new EnclosedExpr(new CastExpr(new ClassOrInterfaceType(null, "Number"), right)), "intValue");
                }
                return new MethodCallExpr(e.getLeft().clone(), bitMethod, NodeList.nodeList(right));
            }
            return rewriteBigNumberOperator(e.getLeft(), e.getRight(), e.getOperator(), false, BigInteger.class.getSimpleName(), e.needsCast());
        };

        String bigDecimal = BigDecimal.class.getCanonicalName();
        String bigInteger = BigInteger.class.getCanonicalName();

        overloads.put(bigDecimal, overloadBigDecimal);
        overloads.put(bigInteger, overloadBigInteger);
    }


    private static final String QUANTITY_NAME = org.mvel3.units.Quantity.class.getCanonicalName();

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

        return conventionResolve(subject, left, right, op, rightType);
    }

    private static final Map<BinaryExpr.Operator, java.util.List<String>> CONVENTION_TABLE = Map.ofEntries(
            Map.entry(BinaryExpr.Operator.PLUS, java.util.List.of("add", "shift")),
            Map.entry(BinaryExpr.Operator.MINUS, java.util.List.of("subtract", "unshift", "distance")),
            Map.entry(BinaryExpr.Operator.MULTIPLY, java.util.List.of("multiply", "multiplyBy")),
            Map.entry(BinaryExpr.Operator.DIVIDE, java.util.List.of("divideBy", "divide")),
            Map.entry(BinaryExpr.Operator.AND, java.util.List.of("and")),
            Map.entry(BinaryExpr.Operator.OR, java.util.List.of("or")),
            Map.entry(BinaryExpr.Operator.EQUALS, java.util.List.of("compareTo")),
            Map.entry(BinaryExpr.Operator.NOT_EQUALS, java.util.List.of("compareTo")),
            Map.entry(BinaryExpr.Operator.LESS, java.util.List.of("compareTo")),
            Map.entry(BinaryExpr.Operator.LESS_EQUALS, java.util.List.of("compareTo")),
            Map.entry(BinaryExpr.Operator.GREATER, java.util.List.of("compareTo")),
            Map.entry(BinaryExpr.Operator.GREATER_EQUALS, java.util.List.of("compareTo"))
                                                                                                          );
    private static final java.util.Set<BinaryExpr.Operator>               COMPARISON_OPS   = java.util.Set.of(
            BinaryExpr.Operator.EQUALS, BinaryExpr.Operator.NOT_EQUALS,
            BinaryExpr.Operator.LESS, BinaryExpr.Operator.LESS_EQUALS,
            BinaryExpr.Operator.GREATER, BinaryExpr.Operator.GREATER_EQUALS
                                                                                                             );

    private Expression conventionResolve(ResolvedType subject, Expression left, Expression right,
                                         BinaryExpr.Operator op, ResolvedType rightType) {
        if (!subject.isReferenceType()) {
            return null;
        }

        String subjectDesc = subject.describe();
        if (subjectDesc.equals("java.lang.String") || subjectDesc.startsWith("java.lang.")) {
            return null;
        }

        java.util.List<String> candidates = CONVENTION_TABLE.get(op);
        if (candidates == null) {
            return null;
        }

        java.util.List<com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration> allMethods     = subject.asReferenceType().getAllMethods();
        String                                                                                  leftTypeName   = subject.describe();
        int                                                                                     genIdx         = leftTypeName.indexOf('<');
        String                                                                                  leftRawName    = genIdx > 0 ? leftTypeName.substring(0, genIdx) : leftTypeName;
        String                                                                                  leftSimpleName = leftRawName.substring(leftRawName.lastIndexOf('.') + 1);

        String rightDesc    = rightType != null ? rightType.describe() : null;
        int    rightGenIdx  = rightDesc != null ? rightDesc.indexOf('<') : -1;
        String rightRawDesc = rightGenIdx > 0 ? rightDesc.substring(0, rightGenIdx) : rightDesc;

        for (String candidateName : candidates) {
            for (com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration m : allMethods) {
                if (!m.getName().equals(candidateName) || !m.isStatic() || m.getNumberOfParams() != 2) {
                    continue;
                }
                String param0 = m.getParam(0).describeType();
                String param1 = m.getParam(1).describeType();
                if (matchesType(param0, leftTypeName, leftRawName)
                    && (rightDesc == null || matchesType(param1, rightDesc, rightRawDesc))) {
                    context.getUnit().addImport(leftRawName);
                    MethodCallExpr call = new MethodCallExpr(candidateName, left.clone(), right.clone());
                    call.setScope(new NameExpr(leftSimpleName));
                    return wrapComparison(call, op);
                }
            }

            for (com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration m : allMethods) {
                if (!m.getName().equals(candidateName) || m.isStatic() || m.getNumberOfParams() != 1) {
                    continue;
                }
                String param0 = m.getParam(0).describeType();
                if (rightDesc == null || matchesType(param0, rightDesc, rightRawDesc)) {
                    java.util.List<Expression> args = getArgumentsWithUnwrap(right.clone());
                    MethodCallExpr             call = new MethodCallExpr(candidateName, args.toArray(new Expression[0]));
                    call.setScope(left.clone());
                    return wrapComparison(call, op);
                }
            }
        }

        if (COMPARISON_OPS.contains(op) && rightType != null && isNumericType(rightType)) {
            try {
                Class<?> leftClass = Class.forName(leftRawName, false, context.getEvaluatorInfo().classLoader());
                org.mvel3.util.ScalarTypeInfo scalarInfo = org.mvel3.util.ScalarTypeInfo.of(leftClass);
                if (scalarInfo != null) {
                    MethodCallExpr accessorCall = new MethodCallExpr(scalarInfo.componentName());
                    accessorCall.setScope(left.clone());
                    return new BinaryExpr(accessorCall, right.clone(), op);
                }
            } catch (ClassNotFoundException ignored) {}
            for (com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration m : allMethods) {
                if (m.getName().equals("toCrisp") && !m.isStatic() && m.getNumberOfParams() == 0) {
                    MethodCallExpr crispCall = new MethodCallExpr("toCrisp");
                    crispCall.setScope(left.clone());
                    return new BinaryExpr(crispCall, right.clone(), op);
                }
            }
        }

        if (!COMPARISON_OPS.contains(op)) {
            java.util.List<String> supported = new java.util.ArrayList<>();
            for (var entry : CONVENTION_TABLE.entrySet()) {
                if (COMPARISON_OPS.contains(entry.getKey())) {continue;}
                for (String name : entry.getValue()) {
                    for (com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration m : allMethods) {
                        if (m.getName().equals(name) && !m.declaringType().getQualifiedName().equals("java.lang.Object")) {
                            supported.add(entry.getKey().asString() + " (" + name + ")");
                            break;
                        }
                    }
                }
            }
            if (!supported.isEmpty()) {
                throw new RuntimeException("Type " + leftSimpleName + " does not support operator "
                                           + op.asString() + " — supported operators: " + String.join(", ", supported));
            }
        }

        return null;
    }

    private static boolean matchesType(String paramType, String fullType, String rawType) {
        if (paramType.equals(fullType) || paramType.equals(rawType)) {
            return true;
        }
        if (fullType.startsWith(paramType + "<")) {
            return true;
        }
        int    paramGenIdx = paramType.indexOf('<');
        String paramRaw    = paramGenIdx > 0 ? paramType.substring(0, paramGenIdx) : paramType;
        return paramRaw.equals(rawType) || paramRaw.equals(fullType);
    }

    private static boolean isNumericType(ResolvedType type) {
        if (type.isPrimitive()) {
            String name = type.describe();
            return name.equals("double") || name.equals("float") || name.equals("int")
                   || name.equals("long") || name.equals("short") || name.equals("byte");
        }
        if (!type.isReferenceType()) {return false;}
        String desc = type.describe();
        return desc.equals("java.lang.Double") || desc.equals("java.lang.Float")
               || desc.equals("java.lang.Integer") || desc.equals("java.lang.Long")
               || desc.equals("java.math.BigDecimal") || desc.equals("java.math.BigInteger");
    }

    private Expression wrapComparison(MethodCallExpr call, BinaryExpr.Operator op) {
        if (!COMPARISON_OPS.contains(op)) {
            return call;
        }
        return new BinaryExpr(call, new IntegerLiteralExpr("0"), op);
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

