package org.mvel3.interpreter;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ParserBaseVisitor;
import org.mvel3.parser.antlr4.mveltojavaparser.expressions.MatchExpressionConverter;
import org.mvel3.units.Progression;
import org.mvel3.units.Range;
import org.mvel3.util.JavaLiterals;
import org.mvel3.util.MvelCollections;

import java.math.BigDecimal;
import java.math.BigInteger;

public class Mvel3InterpreterVisitor extends Mvel3ParserBaseVisitor<Object> {
    private record PackagePrefix(String prefix) {}

    /** The object that code in a class runs for, seen as one of the class it extends: {@code super} before a field. */
    private record SuperRef(InterpretedClass.ClassScope scope) {}
    private record ClassRef(Class<?> cls) {}


    private final String expression;
    private EvalContext evalContext;
    private Object withTarget;
    /** The type that Java gives to the object of the with-block, or null if it is not known. */
    private Class<?> withType;

    record ConventionCacheKey(Class<?> leftType, String methodName, Class<?> rightType) {}

    record UnaryConventionKey(Class<?> operandType, String methodName) {}

    private static final java.util.concurrent.ConcurrentHashMap<ConventionCacheKey, java.lang.invoke.MethodHandle> operatorMethodCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<UnaryConventionKey, java.lang.invoke.MethodHandle> unaryMethodCache    =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.lang.invoke.MethodHandle SENTINEL;
    private static final org.mvel3.trait.ReflectiveDataAccessor REFLECTIVE_ACCESSOR = new org.mvel3.trait.ReflectiveDataAccessor();


    static {
        try {
            SENTINEL = java.lang.invoke.MethodHandles.lookup().findStatic(Mvel3InterpreterVisitor.class, "sentinel",
                                                                          java.lang.invoke.MethodType.methodType(Object.class));
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @SuppressWarnings("unused")
    private static Object sentinel() {return null;}

    private static java.lang.invoke.MethodHandle resolveHandle(Class<?> leftType, String methodName, Class<?> rightType) {
        java.lang.invoke.MethodHandle handle = resolveHandle(leftType.getDeclaredMethods(), methodName, true, leftType, rightType);
        return handle != null ? handle : resolveHandle(leftType.getMethods(), methodName, false, rightType);
    }

    private static java.lang.invoke.MethodHandle resolveStaticHandle(Class<?> type, String methodName) {
        return resolveHandle(type.getDeclaredMethods(), methodName, true, type);
    }

    private static java.lang.invoke.MethodHandle resolveHandle(java.lang.reflect.Method[] methods, String methodName, boolean isStatic, Class<?>... argTypes) {
        java.util.List<java.lang.reflect.Method> fitting = new java.util.ArrayList<>();
        for (java.lang.reflect.Method m : methods) {
            if (m.getName().equals(methodName)
                && java.lang.reflect.Modifier.isStatic(m.getModifiers()) == isStatic
                && java.lang.reflect.Modifier.isPublic(m.getModifiers())
                && m.getParameterCount() == argTypes.length
                && java.util.stream.IntStream.range(0, argTypes.length)
                                             .allMatch(i -> m.getParameterTypes()[i].isAssignableFrom(argTypes[i]))) {
                fitting.add(m);
            }
        }
        java.lang.reflect.Method m = MethodInvoker.best(fitting, false);
        if (m == null) {return null;}
        try {
            return java.lang.invoke.MethodHandles.publicLookup().unreflect(m);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** Whether the class of the left side can have a method for the operator. Those of Java have none, though a List has an add method. */
    private static boolean canHaveOperators(Object left, Object right) {
        return left != null && right != null && !left.getClass().getName().startsWith("java.")
               && !(left instanceof java.util.Collection && left.getClass().getPackage() == org.mvel3.units.ReifiableArrayList.class.getPackage()); // what [1, 2] makes
    }

    private static java.lang.invoke.MethodHandle lookupBinaryConvention(Class<?> leftType, String methodName, Class<?> rightType) {
        ConventionCacheKey            key    = new ConventionCacheKey(leftType, methodName, rightType);
        java.lang.invoke.MethodHandle cached = operatorMethodCache.get(key);
        if (cached != null) {
            return cached == SENTINEL ? null : cached;
        }
        java.lang.invoke.MethodHandle resolved = resolveHandle(leftType, methodName, rightType);
        operatorMethodCache.put(key, resolved != null ? resolved : SENTINEL);
        return resolved;
    }

    private static java.lang.invoke.MethodHandle lookupUnaryConvention(Class<?> type, String methodName) {
        UnaryConventionKey            key    = new UnaryConventionKey(type, methodName);
        java.lang.invoke.MethodHandle cached = unaryMethodCache.get(key);
        if (cached != null) {
            return cached == SENTINEL ? null : cached;
        }
        java.lang.invoke.MethodHandle resolved = resolveStaticHandle(type, methodName);
        unaryMethodCache.put(key, resolved != null ? resolved : SENTINEL);
        return resolved;
    }


    public Mvel3InterpreterVisitor(String expression) {
        this.expression = expression;
    }

    public Object evaluate(ParseTree tree, EvalContext ctx) {
        this.evalContext = ctx;
        Object result = visit(tree);
        if (result instanceof PackagePrefix pp) {
            String msg = pp.prefix().contains(".")
                         ? "Cannot resolve type: " + pp.prefix()
                         : "Undefined variable or type: " + pp.prefix();
            throw new InterpreterException(msg, 0, 0, expression, pp.prefix(), null);
        }
        if (result instanceof ClassRef cr) {
            return cr.cls();
        }
        return result;
    }

    @Override
    public Object visitMvelStart(Mvel3Parser.MvelStartContext ctx) {
        if (ctx.mvelExpression() != null) {
            return visit(ctx.mvelExpression());
        }
        if (ctx.block() != null) {
            try {
                return visit(ctx.block());
            } catch (ReturnValue rv) {
                return rv.getValue();
            }
        }
        if (!ctx.blockStatement().isEmpty()) {
            try {
                Object result = null;
                for (var bs : ctx.blockStatement()) {
                    result = visit(bs);
                }
                return result;
            } catch (ReturnValue rv) {
                return rv.getValue();
            }
        }
        return null;
    }

    @Override
    public Object visitMvelExpression(Mvel3Parser.MvelExpressionContext ctx) {
        return visit(ctx.expression());
    }

    @Override
    public Object visitPrimaryExpression(Mvel3Parser.PrimaryExpressionContext ctx) {
        return visit(ctx.primary());
    }

    /** A number with a unit, such as 20pct, which calls the unit's static method: pct("20"). */
    @Override
    public Object visitBareSuffixExpression(Mvel3Parser.BareSuffixExpressionContext ctx) {
        TerminalNode number = ctx.DECIMAL_LITERAL() != null ? ctx.DECIMAL_LITERAL() : ctx.FLOAT_LITERAL();
        String       text   = number.getText().replace("_", "").replaceFirst("[lLdDfF]$", "");
        String       unit   = ctx.identifier().getText();
        for (String imp : evalContext.getImports()) {
            int    lastDot = imp.lastIndexOf('.');
            String member  = imp.substring(lastDot + 1);
            if (lastDot < 0 || !(member.equals(unit) || member.equals("*"))) {continue;}
            Class<?> type;
            try {
                type = evalContext.resolveClass(imp.substring(0, lastDot));
            } catch (IllegalArgumentException e) {
                continue; // a package
            }
            java.lang.reflect.Method m = MethodInvoker.findMostSpecificStatic(type, unit, new Object[]{text});
            if (m != null) {
                try {
                    return m.invoke(null, text);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    throw wrapException(e.getCause() instanceof Exception cause ? cause : e, ctx);
                } catch (IllegalAccessException e) {
                    throw wrapException(e, ctx);
                }
            }
        }
        throw createException("Unknown unit '" + unit + "'. Import its static method.", ctx);
    }

    @Override
    public Object visitPrimary(Mvel3Parser.PrimaryContext ctx) {
        if (ctx.CLASS() != null) {
            return classLiteral(ctx.typeTypeOrVoid().getText(), ctx);
        }
        if (ctx.literal() != null) {
            return visit(ctx.literal());
        }
        if (ctx.identifier() != null) {
            String name = ctx.identifier().getText();
            if (evalContext.hasVariable(name)) {
                return evalContext.getVariable(name);
            }
            if (withTarget != null) {
                try {
                    return getProperty(withTarget, ownerOf(withTarget, withType, name), name, ctx);
                } catch (Exception ignored) {
                }
            }
            try {
                return evalContext.resolveClass(name);
            } catch (Exception ignored) {
            }
            java.lang.reflect.Field constant = evalContext.findImportedConstant(name);
            if (constant != null) {
                try {
                    return constant.get(null);
                } catch (IllegalAccessException e) {
                    throw wrapException(e, ctx);
                }
            }
            if (ctx.getParent() instanceof Mvel3Parser.PrimaryExpressionContext pec
                && pec.getParent() instanceof Mvel3Parser.MemberReferenceExpressionContext) {
                return new PackagePrefix(name);
            }
            throw createException("Undefined variable: " + name, ctx);
        }
        if (ctx.LPAREN() != null) {
            return visit(ctx.expression());
        }
        if (ctx.THIS() != null && evalContext.getClassScope() != null) {
            return evalContext.getClassScope().getSelf();
        }
        if (ctx.SUPER() != null && evalContext.getClassScope() != null) {
            return new SuperRef(evalContext.getClassScope());
        }
        throw createException("Unsupported primary expression: " + ctx.getText(), ctx);
    }


    private Class<?> classLiteral(String typeName, ParserRuleContext ctx) {
        try {
            if (typeName.equals("void")) {return void.class;}
            if (typeName.endsWith("[]")) {
                return classLiteral(typeName.substring(0, typeName.length() - 2), ctx).arrayType();
            }
            return evalContext.resolveClass(typeName);
        } catch (IllegalArgumentException e) {
            throw wrapException(e, ctx);
        }
    }

    @Override
    public Object visitTupleExpression(Mvel3Parser.TupleExpressionContext ctx) {
        java.util.List<Mvel3Parser.ExpressionContext> exprs = ctx.expression();
        int                                           arity = exprs.size();
        if (arity < 2 || arity > 8) {
            throw createException("Tuple arity must be between 2 and 8, got: " + arity, ctx);
        }
        Object[] components = new Object[arity];
        for (int i = 0; i < arity; i++) {
            components[i] = visit(exprs.get(i));
        }
        String signatureKey = org.mvel3.units.TupleTypeRegistry.buildKey(
                java.util.Arrays.stream(components)
                                .map(c -> c != null ? c.getClass() : Object.class)
                                .toArray(Class[]::new));
        return switch (arity) {
            case 2 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple2<>(components[0], components[1]), signatureKey);
            case 3 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple3<>(components[0], components[1], components[2]), signatureKey);
            case 4 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple4<>(components[0], components[1], components[2], components[3]), signatureKey);
            case 5 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple5<>(components[0], components[1], components[2], components[3], components[4]), signatureKey);
            case 6 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple6<>(components[0], components[1], components[2], components[3], components[4], components[5]), signatureKey);
            case 7 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple7<>(components[0], components[1], components[2], components[3], components[4], components[5], components[6]), signatureKey);
            case 8 -> org.mvel3.units.BaseTuple.withKey(new org.mvel3.units.BaseTuple.Tuple8<>(components[0], components[1], components[2], components[3], components[4], components[5], components[6], components[7]), signatureKey);
            default -> throw createException("Tuple arity must be between 2 and 8, got: " + arity, ctx);
        };
    }

    @Override
    public Object visitListCreationLiteralExpression(Mvel3Parser.ListCreationLiteralExpressionContext ctx) {
        return visit(ctx.listCreationLiteral());
    }

    @Override
    public Object visitListCreationLiteral(Mvel3Parser.ListCreationLiteralContext ctx) {
        java.util.List<Object> list = new java.util.ArrayList<>();
        for (Mvel3Parser.ListElementContext elem : ctx.listElement()) {
            list.add(visit(elem.expression()));
        }
        return list;
    }

    @Override
    public Object visitMapCreationLiteralExpression(Mvel3Parser.MapCreationLiteralExpressionContext ctx) {
        return visit(ctx.mapCreationLiteral());
    }

    @Override
    public Object visitMapCreationLiteral(Mvel3Parser.MapCreationLiteralContext ctx) {
        java.util.Map<Object, Object> map = new java.util.LinkedHashMap<>();
        for (Mvel3Parser.MapEntryContext entry : ctx.mapEntry()) {
            Object key   = visit(entry.expression(0));
            Object value = visit(entry.expression(1));
            map.put(key, value);
        }
        return map;
    }

    @Override
    public Object visitIterableCreationLiteralExpression(Mvel3Parser.IterableCreationLiteralExpressionContext ctx) {
        return visit(ctx.iterableCreationLiteral());
    }

    @Override
    public Object visitIterableCreationLiteral(Mvel3Parser.IterableCreationLiteralContext ctx) {
        java.util.List<Mvel3Parser.ExpressionContext> exprs = ctx.expression();
        if (exprs.isEmpty()) {
            return org.mvel3.collections.MvelIterable.empty();
        }
        Object[] values = new Object[exprs.size()];
        for (int i = 0; i < exprs.size(); i++) {
            values[i] = visit(exprs.get(i));
        }
        return org.mvel3.collections.MvelIterable.of(values);
    }


    @Override
    public Object visitLiteral(Mvel3Parser.LiteralContext ctx) {
        if (ctx.NULL_LITERAL() != null) return null;
        if (ctx.BOOL_LITERAL() != null) return Boolean.parseBoolean(ctx.getText());

        if (ctx.STRING_LITERAL() != null) {
            String text = ctx.getText();
            return JavaLiterals.unescape(text.substring(1, text.length() - 1));
        }

        if (ctx.TEXT_BLOCK() != null) {
            String text = ctx.getText();
            return JavaLiterals.textBlock(text.substring(3, text.length() - 3).replaceFirst("^[ \\t\\f]*(\\r\\n|\\r|\\n)", ""));
        }

        if (ctx.CHAR_LITERAL() != null) {
            String text = ctx.getText();
            String unescaped = JavaLiterals.unescape(text.substring(1, text.length() - 1));
            return unescaped.charAt(0);
        }

        if (ctx.DECIMAL_LITERAL() != null) {
            String text = ctx.getText().replace("_", "");
            if (isLong(text)) {
                return Long.parseLong(text.substring(0, text.length() - 1));
            }
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                return Long.parseLong(text);
            }
        }
        if (ctx.HEX_LITERAL() != null) {
            return parseBits(ctx.getText().substring(2), 16);
        }
        if (ctx.OCT_LITERAL() != null) {
            return parseBits(ctx.getText().substring(1), 8);
        }
        if (ctx.BINARY_LITERAL() != null) {
            return parseBits(ctx.getText().substring(2), 2);
        }

        if (ctx.FLOAT_LITERAL() != null || ctx.HEX_FLOAT_LITERAL() != null) {
            String text = ctx.getText().replace("_", "");
            if (text.endsWith("f") || text.endsWith("F")) {
                return Float.parseFloat(text);
            }
            return Double.parseDouble(text);
        }

        if (ctx.BigDecimalLiteral() != null) {
            String text = ctx.getText();
            return new BigDecimal(text.substring(0, text.length() - 1).replace("_", ""));
        }

        if (ctx.BigIntegerLiteral() != null) {
            String text = ctx.getText();
            return new BigInteger(text.substring(0, text.length() - 1).replace("_", ""));
        }

        throw createException("Unsupported literal: " + ctx.getText(), ctx);
    }

    @Override
    public Object visitBinaryOperatorExpression(Mvel3Parser.BinaryOperatorExpressionContext ctx) {
        String op;
        if (ctx.bop != null) {
            op = ctx.bop.getText();
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < ctx.getChildCount() - 1; i++) {
                if (ctx.getChild(i) == ctx.expression(1)) break;
                sb.append(ctx.getChild(i).getText());
            }
            op = sb.toString();
        }
        try {
            if ("=".equals(op)) {
                return handleAssignment(ctx);
            }
            if (op.endsWith("=") && op.length() > 1 && !"==".equals(op) && !"!=".equals(op)
                && !"<=".equals(op) && !">=".equals(op)) {
                return handleCompoundAssignment(ctx, op);
            }

            Object left = visit(ctx.expression(0));
            if ("&&".equals(op)) {
                if (!canHaveOperators(left, left)) {return toBoolean(left) && toBoolean(visit(ctx.expression(1)));}
                Object other = visit(ctx.expression(1));
                java.lang.invoke.MethodHandle method = other == null ? null : lookupBinaryConvention(left.getClass(), "and", other.getClass());
                if (method == null) {return toBoolean(left) && toBoolean(other);}
                try {
                    return method.invoke(left, other);
                } catch (Throwable t) {
                    if (t instanceof RuntimeException re) throw re;
                    throw wrapException(new RuntimeException(t), ctx);
                }
            }
            if ("||".equals(op)) {
                if (!canHaveOperators(left, left)) {return toBoolean(left) || toBoolean(visit(ctx.expression(1)));}
                Object other = visit(ctx.expression(1));
                java.lang.invoke.MethodHandle method = other == null ? null : lookupBinaryConvention(left.getClass(), "or", other.getClass());
                if (method == null) {return toBoolean(left) || toBoolean(other);}
                try {
                    return method.invoke(left, other);
                } catch (Throwable t) {
                    if (t instanceof RuntimeException re) throw re;
                    throw wrapException(new RuntimeException(t), ctx);
                }
            }

            Object right = visit(ctx.expression(1));
            return switch (op) {
                case "+" -> {
                    if (canHaveOperators(left, right)) {
                        java.lang.invoke.MethodHandle h = lookupBinaryConvention(left.getClass(), "add", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "shift", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield add(left, right, ctx);
                }
                case "-" -> {
                    if (canHaveOperators(left, right)) {
                        java.lang.invoke.MethodHandle h = lookupBinaryConvention(left.getClass(), "subtract", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "unshift", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "distance", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield ArithmeticOps.subtract(left, right);
                }
                case "*" -> {
                    if (canHaveOperators(left, right)) {
                        java.lang.invoke.MethodHandle h = lookupBinaryConvention(left.getClass(), "multiply", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "multiplyBy", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield multiply(left, right);
                }
                case "/" -> {
                    if (canHaveOperators(left, right)) {
                        java.lang.invoke.MethodHandle h = lookupBinaryConvention(left.getClass(), "divideBy", right.getClass());
                        if (h == null) h = lookupBinaryConvention(left.getClass(), "divide", right.getClass());
                        if (h != null) { try { yield h.invoke(left, right); } catch (Throwable t) { throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx); } }
                    }
                    yield ArithmeticOps.divide(left, right);
                }
                case "%" -> ArithmeticOps.modulo(left, right);
                case "==" -> ArithmeticOps.intEquals(left, right);
                case "!=" -> !ArithmeticOps.intEquals(left, right);
                case "<", ">", "<=", ">=" -> ArithmeticOps.relational(left, op, right);
                case "&" -> ArithmeticOps.bitAnd(left, right);
                case "|" -> {
                    if (left instanceof Enum<?> le && right instanceof Enum<?> re
                            && le.getDeclaringClass() == re.getDeclaringClass()) {
                        yield enumSetOf(le, re);
                    }
                    if (left instanceof java.util.EnumSet<?> es && right instanceof Enum<?> re
                            && !es.isEmpty()
                            && ((Enum<?>) es.iterator().next()).getDeclaringClass() == re.getDeclaringClass()) {
                        yield enumSetAdd(es, re);
                    }
                    yield ArithmeticOps.bitOr(left, right);
                }
                case "^" -> ArithmeticOps.bitXor(left, right);
                case "<<" -> ArithmeticOps.shiftLeft(left, right);
                case ">>" -> ArithmeticOps.shiftRight(left, right);
                case ">>>" -> ArithmeticOps.unsignedShiftRight(left, right);
                default -> throw createException("Unsupported operator: " + op, ctx);
            };
        } catch (InterpreterException e) {
            throw e;
        } catch (ReturnValue | BreakSignal | ContinueSignal | YieldSignal e) {
            throw e;
        } catch (Exception e) {
            throw wrapException(e, ctx);
        }
    }

    @Override
    public Object visitPowerExpression(Mvel3Parser.PowerExpressionContext ctx) {
        Object base = visit(ctx.expression(0));
        Object exponent = visit(ctx.expression(1));
        return ArithmeticOps.pow(base, exponent);
    }

    @SuppressWarnings("unchecked")
    @Override
    public Object visitRangeExpression(Mvel3Parser.RangeExpressionContext ctx) {
        Object left = visit(ctx.expression(0));
        Object right = visit(ctx.expression(1));
        if (ctx.STEP() != null) {
            Object step = visit(ctx.expression(2));
            return Progression.of(left, right, step);
        }
        return Range.closed((Comparable) left, (Comparable) right);
    }

    @SuppressWarnings("unchecked")
    @Override
    public Object visitRangeExclExpression(Mvel3Parser.RangeExclExpressionContext ctx) {
        Object left = visit(ctx.expression(0));
        Object right = visit(ctx.expression(1));
        if (ctx.STEP() != null) {
            Object step = visit(ctx.expression(2));
            return Progression.of(left, right, step);
        }
        return Range.closedOpen((Comparable) left, (Comparable) right);
    }


    private Object handleAssignment(Mvel3Parser.BinaryOperatorExpressionContext ctx) {
        Mvel3Parser.ExpressionContext leftExpr = ctx.expression(0);

        if (leftExpr instanceof Mvel3Parser.SquareBracketExpressionContext sbec) {
            return handleIndexedAssignment(sbec, () -> unwrapClassRef(visit(ctx.expression(1))), ctx);
        }

        if (leftExpr instanceof Mvel3Parser.SlicePrefixExpressionContext sliceCtx) {
            Object target = visit(sliceCtx.expression(0));
            evalContext.setIndexTarget(target);
            try {
                int    end   = ((Number) visit(sliceCtx.expression(1))).intValue();
                Object value = unwrapClassRef(visit(ctx.expression(1)));
                return handleSliceAssignment(target, 0, end, true, value, ctx);
            } finally {
                evalContext.clearIndexTarget();
            }
        }

        if (leftExpr instanceof Mvel3Parser.SlicePrefixExclExpressionContext sliceCtx) {
            Object target = visit(sliceCtx.expression(0));
            evalContext.setIndexTarget(target);
            try {
                int    end   = ((Number) visit(sliceCtx.expression(1))).intValue();
                Object value = unwrapClassRef(visit(ctx.expression(1)));
                return handleSliceAssignment(target, 0, end, false, value, ctx);
            } finally {
                evalContext.clearIndexTarget();
            }
        }

        if (leftExpr instanceof Mvel3Parser.SlicePostfixExpressionContext sliceCtx) {
            Object target = visit(sliceCtx.expression(0));
            evalContext.setIndexTarget(target);
            try {
                int    start = ((Number) visit(sliceCtx.expression(1))).intValue();
                Object value = unwrapClassRef(visit(ctx.expression(1)));
                return handleSliceAssignment(target, start, sizeOf(target), false, value, ctx);
            } finally {
                evalContext.clearIndexTarget();
            }
        }

        if (leftExpr instanceof Mvel3Parser.SliceFullExpressionContext sliceCtx) {
            Object target = visit(sliceCtx.expression(0));
            Object value  = unwrapClassRef(visit(ctx.expression(1)));
            return handleSliceAssignment(target, 0, sizeOf(target), false, value, ctx);
        }

        if (leftExpr instanceof Mvel3Parser.MemberReferenceExpressionContext mrec) {
            return handlePropertyAssignment(mrec, () -> unwrapClassRef(visit(ctx.expression(1))), ctx);
        }

        if (leftExpr instanceof Mvel3Parser.HashTagExpressionContext hashTagCtx) {
            Object value = unwrapClassRef(visit(ctx.expression(1)));
            return handleShadowAssignment(hashTagCtx, value, ctx);
        }

        String varName = extractAssignmentTarget(leftExpr);
        if (varName == null) {
            throw createException("Invalid assignment target: " + leftExpr.getText(), ctx);
        }
        Object value = unwrapClassRef(visit(ctx.expression(1)));
        if (isSetOnTarget(varName)) {
            return setProperty(withTarget, ownerOf(withTarget, withType, varName), varName, value, false, ctx);
        }
        if (!evalContext.hasVariable(varName)) {
            Object added = evalContext.addVariable(varName, typeOfNew(ctx.expression(1), value), value);
            evalContext.setStaticType(varName, staticTypeOf(ctx.expression(1), value));
            return added;
        }
        return evalContext.setVariable(varName, value);
    }

    /**
     * The type that a variable gets which is declared by its first value, as with <code>var</code>. It is only known
     * where the code itself shows it: for a literal, a calculation with these, another such variable or a cast.
     *
     * @return the type, or null if it is not known
     */
    private Class<?> typeOfNew(Mvel3Parser.ExpressionContext expr, Object value) {
        if (value == null) {return null;}
        boolean isSimple = value instanceof String || value instanceof Boolean || ArithmeticOps.asNumber(value) != null;
        if (!isSimple) {
            return expr instanceof Mvel3Parser.ObjectCreationExpressionContext creation
                   && (creation.creator().classCreatorRest() == null || creation.creator().classCreatorRest().classBody() == null)
                   ? value.getClass() : null;
        }
        return isTypeShown(expr) ? unboxed(value.getClass()) : declaredTypeOf(expr);
    }

    private boolean isTypeShown(Mvel3Parser.ExpressionContext expr) {
        if (expr instanceof Mvel3Parser.PrimaryExpressionContext primary) {
            if (primary.primary().expression() != null) {return isTypeShown(primary.primary().expression());}
            if (primary.primary().literal() != null) {return true;}
            Class<?> type = declaredTypeOf(expr);
            return type != null && (type.isPrimitive() || type == String.class);
        }
        if (expr instanceof Mvel3Parser.UnaryOperatorExpressionContext unary) {return isTypeShown(unary.expression());}
        if (expr instanceof Mvel3Parser.CastExpressionContext cast) {
            return cast.typeType(0).getText().matches("int|long|short|byte|char|float|double|boolean|String");
        }
        return expr instanceof Mvel3Parser.BinaryOperatorExpressionContext binary && !isAssignment(binary)
               && isNumberOrTypeShown(binary.expression(0)) && isNumberOrTypeShown(binary.expression(1));
    }

    /** For an operand, whose wrapper type the operator unboxes. */
    private boolean isNumberOrTypeShown(Mvel3Parser.ExpressionContext expr) {
        Class<?> type = declaredTypeOf(expr);
        return type != null && type != Number.class && (Number.class.isAssignableFrom(type) || type == Character.class
                                                        || type == Boolean.class) || isTypeShown(expr);
    }

    private static boolean isAssignment(Mvel3Parser.BinaryOperatorExpressionContext ctx) {
        return ctx.bop != null && ctx.bop.getText().endsWith("=") && !ctx.bop.getText().matches("[=!<>]=");
    }

    private Class<?> declaredTypeOf(Mvel3Parser.ExpressionContext expr) {
        String name = expr instanceof Mvel3Parser.PrimaryExpressionContext ? extractAssignmentTarget(expr) : null;
        return name == null ? null : evalContext.getVariableType(name);
    }

    private static Class<?> unboxed(Class<?> type) {
        Class<?> primitive = java.lang.invoke.MethodType.methodType(type).unwrap().returnType();
        return primitive == void.class ? type : primitive;
    }

    private Object handleShadowAssignment(Mvel3Parser.HashTagExpressionContext hashTagCtx,
                                           Object value, ParserRuleContext ctx) {
        var identifiers = hashTagCtx.qualifiedHashTag().identifier();
        if (identifiers.size() != 1) {
            throw createException("Shadow write requires a single dimension tag, got: " +
                    hashTagCtx.qualifiedHashTag().getText(), ctx);
        }
        String tag = identifiers.get(0).getText();
        Mvel3Parser.ExpressionContext innerExpr = hashTagCtx.expression();

        Object receiver = null;
        String propertyName = null;

        if (innerExpr instanceof Mvel3Parser.MemberReferenceExpressionContext memberRef) {
            receiver = visit(memberRef.expression());
            propertyName = memberRef.identifier().getText();
        } else {
            String innerText = innerExpr.getText();
            throw createException("Shadow write target must be 'receiver.property#tag', got: " +
                    innerText + "#" + tag, ctx);
        }

        if (receiver == null) {
            throw createException("Shadow write receiver evaluated to null", ctx);
        }

        Class<?> receiverClass = receiver.getClass();

        org.mvel3.shadow.ShadowSchema schema = null;
        var registry = evalContext.getShadowRegistry();
        if (registry != null) {
            schema = registry.schemaFor(receiverClass);
        }
        if (schema == null && receiverClass.isAnnotationPresent(org.mvel3.shadow.Imperfect.class)) {
            schema = org.mvel3.shadow.ShadowSchema.fromClass(receiverClass);
        }

        if (schema == null) {
            throw createException("No shadow schema for " + receiverClass.getSimpleName() +
                    " — annotate with @Imperfect or register via .shadowRegistry()", ctx);
        }
        if (!schema.hasDimension(tag)) {
            throw createException("Unknown dimension tag '" + tag + "' on " + receiverClass.getSimpleName(), ctx);
        }
        if (!schema.hasProperty(propertyName)) {
            throw createException("Unknown property '" + propertyName + "' on " + receiverClass.getSimpleName(), ctx);
        }

        int dimIdx = schema.dimensionIndex(tag);
        int propIdx = schema.propertyIndex(propertyName);

        org.mvel3.shadow.Shadow shadow;
        if (receiver instanceof org.mvel3.shadow.Shadowed shadowed) {
            shadow = shadowed.shadow();
        } else if (registry != null) {
            shadow = registry.get(receiver);
        } else {
            throw createException("Shadow write on " + receiverClass.getSimpleName() +
                    " requires either 'implements Shadowed' or a ShadowRegistry", ctx);
        }

        shadow.set(dimIdx, propIdx, value);
        return value;
    }


    /** @param assigned gives the value, which is evaluated after the target and the index */
    @SuppressWarnings("unchecked")
    private Object handleIndexedAssignment(Mvel3Parser.SquareBracketExpressionContext sbec,
                                           java.util.function.Supplier<Object> assigned,
                                           ParserRuleContext ctx) {
        Object target = visit(sbec.expression(0));
        evalContext.setIndexTarget(target);
        Object index;
        try {
            index = visit(sbec.expression(1));
        } finally {
            evalContext.clearIndexTarget();
        }
        Object value = assigned.get();
        if (target == null) {
            throw createException("Cannot index into null for assignment", ctx);
        }
        if (target instanceof java.util.List list && index instanceof Range range) {
            int begin = ((Number) range.begin()).intValue();
            int end   = ((Number) range.end()).intValue() + (range.isInclusive() ? 1 : 0);
            return MvelCollections.sliceAssign(list, begin, end, (java.util.List) value);
        }
        if (target.getClass().isArray()) {
            int idx = ((Number) index).intValue();
            java.lang.reflect.Array.set(target, idx, coerceArrayElement(target.getClass().getComponentType(), value));
            return java.lang.reflect.Array.get(target, idx);
        }
        value = toElement(value, sbec.expression(0));
        if (target instanceof java.util.List list) {
            list.set(((Number) index).intValue(), value);
            return value;
        }
        if (target instanceof java.util.Map map) {
            map.put(index, value);
            return value;
        }
        throw createException("Cannot assign to indexed target of type " + target.getClass().getName(), ctx);
    }

    /** Converts a number that is put into a list or map, if the type of that is known. */
    private Object toElement(Object value, Mvel3Parser.ExpressionContext container) {
        return ArithmeticOps.asNumber(value) == null ? value : Conversions.assign(value, elementType(container));
    }

    /** The declared type of the elements of a list or map that is in a variable, or null if it is not known. */
    private Class<?> elementType(Mvel3Parser.ExpressionContext container) {
        String name = extractAssignmentTarget(container);
        return name == null ? null : evalContext.getElementType(name);
    }

    @SuppressWarnings("unchecked")
    private Object handleSliceAssignment(Mvel3Parser.ExpressionContext targetExpr, int begin, int end, boolean inclusive,
                                         Object value, ParserRuleContext ctx) {
        Object target = visit(targetExpr);
        return handleSliceAssignment(target, begin, end, inclusive, value, ctx);
    }

    @SuppressWarnings("unchecked")
    private Object handleSliceAssignment(Object target, int begin, int end, boolean inclusive,
                                         Object value, ParserRuleContext ctx) {
        if (target == null) {
            throw createException("Cannot slice-assign into null", ctx);
        }
        if (!(target instanceof java.util.List)) {
            throw createException("Slice assignment is only supported for lists, got " + target.getClass().getName(), ctx);
        }
        int endExclusive = inclusive ? end + 1 : end;
        return MvelCollections.sliceAssign((java.util.List) target, begin, endExclusive, (java.util.List) value);
    }


    @SuppressWarnings("unchecked")
    private Object handlePropertyAssignment(Mvel3Parser.MemberReferenceExpressionContext mrec,
                                            java.util.function.Supplier<Object> assigned,
                                            ParserRuleContext ctx) {
        Object target = visit(mrec.expression());
        Object value  = assigned.get();
        if (target == null) {
            throw createException("Cannot assign property on null", ctx);
        }
        String propName = mrec.identifier() != null ? mrec.identifier().getText() : null;
        if (propName == null) {
            throw createException("Invalid property assignment target: " + mrec.getText(), ctx);
        }
        return setProperty(target, ownerOf(target, mrec.expression(), propName), propName, value, false, ctx);
    }

    /**
     * @param owner  the type that has the property: the class of the object, or the declared type
     * @param isCast whether a number may lose precision, as in a compound assignment
     * @return the value as it was assigned, which has the type of the property
     */
    @SuppressWarnings("unchecked")
    private Object setProperty(Object target, Class<?> owner, String propName, Object value, boolean isCast, ParserRuleContext ctx) {
        if (target instanceof SuperRef parent) {
            evalContext.checkMember(parent.scope().getSelf(), ctx, propName);
            Object converted = toProperty(value, parent.scope().getSuperFieldType(propName), isCast);
            parent.scope().setSuperField(propName, converted);
            return converted;
        }
        if (target instanceof java.util.Map map) {
            map.put(propName, value);
            return value;
        }
        Class<?> type = classOf(target);
        if (type != null) { // Point.count = 5
            evalContext.checkMember(target, ctx, propName);
            return setField(null, type, propName, value, isCast, ctx);
        }
        String setterName = "set" + Character.toUpperCase(propName.charAt(0)) + propName.substring(1);
        evalContext.checkMember(target, ctx, propName, setterName);
        var setter = InterpretedClass.findOwnField(owner, propName) != null
                     ? null : MethodInvoker.find(owner, setterName, new Object[]{value});
        if (setter != null) {
            Object converted = toProperty(MethodInvoker.asFunctional(value, MethodInvoker.genericParameterTypes(setter.executable())[0]),
                                          setter.executable().getParameterTypes()[0], isCast);
            MethodInvoker.invoke(target, setter, new Object[]{converted});
            return converted;
        }
        return setField(target, owner, propName, value, isCast, ctx);
    }

    private Object setField(Object target, Class<?> type, String propName, Object value, boolean isCast, ParserRuleContext ctx) {
        InterpretedClass.ClassScope scope = evalContext.getClassScope();
        try {
            java.lang.reflect.Field f = type.getField(propName);
            if (InterpretedClass.isFinal(f) && (scope == null || scope.getSelf() != target)) {
                throw createException("Cannot assign a value to final variable " + propName, ctx);
            }
            Object converted = toProperty(MethodInvoker.asFunctional(value, f.getGenericType()), f.getType(), isCast);
            f.set(target, converted);
            return converted;
        } catch (InterpreterException e) {
            throw e;
        } catch (Exception e) {
            throw createException("Cannot assign property '" + propName + "' on " + type.getName(), ctx);
        }
    }

    private static Object toProperty(Object value, Class<?> type, boolean isCast) {
        return isCast || ArithmeticOps.asNumber(value) == null || type == java.util.Date.class
               ? Conversions.argument(value, type) : Conversions.assign(value, type);
    }

    private Object getProperty(Object target, Class<?> owner, String propName, ParserRuleContext ctx) {
        if (target instanceof SuperRef) {return resolveProperty(target, owner, propName, ctx);}
        if (target instanceof java.util.Map<?,?> map) {
            if (map.containsKey(propName)) {
                return map.get(propName);
            }
        }
        Class<?> type = classOf(target);
        if (type != null) {
            try {
                return type.getField(propName).get(null);
            } catch (ReflectiveOperationException e) {
                throw createException("Cannot read '" + propName + "' of " + type.getName(), ctx);
            }
        }
        java.lang.reflect.Field own = InterpretedClass.findOwnField(owner, propName);
        if (own != null) {
            return resolveProperty(target, owner, propName, ctx);
        }
        String getterName = "get" + Character.toUpperCase(propName.charAt(0)) + propName.substring(1);
        try {
            evalContext.checkMember(target, ctx, propName, getterName, accessorName("is", propName));
            return MethodInvoker.invoke(target, getterName, new Object[0]);
        } catch (Exception e) {
            String isName = "is" + Character.toUpperCase(propName.charAt(0)) + propName.substring(1);
            try {
                return MethodInvoker.invoke(target, isName, new Object[0]);
            } catch (Exception e2) {
                try {
                    java.lang.reflect.Field f = owner.getField(propName);
                    return f.get(target);
                } catch (Exception e3) {
                    throw createException("Cannot read property '" + propName + "' on " + target.getClass().getName(), ctx);
                }
            }
        }
    }


    private Object handleCompoundAssignment(Mvel3Parser.BinaryOperatorExpressionContext ctx, String op) {
        Mvel3Parser.ExpressionContext leftExpr = ctx.expression(0);

        if (leftExpr instanceof Mvel3Parser.HashTagExpressionContext hashTagCtx) {
            var identifiers = hashTagCtx.qualifiedHashTag().identifier();
            if (identifiers.size() != 1) {
                throw createException("Shadow compound assignment requires a single dimension tag", ctx);
            }
            String                        tag       = identifiers.get(0).getText();
            Mvel3Parser.ExpressionContext innerExpr = hashTagCtx.expression();

            Object receiver     = null;
            String propertyName = null;

            if (innerExpr instanceof Mvel3Parser.MemberReferenceExpressionContext memberRef) {
                receiver     = visit(memberRef.expression());
                propertyName = memberRef.identifier().getText();
            } else {
                throw createException("Shadow compound target must be 'receiver.property#tag'", ctx);
            }

            if (receiver == null) {
                throw createException("Shadow compound receiver evaluated to null", ctx);
            }

            Class<?>                      receiverClass = receiver.getClass();
            org.mvel3.shadow.ShadowSchema schema        = null;
            var                           registry      = evalContext.getShadowRegistry();
            if (registry != null) {
                schema = registry.schemaFor(receiverClass);
            }
            if (schema == null && receiverClass.isAnnotationPresent(org.mvel3.shadow.Imperfect.class)) {
                schema = org.mvel3.shadow.ShadowSchema.fromClass(receiverClass);
            }
            if (schema == null) {
                throw createException("No shadow schema for " + receiverClass.getSimpleName() +
                        " — annotate with @Imperfect or register via .shadowRegistry()", ctx);
            }
            if (!schema.hasDimension(tag)) {
                throw createException("Unknown dimension tag '" + tag + "' on " + receiverClass.getSimpleName(), ctx);
            }
            if (!schema.hasProperty(propertyName)) {
                throw createException("Unknown property '" + propertyName + "' on " + receiverClass.getSimpleName(), ctx);
            }

            int dimIdx  = schema.dimensionIndex(tag);
            int propIdx = schema.propertyIndex(propertyName);

            org.mvel3.shadow.Shadow shadow;
            if (receiver instanceof org.mvel3.shadow.Shadowed shadowed) {
                shadow = shadowed.shadow();
            } else if (registry != null) {
                shadow = registry.get(receiver);
            } else {
                throw createException("Shadow compound on " + receiverClass.getSimpleName() +
                                      " requires 'implements Shadowed' or a ShadowRegistry", ctx);
            }

            Object current = shadow.get(dimIdx, propIdx);
            Object result  = applyCompoundOp(current, visit(ctx.expression(1)), op, ctx);
            shadow.set(dimIdx, propIdx, result);
            return result;
        }

        Place place = placeOf(leftExpr);
        if (place == null) {
            throw createException("Invalid compound assignment target: " + leftExpr.getText(), ctx);
        }
        Object   before = place.read().get(); // the right side may change it
        Object   right  = Conversions.operand(visit(ctx.expression(1)), place.type());
        Object   result = applyCompoundOp(before, right, op, ctx);
        Class<?> type   = place.type();
        if (type == null && place.keepsType() && ArithmeticOps.asNumber(before) != null) {
            type = before.getClass();
        }
        return place.write().apply(Conversions.cast(result, type)); // as in Java, it casts to the type
    }

    /**
     * Something that can be read and assigned, such as the property <code>person.age</code>.
     *
     * @param type      the type of a variable or of an element, or null if it is not known
     * @param keepsType whether it is a variable, whose number keeps its type even if that is not known
     * @param write     assigns a value, and returns it with the type of the place
     */
    private record Place(Class<?> type, boolean keepsType, java.util.function.Supplier<Object> read, java.util.function.UnaryOperator<Object> write) {}

    /**
     * Evaluates the parts of an assignment target, such as the index in <code>scores[i++]</code>. Reading and writing
     * the place do not evaluate them again.
     *
     * @return the place, or null if the expression cannot be assigned
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Place placeOf(Mvel3Parser.ExpressionContext expr) {
        if (expr instanceof Mvel3Parser.PrimaryExpressionContext pec && pec.primary().expression() != null) {
            return placeOf(pec.primary().expression());
        }

        if (expr instanceof Mvel3Parser.MemberReferenceExpressionContext mrec && mrec.identifier() != null) {
            Object target = visit(mrec.expression());
            if (target == null) {
                throw createException("Cannot change a property on null", expr);
            }
            String   name  = mrec.identifier().getText();
            Class<?> owner = ownerOf(target, mrec.expression(), name);
            return new Place(null, false, () -> getProperty(target, owner, name, expr), value -> setProperty(target, owner, name, value, true, expr));
        }

        if (expr instanceof Mvel3Parser.SquareBracketExpressionContext sbec) {
            Object target = visit(sbec.expression(0));
            if (target == null) {
                throw createException("Cannot change an element of null", expr);
            }
            evalContext.setIndexTarget(target);
            Object index;
            try {
                index = visit(sbec.expression(1));
            } finally {
                evalContext.clearIndexTarget();
            }
            if (target instanceof java.util.Map map) {
                return new Place(elementType(sbec.expression(0)), false, () -> map.get(index), value -> {
                    map.put(index, value);
                    return value;
                });
            }
            int position = ((Number) index).intValue();
            if (target instanceof java.util.List list) {
                return new Place(elementType(sbec.expression(0)), false, () -> list.get(position), value -> {
                    list.set(position, value);
                    return value;
                });
            }
            if (target.getClass().isArray()) {
                return new Place(target.getClass().getComponentType(), false, () -> java.lang.reflect.Array.get(target, position), value -> {
                    java.lang.reflect.Array.set(target, position, coerceArrayElement(target.getClass().getComponentType(), value));
                    return java.lang.reflect.Array.get(target, position);
                });
            }
            throw createException("Cannot index into " + target.getClass().getSimpleName(), expr);
        }

        String name = extractAssignmentTarget(expr);
        if (name == null) {
            return null;
        }
        if (isSetOnTarget(name)) {
            Object   target = withTarget;
            Class<?> owner  = ownerOf(target, withType, name);
            return new Place(null, false, () -> getProperty(target, owner, name, expr), value -> setProperty(target, owner, name, value, true, expr));
        }
        return new Place(evalContext.getVariableType(name), true, () -> evalContext.getVariable(name),
                         value -> evalContext.setVariable(name, value));
    }

    private static Object multiply(Object left, Object right) {
        if (left instanceof java.math.BigDecimal amount && right instanceof org.mvel3.units.Quantity<?> quantity) {
            return amount.multiply(quantity.siValue()); // as in price * 20pct
        }
        return ArithmeticOps.multiply(left, right);
    }

    private Object add(Object left, Object right, ParserRuleContext ctx) {
        return (left == null || right == null) && evalContext.addsTexts(ctx) ? String.valueOf(left) + right : ArithmeticOps.add(left, right);
    }

    private Object applyCompoundOp(Object left, Object right, String op, ParserRuleContext ctx) {
        if (left instanceof Character && right instanceof String text && !text.isEmpty()) {right = text.charAt(0);} // converted to the type of the variable
        if (canHaveOperators(left, right)) {
            java.lang.invoke.MethodHandle h = switch (op) {
                case "+=" -> {
                    var r = lookupBinaryConvention(left.getClass(), "add", right.getClass());
                    if (r == null) {r = lookupBinaryConvention(left.getClass(), "shift", right.getClass());}
                    yield r;
                }
                case "-=" -> {
                    var r = lookupBinaryConvention(left.getClass(), "subtract", right.getClass());
                    if (r == null) {r = lookupBinaryConvention(left.getClass(), "unshift", right.getClass());}
                    if (r == null) {r = lookupBinaryConvention(left.getClass(), "distance", right.getClass());}
                    yield r;
                }
                case "*=" -> {
                    var r = lookupBinaryConvention(left.getClass(), "multiply", right.getClass());
                    if (r == null) {r = lookupBinaryConvention(left.getClass(), "multiplyBy", right.getClass());}
                    yield r;
                }
                case "/=" -> {
                    var r = lookupBinaryConvention(left.getClass(), "divideBy", right.getClass());
                    if (r == null) {r = lookupBinaryConvention(left.getClass(), "divide", right.getClass());}
                    yield r;
                }
                default -> null;
            };
            if (h != null) {
                try {return h.invoke(left, right);} catch (Throwable t) {
                    throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx);
                }
            }
        }
        return switch (op) {
            case "+=" -> add(left, right, ctx);
            case "-=" -> ArithmeticOps.subtract(left, right);
            case "*=" -> multiply(left, right);
            case "/=" -> ArithmeticOps.divide(left, right);
            case "%=" -> ArithmeticOps.modulo(left, right);
            case "&=" -> ArithmeticOps.bitAnd(left, right);
            case "|=" -> ArithmeticOps.bitOr(left, right);
            case "^=" -> ArithmeticOps.bitXor(left, right);
            case "<<=" -> ArithmeticOps.shiftLeft(left, right);
            case ">>=" -> ArithmeticOps.shiftRight(left, right);
            case ">>>=" -> ArithmeticOps.unsignedShiftRight(left, right);
            default -> throw createException("Unsupported compound operator: " + op, ctx);
        };
    }


    private String extractAssignmentTarget(Mvel3Parser.ExpressionContext expr) {
        if (expr instanceof Mvel3Parser.PrimaryExpressionContext primary) {
            Mvel3Parser.PrimaryContext pc = primary.primary();
            if (pc.identifier() != null) {
                return pc.identifier().getText();
            }
        }
        return null;
    }


    static int sizeOf(Object target) {
        if (target instanceof java.util.List<?> list) return list.size();
        if (target instanceof String s) return s.length();
        if (target != null && target.getClass().isArray()) return java.lang.reflect.Array.getLength(target);
        throw new InterpreterException("Cannot determine size of " + (target == null ? "null" : target.getClass().getName()),
                0, 0, "", null, null);
    }

    static boolean toBoolean(Object val) {
        if (val instanceof Boolean b) return b;
        if (val == null) {throw new NullPointerException("null is neither true nor false");}
        throw new InterpreterException("Cannot convert to boolean: " + val, 0, 0, String.valueOf(val), null, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static java.util.EnumSet enumSetOf(Enum a, Enum b) {
        java.util.EnumSet set = java.util.EnumSet.noneOf(a.getDeclaringClass());
        set.add(a);
        set.add(b);
        return set;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static java.util.EnumSet enumSetAdd(java.util.EnumSet existing, Enum element) {
        java.util.EnumSet copy = java.util.EnumSet.copyOf(existing);
        copy.add(element);
        return copy;
    }


    @Override
    public Object visitUnaryOperatorExpression(Mvel3Parser.UnaryOperatorExpressionContext ctx) {
        String op = ctx.prefix.getText();
        if ("++".equals(op) || "--".equals(op)) {
            Place place = placeOf(ctx.expression());
            if (place == null) {
                throw createException("Invalid increment/decrement target", ctx);
            }
            Object current = place.read().get();
            Object result = "++".equals(op)
                            ? ArithmeticOps.increment(current)
                            : ArithmeticOps.decrement(current);
            return place.write().apply(Conversions.cast(result, place.type()));
        }
        if (op.equals("-")) { // the lowest numbers, which have no positive counterpart
            String digits = ctx.expression().getText().replace("_", "");
            if (digits.equals("2147483648")) {return Integer.MIN_VALUE;}
            if (digits.equalsIgnoreCase("9223372036854775808L")) {return Long.MIN_VALUE;}
        }
        Object value = visit(ctx.expression());
        try {
            return switch (op) {
                case "-" -> ArithmeticOps.negate(value);
                case "+" -> value instanceof Byte || value instanceof Short ? (Object) ((Number) value).intValue()
                            : value instanceof Character c ? (Object) (int) c : value;
                case "!" -> {
                    if (value != null && !(value instanceof Boolean) && !(value instanceof Number) && !(value instanceof String)) {
                        try {
                            java.lang.invoke.MethodHandle notMethod = lookupUnaryConvention(value.getClass(), "not");
                            if (notMethod != null) {
                                yield notMethod.invoke(value);
                            }
                        } catch (Throwable t) {
                            if (t instanceof RuntimeException re) throw re;
                            throw wrapException(t instanceof Exception ex ? ex : new RuntimeException(t), ctx);
                        }
                    }
                    yield !toBoolean(value);
                }
                case "~" -> {
                    if (value instanceof Integer i) {yield ~i;}
                    if (value instanceof Long l) {yield ~l;}
                    if (value instanceof java.math.BigInteger i) {yield i.not();}
                    if (value instanceof Byte || value instanceof Short) {yield ~((Number) value).intValue();}
                    if (value instanceof Character c) {yield ~c;}
                    throw createException("Cannot bitwise complement: " + value, ctx);
                }
                default -> throw createException("Unsupported unary operator: " + op, ctx);
            };
        } catch (InterpreterException e) {
            throw e;
        } catch (Exception e) {
            throw wrapException(e, ctx);
        }
    }

    @Override
    public Object visitPostIncrementDecrementOperatorExpression(
            Mvel3Parser.PostIncrementDecrementOperatorExpressionContext ctx) {
        Place place = placeOf(ctx.expression());
        if (place == null) {
            throw createException("Invalid increment/decrement target", ctx);
        }
        Object current = place.read().get();
        Object updated = ctx.postfix.getText().equals("++")
                         ? ArithmeticOps.increment(current)
                         : ArithmeticOps.decrement(current);
        place.write().apply(Conversions.cast(updated, place.type()));
        return current;
    }

    @Override
    public Object visitSquareBracketExpression(Mvel3Parser.SquareBracketExpressionContext ctx) {
        Object target = visit(ctx.expression(0));
        if (target == null) {
            throw createException("Cannot index into null", ctx);
        }

        evalContext.setIndexTarget(target);
        Object index;
        try {
            index = visit(ctx.expression(1));
        } finally {
            evalContext.clearIndexTarget();
        }

        if (index instanceof Range<?> range) {
            int start = ((Number) range.begin()).intValue();
            int end = ((Number) range.end()).intValue();
            return performSlice(target, start, end, range.isInclusive(), null, ctx);
        }

        if (index instanceof Progression<?> prog) {
            int start = ((Number) prog.begin()).intValue();
            int end = ((Number) prog.end()).intValue();
            int step = ((Number) prog.step()).intValue();
            boolean inclusive = !(ctx.expression(1) instanceof Mvel3Parser.RangeExclExpressionContext);
            return performSlice(target, start, end, inclusive, step, ctx);
        }

        if (target instanceof java.util.Map<?, ?> map) {
            return map.get(index);
        }
        int idx = ((Number) index).intValue();
        if (target instanceof java.util.List<?> list) {
            return list.get(idx);
        }
        if (target.getClass().isArray()) {
            if (target.getClass().getComponentType().isPrimitive()) {lastPrimitive = ctx;}
            return java.lang.reflect.Array.get(target, idx);
        }
        if (target instanceof String s) {
            lastPrimitive = ctx;
            return s.charAt(idx);
        }
        throw createException("Cannot index " + target.getClass().getName(), ctx);
    }

    @Override
    public Object visitFromEndExpression(Mvel3Parser.FromEndExpressionContext ctx) {
        Object target = evalContext.getIndexTarget();
        if (target == null) {
            throw createException("From-end expression (^) used outside of indexing context", ctx);
        }
        int n = ((Number) visit(ctx.expression())).intValue();
        return sizeOf(target) - n;
    }

    @Override
    public Object visitEndPositionExpression(Mvel3Parser.EndPositionExpressionContext ctx) {
        Object target = evalContext.getIndexTarget();
        if (target == null) {
            throw createException("End-position expression ($) used outside of indexing context", ctx);
        }
        return sizeOf(target);
    }

    @Override
    public Object visitSlicePrefixExpression(Mvel3Parser.SlicePrefixExpressionContext ctx) {
        Object target = visit(ctx.expression(0));
        if (target == null) throw createException("Cannot slice null", ctx);
        evalContext.setIndexTarget(target);
        try {
            int end = ((Number) visit(ctx.expression(1))).intValue();
            Integer step = ctx.STEP() != null ? ((Number) visit(ctx.expression(2))).intValue() : null;
            return performSlice(target, 0, end, true, step, ctx);
        } finally {
            evalContext.clearIndexTarget();
        }
    }

    @Override
    public Object visitSlicePrefixExclExpression(Mvel3Parser.SlicePrefixExclExpressionContext ctx) {
        Object target = visit(ctx.expression(0));
        if (target == null) throw createException("Cannot slice null", ctx);
        evalContext.setIndexTarget(target);
        try {
            int end = ((Number) visit(ctx.expression(1))).intValue();
            Integer step = ctx.STEP() != null ? ((Number) visit(ctx.expression(2))).intValue() : null;
            return performSlice(target, 0, end, false, step, ctx);
        } finally {
            evalContext.clearIndexTarget();
        }
    }

    @Override
    public Object visitSlicePostfixExpression(Mvel3Parser.SlicePostfixExpressionContext ctx) {
        Object target = visit(ctx.expression(0));
        if (target == null) throw createException("Cannot slice null", ctx);
        evalContext.setIndexTarget(target);
        try {
            int start = ((Number) visit(ctx.expression(1))).intValue();
            return performSlice(target, start, null, true, null, ctx);
        } finally {
            evalContext.clearIndexTarget();
        }
    }

    @Override
    public Object visitSliceFullExpression(Mvel3Parser.SliceFullExpressionContext ctx) {
        Object target = visit(ctx.expression(0));
        if (target == null) throw createException("Cannot slice null", ctx);
        evalContext.setIndexTarget(target);
        try {
            Integer step = ctx.STEP() != null ? ((Number) visit(ctx.expression(1))).intValue() : null;
            return performSlice(target, null, null, true, step, ctx);
        } finally {
            evalContext.clearIndexTarget();
        }
    }

    @SuppressWarnings("unchecked")
    private Object performSlice(Object target, Integer start, Integer end, boolean inclusive,
                                Integer step, ParserRuleContext ctx) {
        int size = sizeOf(target);
        int s = start != null ? start : 0;
        int e = end != null ? end : size - (inclusive ? 1 : 0);

        if (step != null) {
            if (target instanceof java.util.List<?> list) {
                return MvelCollections.slice((java.util.List<Object>) list, s, e, step, inclusive);
            }
            if (target instanceof String str) {
                return MvelCollections.sliceString(str, s, e, step, inclusive);
            }
            throw createException("Step slicing not supported for " + target.getClass().getName(), ctx);
        }

        int endExclusive = inclusive ? e + 1 : e;
        endExclusive = Math.min(endExclusive, size);
        s = Math.max(0, s);

        if (target instanceof java.util.List<?> list) {
            return new java.util.ArrayList<>(list.subList(s, endExclusive));
        }
        if (target instanceof String str) {
            return str.substring(s, endExclusive);
        }
        if (target.getClass().isArray()) {
            int len = endExclusive - s;
            Object result = java.lang.reflect.Array.newInstance(target.getClass().getComponentType(), len);
            System.arraycopy(target, s, result, 0, len);
            return result;
        }
        throw createException("Cannot slice " + target.getClass().getName(), ctx);
    }

    @Override
    public Object visitInstanceOfOperatorExpression(Mvel3Parser.InstanceOfOperatorExpressionContext ctx) {
        Object value = visit(ctx.expression());
        if (value == null) {return false;}
        if (ctx.typeType() != null) {
            String   typeName = ctx.typeType().getText();
            Class<?> type     = evalContext.resolveClass(typeName);
            return type.isInstance(value);
        }
        return matches(ctx.pattern(), value);
    }

    /** Whether the value fits the pattern. If so, the names in the pattern are declared. */
    private boolean matches(Mvel3Parser.PatternContext pattern, Object value) {
        String type = pattern.typeType().getText();
        if (!"var".equals(type) && !evalContext.resolveClass(type).isInstance(value)
            && !(value != null && isPrimitiveOf(type, value))) {
            return false;
        }
        if (pattern.variableDeclaratorId() != null) {
            evalContext.declareVariable(pattern.variableDeclaratorId().getText(), value);
            if (!"var".equals(type)) {evalContext.setVariableType(pattern.variableDeclaratorId().getText(), evalContext.resolveClass(type));}
            return true;
        }

        java.lang.reflect.RecordComponent[] components = value.getClass().getRecordComponents();
        var parts = pattern.componentPatternList() == null
                    ? java.util.List.<Mvel3Parser.ComponentPatternContext>of()
                    : pattern.componentPatternList().componentPattern();
        if (components == null || components.length != parts.size()) {
            throw createException("The pattern does not fit the components of " + value.getClass().getName(), pattern);
        }
        for (int i = 0; i < components.length; i++) {
            Mvel3Parser.ComponentPatternContext part = parts.get(i);
            if (part.VAR() == null && part.pattern() == null) {continue;}
            Object component = MethodInvoker.invoke(value, components[i].getName(), new Object[0]);
            if (part.VAR() != null) {
                evalContext.declareVariable(part.identifier().getText(), component);
            } else if (component == null && takesAny(part.pattern(), components[i].getType())) {
                evalContext.declareVariable(part.pattern().variableDeclaratorId().getText(), null);
            } else if (!matches(part.pattern(), component)) {
                return false;
            }
        }
        return true;
    }

    /** Whether the pattern takes every value of the type, and so null as well. */
    private boolean takesAny(Mvel3Parser.PatternContext pattern, Class<?> type) {
        return pattern.variableDeclaratorId() != null && evalContext.resolveClass(pattern.typeType().getText()).isAssignableFrom(type);
    }

    private static boolean isPrimitiveOf(String typeName, Object value) {
        return java.lang.invoke.MethodType.methodType(value.getClass()).unwrap().returnType().getName().equals(typeName);
    }

    // switch with rules: "case 1 -> ..." as a statement or a value, and "case 1: yield ...;"


    @Override
    public Object visitMatchExpressionAlt(Mvel3Parser.MatchExpressionAltContext ctx) {
        return visitMatchExpression(ctx.matchExpression());
    }

    public Object visitMatchExpression(Mvel3Parser.MatchExpressionContext ctx) {
        Object eventObj = visit(ctx.expression());
        if (!(eventObj instanceof java.util.Map)) {
            throw new InterpreterException("match() event must be a Map, got: " +
                                           (eventObj == null ? "null" : eventObj.getClass().getName()),
                                           0, 0, expression, null, null);
        }
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> event = (java.util.Map<String, Object>) eventObj;

        org.mvel3.pattern.StructuralPattern pattern = buildStructuralPattern(ctx.structuralPattern());
        return org.mvel3.pattern.StructuralPatternEvaluator.evaluate(pattern, event);
    }

    private org.mvel3.pattern.StructuralPattern buildStructuralPattern(
            Mvel3Parser.StructuralPatternContext ctx) {
        java.util.List<org.mvel3.pattern.FieldPredicate> predicates = new java.util.ArrayList<>();

        if (ctx.fieldPredicateList() != null) {
            buildFieldPredicates("", ctx.fieldPredicateList(), predicates);
        }

        java.util.Optional<org.mvel3.pattern.WhereGuard> guard = java.util.Optional.empty();
        if (ctx.WHERE() != null) {
            String whereText = MatchExpressionConverter.expressionText(ctx.expression());
            guard = java.util.Optional.of(new org.mvel3.pattern.WhereGuard(whereText));
        }

        return new org.mvel3.pattern.StructuralPattern(predicates, guard);
    }

    private void buildFieldPredicates(String prefix,
                                      Mvel3Parser.FieldPredicateListContext ctx,
                                      java.util.List<org.mvel3.pattern.FieldPredicate> predicates) {
        for (Mvel3Parser.FieldPredicateContext fieldCtx : ctx.fieldPredicate()) {
            String fieldName = fieldCtx.identifier().getText();
            String fullPath  = prefix.isEmpty() ? fieldName : prefix + "." + fieldName;

            if (fieldCtx.fieldPredicateValue() != null) {
                predicates.add(buildFieldPredicateValue(fullPath, fieldCtx.fieldPredicateValue()));
            } else if (fieldCtx.fieldPredicateList() != null) {
                buildFieldPredicates(fullPath, fieldCtx.fieldPredicateList(), predicates);
            }
        }
    }

    private org.mvel3.pattern.FieldPredicate buildFieldPredicateValue(String fieldPath,
                                                                      Mvel3Parser.FieldPredicateValueContext ctx) {
        if (ctx.PREFIX_KW() != null) {
            String arg = unquotePatternLiteral(ctx.STRING_LITERAL(0).getText());
            return new org.mvel3.pattern.FieldPredicate(fieldPath,
                                                        org.mvel3.pattern.PredicateType.PREFIX, arg);
        }

        if (ctx.MATCHES() != null) {
            String arg = unquotePatternLiteral(ctx.STRING_LITERAL(0).getText());
            return new org.mvel3.pattern.FieldPredicate(fieldPath,
                                                        org.mvel3.pattern.PredicateType.REGEX, arg);
        }

        if (!ctx.STRING_LITERAL().isEmpty()) {
            java.util.List<String> values = ctx.STRING_LITERAL().stream()
                                               .map(t -> unquotePatternLiteral(t.getText()))
                                               .collect(java.util.stream.Collectors.toList());
            if (values.size() == 1) {
                return new org.mvel3.pattern.FieldPredicate(fieldPath,
                                                            org.mvel3.pattern.PredicateType.EXACT, values.get(0));
            }
            return new org.mvel3.pattern.FieldPredicate(fieldPath,
                                                        org.mvel3.pattern.PredicateType.EXACT_OR, values);
        }

        String exprText = MatchExpressionConverter.expressionText(ctx.expression());
        return new org.mvel3.pattern.FieldPredicate(fieldPath,
                                                    org.mvel3.pattern.PredicateType.EXPRESSION, exprText);
    }

    private String unquotePatternLiteral(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\");
        }
        return s;
    }

    @Override
    public Object visitExpressionSwitch(Mvel3Parser.ExpressionSwitchContext ctx) {
        boolean isStatement = ctx.getParent() instanceof Mvel3Parser.StatementContext statement
                              && statement.statementExpression == ctx;
        Object value = handleSwitchRules(ctx.switchExpression(), isStatement);
        return isNumeric(value) && NumericTypes.isStandalone(ctx)
               ? toCommonType(value, ctx, ctx.switchExpression())
               : value;
    }

    private Object handleSwitchRules(Mvel3Parser.SwitchExpressionContext ctx, boolean isStatement) {
        Object      selector = visit(ctx.expression());
        EvalContext outer    = evalContext;
        evalContext = new EvalContext(outer);
        try {
            java.util.List<Mvel3Parser.SwitchLabeledRuleContext> rules = ctx.switchLabeledRule();
            int first = findRule(rules, selector);
            if (first < 0) {
                if (isStatement && selector != null) {
                    return null;
                }
                throw selector == null ? nullAccess("No case for null", ctx) : createException("No case for " + selector, ctx);
            }
            if (rules.get(first).ARROW() != null) {
                return runOutcome(rules.get(first).switchRuleOutcome());
            }
            Object result = null;
            for (Mvel3Parser.SwitchLabeledRuleContext rule : rules.subList(first, rules.size())) {
                result = runOutcome(rule.switchRuleOutcome());
            }
            return result;
        } catch (YieldSignal e) {
            return e.getValue();
        } catch (BreakSignal e) {
            if (e.getLabel() != null) {throw e;}
            return null;
        } finally {
            evalContext = outer;
        }
    }

    /** The index of the rule for the value: the default rule only if no other fits, wherever it stands. */
    private int findRule(java.util.List<Mvel3Parser.SwitchLabeledRuleContext> rules, Object selector) {
        int defaultRule = -1;
        for (int i = 0; i < rules.size(); i++) {
            Mvel3Parser.SwitchLabeledRuleContext rule = rules.get(i);
            if (rule.DEFAULT() != null) {
                defaultRule = i;
            }
            if (rule.NULL_LITERAL() != null && selector == null) {
                return i;
            }
            if (rule.expressionList() != null
                && rule.expressionList().expression().stream().anyMatch(label -> isCaseFor(label, selector))) {
                return i;
            }
            if (rule.casePattern().stream().anyMatch(label -> selector != null && matches(label.pattern(), selector))
                && (rule.guard() == null || toBoolean(visit(rule.guard().expression())))) {
                return i;
            }
        }
        return selector == null ? -1 : defaultRule; // as in Java, null is only taken by "case null"
    }

    private boolean isCaseFor(Mvel3Parser.ExpressionContext label, Object selector) {
        if (selector instanceof Enum<?> constant && extractAssignmentTarget(label) != null) {
            return constant.name().equals(label.getText());
        }
        Object value = visit(label);
        return selector == null ? value == null : ArithmeticOps.intEquals(selector, value);
    }

    private Object runOutcome(Mvel3Parser.SwitchRuleOutcomeContext outcome) {
        if (outcome.block() != null) {
            return visit(outcome.block());
        }
        Object result = null;
        for (Mvel3Parser.BlockStatementContext statement : outcome.blockStatement()) {
            result = visitBlockStatement(statement);
        }
        return result;
    }

    @Override
    public Object visitCastExpression(Mvel3Parser.CastExpressionContext ctx) {
        Object value = visit(ctx.expression());
        if (ctx.typeType().size() > 1) {
            if (value == null) {return null;}
            Class<?>[] types = new Class<?>[ctx.typeType().size()];
            for (int i = 0; i < types.length; i++) {
                types[i] = evalContext.resolveClass(ctx.typeType(i).getText());
            }
            Object proxied = org.mvel3.trait.TraitProxy.autoCast(types, value);
            if (proxied != null) {return proxied;}
            return types[0].cast(value);
        }
        String                    typeName = ctx.typeType(0).getText();
        org.mvel3.trait.MetaModel mm       = evalContext.getMetaModel();
        if (mm != null && mm.getType(typeName) != null) {
            if (value == null) {return null;}
            return org.mvel3.trait.TraitProxy.create(mm, typeName, value);
        }
        Class<?> type = evalContext.resolveClassOrVariable(typeName);
        if (value == null) {return null;}
        value = Conversions.cast(MethodInvoker.isFunctionalInterface(type) ? MethodInvoker.asFunctional(value, evalContext.resolveType(typeName)) : value, type);
        if (type == String.class) {return String.valueOf(value);}
        Object autoProxied = org.mvel3.trait.TraitProxy.autoCast(type, value);
        if (autoProxied != null) {return autoProxied;}
        return MethodInvoker.boxType(type).cast(value);
    }

    @Override
    public Object visitHashTagExpression(Mvel3Parser.HashTagExpressionContext ctx) {
        var qualifiedHashTag = ctx.qualifiedHashTag();
        var identifiers      = qualifiedHashTag.identifier();

        // Priority 0: Shadow access — check BEFORE visit(ctx.expression())
        if (identifiers.size() == 1) {
            String tag          = identifiers.get(0).getText();
            Object shadowResult = tryShadowAccessInterpreted(ctx.expression(), tag);
            if (shadowResult != SHADOW_NOT_MATCHED) {
                return shadowResult;
            }
        }

        Object result = visit(ctx.expression());

        if (identifiers.size() > 1) {
            // Qualified hash tag: expression#provider.setName
            String providerName = identifiers.get(0).getText();
            String setName      = identifiers.get(identifiers.size() - 1).getText();
            Object providerObj  = evalContext.getVariable(providerName);
            if (providerObj instanceof org.mvel3.imperfect.fuzzy.FuzzySetProvider fsp) {
                if (!(result instanceof org.mvel3.units.Quantity<?> q)) {
                    throw createException("Qualified #" + providerName + "." + setName
                                          + " requires a Quantity, got " + (result == null ? "null" : result.getClass().getSimpleName()), ctx);
                }
                if (qualifiedHashTag.expressionList() != null) {
                    Object[] args = qualifiedHashTag.expressionList().expression().stream()
                                                    .map(this::visit).toArray();
                    return org.mvel3.imperfect.fuzzy.FuzzyOps.evaluate(q, fsp, setName, args);
                }
                return org.mvel3.imperfect.fuzzy.FuzzyOps.evaluate(q, fsp, setName);
            }
            throw createException("Cannot resolve provider '" + providerName + "' for qualified hash tag", ctx);
        }

        // Unqualified hash tag: expression#tag (existing behavior)
        String tag = identifiers.get(0).getText();

        // Evaluate hash-tag arguments (e.g. #belief(FLU) → args = [FLU])
        Object[] hashTagArgs = null;
        if (qualifiedHashTag.expressionList() != null) {
            hashTagArgs = qualifiedHashTag.expressionList().expression().stream()
                                           .map(this::visit).toArray();
        }
        Object[] invokeArgs = new Object[1 + (hashTagArgs != null ? hashTagArgs.length : 0)];
        invokeArgs[0] = result;
        if (hashTagArgs != null) {
            System.arraycopy(hashTagArgs, 0, invokeArgs, 1, hashTagArgs.length);
        }
        // As in compiled mode, the text of a number literal is passed if possible, to keep its exact decimal value
        String   literalText = numberLiteralText(ctx.expression(), result);
        Object[] literalArgs = null;
        if (literalText != null) {
            literalArgs    = invokeArgs.clone();
            literalArgs[0] = literalText;
        }

        // Priority 1: static method via imports (e.g. temperature#celsius → celsius(temperature))
        for (String imp : evalContext.getImports()) {
            try {
                int lastDot = imp.lastIndexOf('.');
                if (lastDot < 0) {continue;}
                String tail = imp.substring(lastDot + 1);
                if (tail.equals("*") || tail.equals(tag)) {
                    String   className = tail.equals("*") ? imp.substring(0, lastDot) : imp.substring(0, lastDot);
                    Class<?> cls       = Class.forName(className);
                    if (literalArgs != null) {
                        java.lang.reflect.Method m = MethodInvoker.findMostSpecificStatic(cls, tag, literalArgs);
                        if (m != null) {
                            return m.invoke(null, literalArgs);
                        }
                    }
                    java.lang.reflect.Method m = MethodInvoker.findMostSpecificStatic(cls, tag, invokeArgs);
                    if (m != null) {
                        return m.invoke(null, invokeArgs);
                    }
                }
            } catch (ClassNotFoundException ignored) {
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw createException("Error invoking #" + tag + ": " + e.getCause().getMessage(), ctx);
            } catch (IllegalAccessException | IllegalArgumentException e) {
                throw createException("Cannot invoke #" + tag + ": " + e.getMessage(), ctx);
            }
        }

        // Priority 2: fuzzy evaluation (non-Currency Quantity with provider in scope)
        if (result instanceof org.mvel3.units.Quantity<?> q) {
            var fsp = evalContext.getFuzzySetProvider();
            if (fsp != null) {
                return org.mvel3.imperfect.fuzzy.FuzzyOps.evaluate(q, fsp, tag);
            }
        }

        throw createException("Cannot apply '#' modifier with tag '" + tag
                              + "' on " + (result == null ? "null" : result.getClass().getSimpleName()), ctx);
    }

    private static String numberLiteralText(Mvel3Parser.ExpressionContext exprCtx, Object value) {
        if (!(exprCtx instanceof Mvel3Parser.PrimaryExpressionContext pec) || pec.primary().literal() == null) {
            return null;
        }
        String text = exprCtx.getText();
        if (value instanceof Integer) {return text;}
        if (value instanceof Long) {return text.replaceFirst("[lL]$", "");}
        if (value instanceof Double || value instanceof Float) {return text.replaceFirst("[dDfF]$", "");}
        return null;
    }

    private static final Object SHADOW_NOT_MATCHED = new Object();

    private Object tryShadowAccessInterpreted(Mvel3Parser.ExpressionContext exprCtx, String tag) {
        Object receiver     = null;
        String propertyName = null;

        if (exprCtx instanceof Mvel3Parser.MemberReferenceExpressionContext memberRef) {
            receiver     = visit(memberRef.expression());
            propertyName = memberRef.identifier().getText();
        }

        if (receiver == null || propertyName == null) {return SHADOW_NOT_MATCHED;}

        Class<?> receiverClass = receiver.getClass();

        org.mvel3.shadow.ShadowSchema schema   = null;
        var                           registry = evalContext.getShadowRegistry();
        if (registry != null) {
            schema = registry.schemaFor(receiverClass);
        }
        if (schema == null && receiverClass.isAnnotationPresent(org.mvel3.shadow.Imperfect.class)) {
            schema = org.mvel3.shadow.ShadowSchema.fromClass(receiverClass);
        }

        if (schema == null || !schema.hasDimension(tag) || !schema.hasProperty(propertyName)) {
            return SHADOW_NOT_MATCHED;
        }

        int dimIdx  = schema.dimensionIndex(tag);
        int propIdx = schema.propertyIndex(propertyName);

        org.mvel3.shadow.Shadow shadow;
        if (receiver instanceof org.mvel3.shadow.Shadowed shadowed) {
            shadow = shadowed.shadow();
        } else if (registry != null) {
            shadow = registry.get(receiver);
        } else {
            return SHADOW_NOT_MATCHED;
        }

        return shadow.get(dimIdx, propIdx);
    }


    @Override
    public Object visitInlineCastExpression(Mvel3Parser.InlineCastExpressionContext ctx) {
        Object                    value    = visit(ctx.expression(0));
        String                    typeName = ctx.typeType().getText();
        org.mvel3.trait.MetaModel mm       = evalContext.getMetaModel();
        Object                    cast;
        if (mm != null && mm.getType(typeName) != null) {
            cast = (value == null) ? null : org.mvel3.trait.TraitProxy.create(mm, typeName, value);
        } else {
            Class<?> type        = evalContext.resolveClass(typeName);
            Object   autoProxied = (value != null) ? org.mvel3.trait.TraitProxy.autoCast(type, value) : null;
            cast = (autoProxied != null) ? autoProxied : castTo(value, type);
        }
        if (ctx.identifier() != null) {
            String memberName = ctx.identifier().getText();
            if (ctx.arguments() != null) {
                Object[] args = evaluateArguments(ctx.arguments());
                return invokeMethod(cast, cast == null ? null : ownerOf(cast, evalContext.resolveClass(typeName), memberName, args.length), memberName, args, ctx);
            }
            return resolveProperty(cast, cast == null ? null : ownerOf(cast, evalContext.resolveClass(typeName), memberName), memberName, ctx);
        }
        if (ctx.expression().size() > 1) {
            Object index = visit(ctx.expression(1));
            if (cast instanceof java.util.List<?> list) {return list.get(((Number) index).intValue());}
            if (cast instanceof java.util.Map<?, ?> map) {return map.get(index);}
            if (cast.getClass().isArray()) {return java.lang.reflect.Array.get(cast, ((Number) index).intValue());}
        }
        return cast;
    }

    private static Object castTo(Object value, Class<?> type) {
        if (value == null) {return null;}
        if (type.isInstance(value)) {return value;}
        value = Conversions.cast(value, type);
        if (value instanceof String s && (type.isPrimitive() || Number.class.isAssignableFrom(type))) {
            if (type == int.class || type == Integer.class) {return Integer.parseInt(s);}
            if (type == long.class || type == Long.class) {return Long.parseLong(s);}
            if (type == double.class || type == Double.class) {return Double.parseDouble(s);}
            if (type == float.class || type == Float.class) {return Float.parseFloat(s);}
        }
        return MethodInvoker.boxType(type).cast(value);
    }

    @Override
    public Object visitTernaryExpression(Mvel3Parser.TernaryExpressionContext ctx) {
        Object value = visit(ctx.expression(toBoolean(visit(ctx.expression(0))) ? 1 : 2));
        return isNumeric(value) ? toCommonType(value, ctx, ctx) : value;
    }

    private static boolean isNumeric(Object value) {
        return value instanceof Number || value instanceof Character;
    }

    /** The types of conditionals and switches that were evaluated, which are the same each time. */
    private final java.util.Map<ParserRuleContext, java.util.Optional<Class<?>>> commonTypes = new java.util.IdentityHashMap<>();

    private Object toCommonType(Object value, ParserRuleContext ctx, ParserRuleContext branches) {
        java.util.Optional<Class<?>> type = commonTypes.get(ctx);
        if (type == null) {
            type = java.util.Optional.ofNullable(new NumericTypes(evalContext).of(branches));
            commonTypes.put(ctx, type);
        }
        return type.isPresent() ? Conversions.cast(value, type.get()) : value;
    }

    @Override
    public Object visitElvisExpression(Mvel3Parser.ElvisExpressionContext ctx) {
        Object left = visit(ctx.expression(0));
        return left != null ? left : visit(ctx.expression(1));
    }


    @Override
    public Object visitMemberReferenceExpression(Mvel3Parser.MemberReferenceExpressionContext ctx) {
        InterpretedClass.ClassScope scope = evalContext.getClassScope();
        Call                        call  = callOf(ctx);
        if (scope != null) {
            if (call != null && ctx.expression().getText().equals("super")) { // super.toString()
                return scope.callSuper(null, call.name(), evaluateArguments(call.arguments()));
            }
            if (call != null && ctx.expression().getText().equals("this") && scope.hasPrivateMethod(call.name())) {
                Object[] args   = evaluateArguments(call.arguments());
                var      method = scope.findMethod(call.name(), args);
                return method != null ? scope.call(method, args) : dispatchCall(scope.getSelf(), ctx, args);
            }
            if (ctx.SUPER() != null && ctx.superSuffix().identifier() != null && ctx.superSuffix().arguments() != null) { // Iterable.super.spliterator()
                return scope.callSuper(evalContext.resolveClass(ctx.expression().getText()), ctx.superSuffix().identifier().getText(),
                                       evaluateArguments(ctx.superSuffix().arguments()));
            }
            if (ctx.THIS() != null) { // Point.this
                for (; scope != null; scope = scope.getOuterClassScope()) {
                    if (scope.getOwner().getSimpleName().equals(ctx.expression().getText())) {return scope.getSelf();}
                }
            }
        }
        Object target = resolveTarget(ctx);
        if (target instanceof PackagePrefix pp) {
            return tryResolveFqcn(pp, ctx);
        }
        if (target instanceof ClassRef cr) {
            return dispatchStatic(cr.cls(), ctx);
        }
        if (target == null) {
            throw nullAccess("Cannot access member on null", ctx);
        }
        if (ctx.innerCreator() != null) {return createInner(target, ctx.innerCreator(), ctx);}
        return dispatchInstance(target, ctx);
    }

    /** A call of a method, as in <code>shelf.first(3)</code> or <code>shelf.<String>first(3)</code>. */
    private record Call(String name, Mvel3Parser.ArgumentsContext arguments) {}

    /** The call after the dot, or null if there is none. */
    private static Call callOf(Mvel3Parser.MemberReferenceExpressionContext ctx) {
        if (ctx.methodCall() != null) {
            return new Call(ctx.methodCall().identifier().getText(), ctx.methodCall().arguments());
        }
        var generic = ctx.explicitGenericInvocation() == null ? null : ctx.explicitGenericInvocation().explicitGenericInvocationSuffix();
        return generic == null || generic.identifier() == null ? null : new Call(generic.identifier().getText(), generic.arguments());
    }

    @Override
    public Object visitImperfectOperatorExpression(Mvel3Parser.ImperfectOperatorExpressionContext ctx) {
        String name       = ctx.bop.getText();
        var    registered = InterpreterValidator.operator(evalContext.getOperators(), name, true);
        if (registered == null) {
            throw createException(InterpreterValidator.unknownOperator(name, true), ctx);
        }
        return callOperator(registered, ctx.expression(0), ctx.expressionList(), ctx.expression(1), ctx);
    }

    /** Calls an operator that the application registered. */
    private Object callOperator(org.mvel3.operator.OperatorDescriptor operator, Mvel3Parser.ExpressionContext left,
                                Mvel3Parser.ExpressionListContext argList, Mvel3Parser.ExpressionContext right,
                                ParserRuleContext ctx) {
        Object[] args = new Object[operator.totalParams()];
        args[operator.leftParamIndex()]  = unwrapClassRef(visit(left));
        args[operator.rightParamIndex()] = unwrapClassRef(visit(right));
        Object[] inline = argList == null ? new Object[0]
                                          : argList.expression().stream().map(this::visit).map(Mvel3InterpreterVisitor::unwrapClassRef).toArray();
        int[] argIndices = operator.argParamIndices();
        for (int i = 0; i < argIndices.length && i < inline.length; i++) {
            args[argIndices[i]] = inline[i];
        }
        Class<?>[] params = operator.method().getParameterTypes();
        try {
            for (int i = 0; i < args.length; i++) {
                args[i] = Conversions.assign(args[i], params[i]);
            }
            Object instance = null;
            if (operator.lifecycle() == org.mvel3.operator.Lifecycle.MANAGED) {
                instance = evalContext.getOperators().getInstance(operator.name());
            } else if (operator.isInstance()) {
                int count = Math.min(inline.length, operator.totalConstructorParams());
                instance = constructInstance(operator.declaringClass(), java.util.Arrays.copyOf(inline, count), ctx);
            }
            return operator.method().invoke(instance, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw wrapException(e.getCause() instanceof Exception cause ? cause : e, ctx);
        } catch (Exception e) {
            throw wrapException(e, ctx);
        }
    }

    @Override
    public Object visitInfixOperatorExpression(Mvel3Parser.InfixOperatorExpressionContext ctx) {
        String  operatorName = ctx.infixIdentifier().getText();
        boolean imperfect    = ctx.TILDE() != null;
        var     registered   = InterpreterValidator.operator(evalContext.getOperators(), operatorName, imperfect);
        if (registered != null) {
            return callOperator(registered, ctx.expression(0), ctx.expressionList(), ctx.expression(1), ctx);
        }
        if ("in".equals(operatorName) && !imperfect) {
            Object left  = visit(ctx.expression(0));
            Object right = visit(ctx.expression(1));
            try {
                return org.mvel3.MvelRuntime.in(left, right);
            } catch (IllegalArgumentException e) {
                throw createException(e.getMessage(), ctx);
            }
        }
        throw createException(InterpreterValidator.unknownOperator(operatorName, imperfect), ctx);
    }


    private Object resolveTarget(Mvel3Parser.MemberReferenceExpressionContext ctx) {
        if (ctx.expression() instanceof Mvel3Parser.PrimaryExpressionContext pec
            && pec.primary().identifier() != null) {
            String name = pec.primary().identifier().getText();
            if (evalContext.hasVariable(name)) {
                return evalContext.getVariable(name);
            }
            try {
                return new ClassRef(evalContext.resolveClass(name));
            } catch (Exception e) {
                return new PackagePrefix(name);
            }
        }
        return visit(ctx.expression());
    }

    private Object tryResolveFqcn(PackagePrefix pp, Mvel3Parser.MemberReferenceExpressionContext ctx) {
        String memberName = ctx.identifier() != null ? ctx.identifier().getText() : null;
        if (memberName != null) {
            String fqcn = pp.prefix() + "." + memberName;
            try {
                return new ClassRef(evalContext.resolveClass(fqcn));
            } catch (Exception e) {
                return new PackagePrefix(fqcn);
            }
        }
        Call call = callOf(ctx);
        if (call != null) {
            try {
                Class<?> cls = evalContext.resolveClass(pp.prefix());
                return dispatchStatic(cls, ctx);
            } catch (Exception e) {
                throw createException("Cannot resolve type: " + pp.prefix(), ctx);
            }
        }
        throw createException("Cannot resolve type: " + pp.prefix(), ctx);
    }

    private Object dispatchStatic(Class<?> cls, Mvel3Parser.MemberReferenceExpressionContext ctx) {
        Call call = callOf(ctx);
        if (call != null) {
            String   methodName = call.name();
            Object[] args       = evaluateArguments(call.arguments());
            try {
                return MethodInvoker.invokeStatic(cls, methodName, args, method -> setLastCall(ctx, method));
            } catch (Exception e) {
                throw wrapException(e, ctx);
            }
        }
        if (ctx.identifier() != null) {
            String propName = ctx.identifier().getText();
            try {
                java.lang.reflect.Field f = cls.getField(propName);
                return f.get(null);
            } catch (Exception e) {
                for (Class<?> inner : cls.getDeclaredClasses()) {
                    if (inner.getSimpleName().equals(propName)) {
                        return new ClassRef(inner);
                    }
                }
                throw createException("Cannot resolve static field '" + propName + "' on " + cls.getName(), ctx);
            }
        }
        return cls;
    }


    private static boolean isLong(String literal) {
        return literal.endsWith("L") || literal.endsWith("l");
    }

    /** The number with these bits, of which the first may be the sign. */
    private static Number parseBits(String digits, int radix) {
        String text = digits.replace("_", "");
        return isLong(text) ? (Number) Long.parseUnsignedLong(text.substring(0, text.length() - 1), radix)
                            : (Number) Integer.parseUnsignedInt(text, radix);
    }

    private static final Object ARRAY_METHOD_NOT_HANDLED = new Object();

    private Object dispatchCall(Object target, Mvel3Parser.MemberReferenceExpressionContext ctx, Object[] args) {
        String methodName = callOf(ctx).name();
        if (target != null && target.getClass().isArray()) {
            Object result = tryDispatchArrayMethod(target, methodName, TypedArgument.valuesOf(args), ctx);
            if (result != ARRAY_METHOD_NOT_HANDLED) {
                return result;
            }
        }
        try {
            return invokeMethod(target, ownerOf(target, ctx.expression(), methodName, args.length), methodName, args, ctx);
        } catch (Exception e) {
            if (e instanceof org.mvel3.collections.MVELConstraintViolationException) {
                throw e;
            }
            throw wrapException(e, ctx);
        }
    }

    private Object dispatchInstance(Object target, Mvel3Parser.MemberReferenceExpressionContext ctx) {
        Call call = callOf(ctx);
        if (call != null) {
            return dispatchCall(target, ctx, evaluateArguments(call.arguments()));
        }
        if (ctx.identifier() != null) {
            return resolveProperty(target, ownerOf(target, ctx.expression(), ctx.identifier().getText()), ctx.identifier().getText(), ctx);
        }
        throw createException("Unsupported member reference: " + ctx.getText(), ctx);
    }

    private static final java.util.Set<String> PRIMITIVE_ARRAY_METHODS = java.util.Set.of(
            "filter", "map", "sorted", "distinct",
            "sum", "count", "reduce", "min", "max", "average",
            "anyMatch", "allMatch", "noneMatch", "forEach");

    private static final java.util.Set<String> OBJECT_ARRAY_METHODS = java.util.Set.of(
            "filter", "sorted", "distinct",
            "count", "reduce", "min", "max",
            "anyMatch", "allMatch", "noneMatch", "forEach");

    private Object tryDispatchArrayMethod(Object array, String methodName, Object[] args,
                                          org.antlr.v4.runtime.ParserRuleContext ctx) {
        Class<?>              componentType = array.getClass().getComponentType();
        boolean               isPrimitive   = componentType.isPrimitive();
        java.util.Set<String> recognized    = isPrimitive ? PRIMITIVE_ARRAY_METHODS : OBJECT_ARRAY_METHODS;
        if (!recognized.contains(methodName)) {
            return ARRAY_METHOD_NOT_HANDLED;
        }

        int length = java.lang.reflect.Array.getLength(array);

        return switch (methodName) {
            case "filter" -> arrayFilter(array, length, componentType, (InterpretedLambda) args[0]);
            case "map" -> arrayMap(array, length, componentType, (InterpretedLambda) args[0]);
            case "sorted" -> arraySorted(array, length, componentType);
            case "distinct" -> arrayDistinct(array, length, componentType);
            case "sum" -> arraySum(array, length);
            case "count" -> (long) length;
            case "min" -> arrayMinMax(array, length, true, ctx);
            case "max" -> arrayMinMax(array, length, false, ctx);
            case "average" -> arrayAverage(array, length, ctx);
            case "reduce" -> arrayReduce(array, length, args);
            case "anyMatch" -> arrayAnyMatch(array, length, (InterpretedLambda) args[0]);
            case "allMatch" -> arrayAllMatch(array, length, (InterpretedLambda) args[0]);
            case "noneMatch" -> arrayNoneMatch(array, length, (InterpretedLambda) args[0]);
            case "forEach" -> {
                arrayForEach(array, length, (InterpretedLambda) args[0]);
                yield null;
            }
            default -> ARRAY_METHOD_NOT_HANDLED;
        };
    }

    private Object arrayFilter(Object array, int length, Class<?> componentType, InterpretedLambda predicate) {
        java.util.List<Object> results = new java.util.ArrayList<>();
        for (int i = 0; i < length; i++) {
            Object elem = java.lang.reflect.Array.get(array, i);
            Object test = predicate.invoke(this, elem);
            if (isTruthy(test)) {
                results.add(elem);
            }
        }
        return listToTypedArray(results, componentType);
    }

    private Object arrayMap(Object array, int length, Class<?> componentType, InterpretedLambda mapper) {
        java.util.List<Object> results = new java.util.ArrayList<>();
        for (int i = 0; i < length; i++) {
            Object elem = java.lang.reflect.Array.get(array, i);
            results.add(mapper.invoke(this, elem));
        }
        return listToTypedArray(results, componentType);
    }

    private Object arraySorted(Object array, int length, Class<?> componentType) {
        Object copy = java.lang.reflect.Array.newInstance(componentType, length);
        System.arraycopy(array, 0, copy, 0, length);
        if (copy instanceof int[] a) {java.util.Arrays.sort(a);} else if (copy instanceof long[] a) {
            java.util.Arrays.sort(a);
        } else if (copy instanceof double[] a) {java.util.Arrays.sort(a);} else if (copy instanceof float[] a) {
            java.util.Arrays.sort(a);
        } else if (copy instanceof short[] a) {java.util.Arrays.sort(a);} else if (copy instanceof byte[] a) {
            java.util.Arrays.sort(a);
        } else if (copy instanceof char[] a) {java.util.Arrays.sort(a);} else {java.util.Arrays.sort((Object[]) copy);}
        return copy;
    }

    @SuppressWarnings("unchecked")
    private Object arrayDistinct(Object array, int length, Class<?> componentType) {
        java.util.LinkedHashSet<Object> seen = new java.util.LinkedHashSet<>();
        for (int i = 0; i < length; i++) {
            seen.add(java.lang.reflect.Array.get(array, i));
        }
        return listToTypedArray(new java.util.ArrayList<>(seen), componentType);
    }

    private Object arraySum(Object array, int length) {
        if (array instanceof int[] a) {
            int s = 0;
            for (int v : a) {s += v;}
            return s;
        }
        if (array instanceof long[] a) {
            long s = 0;
            for (long v : a) {s += v;}
            return s;
        }
        if (array instanceof double[] a) {
            double s = 0;
            for (double v : a) {s += v;}
            return s;
        }
        if (array instanceof float[] a) {
            double s = 0;
            for (float v : a) {s += v;}
            return s;
        }
        if (array instanceof short[] a) {
            int s = 0;
            for (short v : a) {s += v;}
            return s;
        }
        if (array instanceof byte[] a) {
            int s = 0;
            for (byte v : a) {s += v;}
            return s;
        }
        return 0;
    }

    @SuppressWarnings("unchecked")
    private Object arrayMinMax(Object array, int length, boolean isMin,
                               org.antlr.v4.runtime.ParserRuleContext ctx) {
        if (length == 0) {throw createException("No value present", ctx);}
        if (array instanceof int[] a) {
            return isMin ? java.util.Arrays.stream(a).min().orElseThrow() : java.util.Arrays.stream(a).max().orElseThrow();
        }
        if (array instanceof long[] a) {
            return isMin ? java.util.Arrays.stream(a).min().orElseThrow() : java.util.Arrays.stream(a).max().orElseThrow();
        }
        if (array instanceof double[] a) {
            return isMin ? java.util.Arrays.stream(a).min().orElseThrow() : java.util.Arrays.stream(a).max().orElseThrow();
        }
        if (array instanceof Object[] a) {
            java.util.stream.Stream<Object> stream = java.util.Arrays.stream(a);
            return isMin
                   ? stream.min((x, y) -> ((Comparable<Object>) x).compareTo(y)).orElseThrow()
                   : stream.max((x, y) -> ((Comparable<Object>) x).compareTo(y)).orElseThrow();
        }
        throw createException("min/max not supported for this array type", ctx);
    }

    private Object arrayAverage(Object array, int length, org.antlr.v4.runtime.ParserRuleContext ctx) {
        if (length == 0) {throw createException("No value present", ctx);}
        if (array instanceof int[] a) {return java.util.Arrays.stream(a).average().orElseThrow();}
        if (array instanceof long[] a) {return java.util.Arrays.stream(a).average().orElseThrow();}
        if (array instanceof double[] a) {return java.util.Arrays.stream(a).average().orElseThrow();}
        throw createException("average not supported for this array type", ctx);
    }

    private Object arrayReduce(Object array, int length, Object[] args) {
        Object            identity    = args[0];
        InterpretedLambda accumulator = (InterpretedLambda) args[1];
        Object            result      = identity;
        for (int i = 0; i < length; i++) {
            Object elem = java.lang.reflect.Array.get(array, i);
            result = accumulator.invoke(this, result, elem);
        }
        return result;
    }

    private boolean arrayAnyMatch(Object array, int length, InterpretedLambda predicate) {
        for (int i = 0; i < length; i++) {
            if (isTruthy(predicate.invoke(this, java.lang.reflect.Array.get(array, i)))) {
                return true;
            }
        }
        return false;
    }

    private boolean arrayAllMatch(Object array, int length, InterpretedLambda predicate) {
        for (int i = 0; i < length; i++) {
            if (!isTruthy(predicate.invoke(this, java.lang.reflect.Array.get(array, i)))) {
                return false;
            }
        }
        return true;
    }

    private boolean arrayNoneMatch(Object array, int length, InterpretedLambda predicate) {
        for (int i = 0; i < length; i++) {
            if (isTruthy(predicate.invoke(this, java.lang.reflect.Array.get(array, i)))) {
                return false;
            }
        }
        return true;
    }

    private void arrayForEach(Object array, int length, InterpretedLambda action) {
        for (int i = 0; i < length; i++) {
            Object elem = java.lang.reflect.Array.get(array, i);
            action.invoke(this, elem);
        }
    }

    private static boolean isTruthy(Object value) {
        if (value == null) {return false;}
        if (value instanceof Boolean b) {return b;}
        if (value instanceof Number n) {return n.intValue() != 0;}
        return true;
    }


    @Override
    public Object visitNullSafeExpression(Mvel3Parser.NullSafeExpressionContext ctx) {
        Object target = visit(ctx.expression());
        if (target == null) {
            return null;
        }
        String memberName = ctx.identifier().getText();
        if (ctx.arguments() != null) {
            Object[] args = evaluateArguments(ctx.arguments());
            try {
                return invokeMethod(target, ownerOf(target, ctx.expression(), memberName, args.length), memberName, args, ctx);
            } catch (Exception e) {
                throw wrapException(e, ctx);
            }
        }
        return resolveProperty(target, ownerOf(target, ctx.expression(), memberName), memberName, ctx);
    }

    @Override
    public Object visitNullAssertExpression(Mvel3Parser.NullAssertExpressionContext ctx) {
        Object target = visit(ctx.expression());
        if (target == null) {
            throw createException("Non-null assertion failed: '" + ctx.expression().getText() + "' is null", ctx);
        }
        String memberName = ctx.identifier().getText();
        if (ctx.arguments() != null) {
            Object[] args = evaluateArguments(ctx.arguments());
            try {
                return invokeMethod(target, ownerOf(target, ctx.expression(), memberName, args.length), memberName, args, ctx);
            } catch (Exception e) {
                throw wrapException(e, ctx);
            }
        }
        return resolveProperty(target, ownerOf(target, ctx.expression(), memberName), memberName, ctx);
    }


    @Override
    public Object visitOoPathNavigationExpression(Mvel3Parser.OoPathNavigationExpressionContext ctx) {
        Object root = visit(ctx.expression());
        if (root == null) {
            return java.util.List.of();
        }

        java.util.List<Object> current = new java.util.ArrayList<>();
        current.add(root);
        boolean collectionEncountered = false;

        java.util.List<Mvel3Parser.OoPathSegmentContext> segments = ctx.ooPathSegment();
        int                                              i        = 0;
        while (i < segments.size()) {
            Mvel3Parser.OoPathSegmentContext segment = segments.get(i);
            if (isGraphPatternSegment(segment)) {
                java.util.List<org.mvel3.oopath.PatternStep> patternSteps = new java.util.ArrayList<>();
                while (i < segments.size() && isGraphPatternSegment(segments.get(i))) {
                    collectPatternSteps(segments.get(i), patternSteps);
                    i++;
                }
                org.mvel3.oopath.PatternNFA nfa        = org.mvel3.oopath.PatternNFA.compile(patternSteps);
                Class<?>                    selectType = findSelectionType(patternSteps);
                if (selectType == null) {selectType = Object.class;}
                java.util.List<Object> next = new java.util.ArrayList<>();
                for (Object element : current) {
                    if (element == null) {continue;}
                    var                   engine  = new org.mvel3.oopath.GraphPatternEngine<>(nfa, selectType, evalContext.getMetaModel());
                    java.util.Iterator<?> matches = engine.match(element);
                    while (matches.hasNext()) {
                        next.add(matches.next());
                    }
                }
                current               = next;
                collectionEncountered = true;
            } else {
                java.util.List<Object> next = new java.util.ArrayList<>();
                String fieldName = segment.identifier() != null && segment.graphPatternQuantifier() == null
                                   ? segment.identifier().getText() : null;
                boolean hasExpression = segment.expression() != null;

                for (Object element : current) {
                    if (element == null) {continue;}
                    Object value = fieldName != null ? getPropertyViaAccessor(element, fieldName, segment) : element;
                    if (value == null) {continue;}

                    if (isCollectionOrArray(value)) {
                        collectionEncountered = true;
                        for (Object item : toIterable(value)) {
                            if (item == null) {continue;}
                            if (hasExpression && !evaluateOoPathPredicate(item, segment)) {continue;}
                            next.add(item);
                        }
                    } else {
                        if (hasExpression && !evaluateOoPathPredicate(value, segment)) {continue;}
                        next.add(value);
                    }
                }
                current = next;
                i++;
            }
        }

        if (!collectionEncountered) {
            return current.isEmpty() ? null : current.get(0);
        }
        return current;
    }

    private boolean isGraphPatternSegment(Mvel3Parser.OoPathSegmentContext segment) {
        if (segment.LT() != null && segment.GT() != null) {return true;}
        if (segment.RANGE_EXCL() != null) {return true;}
        if (segment.MUL() != null && segment.identifier() == null) {return true;}
        if (segment.graphPatternAlternation() != null) {return true;}
        if (segment.graphPatternQuantifier() != null) {return true;}
        return false;
    }

    private void collectPatternSteps(Mvel3Parser.OoPathSegmentContext segment, java.util.List<org.mvel3.oopath.PatternStep> steps) {
        if (segment.RANGE_EXCL() != null) {
            steps.add(org.mvel3.oopath.PatternStep.wildcard().star());
            Class<?>                     type    = resolveGraphPatternType(segment.identifier().getText());
            org.mvel3.oopath.PatternStep selStep = org.mvel3.oopath.PatternStep.select(type);
            if (segment.expression() != null) {
                Mvel3Parser.OoPathSegmentContext capturedSegment = segment;
                selStep = selStep.where(o -> evaluateOoPathPredicate(o, capturedSegment));
            }
            steps.add(selStep);
            return;
        }
        if (segment.LT() != null && segment.GT() != null && segment.graphPatternAlternation() == null) {
            Class<?>                     type    = resolveGraphPatternType(segment.identifier().getText());
            org.mvel3.oopath.PatternStep selStep = org.mvel3.oopath.PatternStep.select(type);
            if (segment.expression() != null) {
                Mvel3Parser.OoPathSegmentContext capturedSegment = segment;
                selStep = selStep.where(o -> evaluateOoPathPredicate(o, capturedSegment));
            }
            steps.add(selStep);
            return;
        }
        if (segment.MUL() != null && segment.identifier() == null) {
            org.mvel3.oopath.PatternStep step = org.mvel3.oopath.PatternStep.wildcard();
            step = applyGraphPatternQuantifier(step, segment.graphPatternQuantifier());
            steps.add(step);
            return;
        }
        if (segment.graphPatternAlternation() != null) {
            org.mvel3.oopath.PatternStep step = buildGroupStep(segment.graphPatternAlternation());
            step = applyGraphPatternQuantifier(step, segment.graphPatternQuantifier());
            steps.add(step);
            return;
        }
        if (segment.graphPatternQuantifier() != null && segment.identifier() != null) {
            Class<?>                     type = resolveGraphPatternType(segment.identifier().getText());
            org.mvel3.oopath.PatternStep step = org.mvel3.oopath.PatternStep.type(type);
            step = applyGraphPatternQuantifier(step, segment.graphPatternQuantifier());
            if (segment.expression() != null) {
                Mvel3Parser.OoPathSegmentContext capturedSegment = segment;
                step = step.where(o -> evaluateOoPathPredicate(o, capturedSegment));
            }
            steps.add(step);
        }
    }

    private org.mvel3.oopath.PatternStep applyGraphPatternQuantifier(org.mvel3.oopath.PatternStep step, Mvel3Parser.GraphPatternQuantifierContext qCtx) {
        if (qCtx == null) {return step;}
        if (qCtx.MUL() != null) {return step.star();}
        if (qCtx.ADD() != null) {return step.plus();}
        if (qCtx.QUESTION() != null) {return step.optional();}
        java.util.List<org.antlr.v4.runtime.tree.TerminalNode> literals = qCtx.DECIMAL_LITERAL();
        if (literals.size() == 1) {
            return step.times(Integer.parseInt(literals.get(0).getText()));
        }
        if (literals.size() == 2) {
            return step.range(Integer.parseInt(literals.get(0).getText()), Integer.parseInt(literals.get(1).getText()));
        }
        return step;
    }

    private org.mvel3.oopath.PatternStep buildGroupStep(Mvel3Parser.GraphPatternAlternationContext altCtx) {
        java.util.List<java.util.List<org.mvel3.oopath.PatternStep>> alternatives = new java.util.ArrayList<>();
        for (Mvel3Parser.GraphPatternSequenceContext seqCtx : altCtx.graphPatternSequence()) {
            java.util.List<org.mvel3.oopath.PatternStep> seq = new java.util.ArrayList<>();
            for (Mvel3Parser.GraphPatternStepContext stepCtx : seqCtx.graphPatternStep()) {
                org.mvel3.oopath.PatternStep step = buildAtomStep(stepCtx.graphPatternAtom());
                step = applyGraphPatternQuantifier(step, stepCtx.graphPatternQuantifier());
                if (stepCtx.expression() != null) {
                    Mvel3Parser.ExpressionContext predExpr = stepCtx.expression();
                    step = step.where(o -> evaluateOoPathPredicate(o, predExpr));
                }
                seq.add(step);
            }
            alternatives.add(seq);
        }
        @SuppressWarnings("unchecked")
        java.util.List<org.mvel3.oopath.PatternStep>[] altArray = alternatives.toArray(new java.util.List[0]);
        return org.mvel3.oopath.PatternStep.group(altArray);
    }

    private org.mvel3.oopath.PatternStep buildAtomStep(Mvel3Parser.GraphPatternAtomContext atomCtx) {
        if (atomCtx.MUL() != null) {
            return org.mvel3.oopath.PatternStep.wildcard();
        }
        if (atomCtx.LT() != null) {
            Class<?> type = resolveGraphPatternType(atomCtx.identifier().getText());
            return org.mvel3.oopath.PatternStep.select(type);
        }
        if (atomCtx.graphPatternAlternation() != null) {
            return buildGroupStep(atomCtx.graphPatternAlternation());
        }
        Class<?> type = resolveGraphPatternType(atomCtx.identifier().getText());
        return org.mvel3.oopath.PatternStep.type(type);
    }

    private Class<?> resolveGraphPatternType(String typeName) {
        try {
            return evalContext.resolveClass(typeName);
        } catch (Exception e) {
            throw new InterpreterException("Cannot resolve type '" + typeName + "' in graph pattern", 0, 0, expression, typeName, e);
        }
    }

    private Class<?> findSelectionType(java.util.List<org.mvel3.oopath.PatternStep> steps) {
        for (org.mvel3.oopath.PatternStep step : steps) {
            if (step instanceof org.mvel3.oopath.PatternStep.SelectionStep sel) {
                return sel.targetType();
            }
        }
        return null;
    }


    private Object getPropertyViaAccessor(Object element, String fieldName, org.antlr.v4.runtime.ParserRuleContext ctx) {
        if (element == null) {return null;}
        org.mvel3.trait.DataAccessor accessor = findAccessorWithFallback(element);
        if (accessor != null && accessor.has(element, fieldName)) {
            return accessor.get(element, fieldName);
        }
        return getProperty(element, element.getClass(), fieldName, ctx);
    }

    private org.mvel3.trait.DataAccessor findAccessorWithFallback(Object target) {
        org.mvel3.trait.MetaModel metaModel = evalContext.getMetaModel();
        if (metaModel != null) {
            org.mvel3.trait.DataAccessor accessor = metaModel.findAccessor(target);
            if (accessor != null) {return accessor;}
        }
        return REFLECTIVE_ACCESSOR;
    }

    private boolean evaluateOoPathPredicate(Object element, Mvel3Parser.OoPathSegmentContext segment) {
        EvalContext scopedCtx = new EvalContext(evalContext);
        populateOoPathScope(scopedCtx, element, segment);
        EvalContext saved = this.evalContext;
        this.evalContext = scopedCtx;
        try {
            Object result = visit(segment.expression());
            return toBoolean(result);
        } finally {
            this.evalContext = saved;
        }
    }

    private boolean evaluateOoPathPredicate(Object element, Mvel3Parser.ExpressionContext predExpr) {
        EvalContext scopedCtx = new EvalContext(evalContext);
        populateOoPathScope(scopedCtx, element, null);
        EvalContext saved = this.evalContext;
        this.evalContext = scopedCtx;
        try {
            Object result = visit(predExpr);
            return toBoolean(result);
        } finally {
            this.evalContext = saved;
        }
    }

    private void populateOoPathScope(EvalContext ctx, Object element, Mvel3Parser.OoPathSegmentContext segment) {
        org.mvel3.trait.DataAccessor accessor = findAccessorWithFallback(element);
        for (String propName : accessor.propertyNames(element)) {
            try {
                ctx.declareVariable(propName, accessor.get(element, propName));
            } catch (Exception e) {
                int line   = segment != null ? segment.getStart().getLine() : 0;
                int column = segment != null ? segment.getStart().getCharPositionInLine() : 0;
                throw new InterpreterException("Failed to read property '" + propName + "' on " + element.getClass().getName(), line, column, expression, propName, e);
            }
        }
    }

    private static boolean isCollectionOrArray(Object value) {
        return value instanceof Iterable<?> || value.getClass().isArray();
    }

    private static Iterable<?> toIterable(Object value) {
        if (value instanceof Iterable<?> iter) {return iter;}
        if (value.getClass().isArray()) {
            if (value instanceof Object[] arr) {return java.util.Arrays.asList(arr);}
            int                    len  = java.lang.reflect.Array.getLength(value);
            java.util.List<Object> list = new java.util.ArrayList<>(len);
            for (int i = 0; i < len; i++) {list.add(java.lang.reflect.Array.get(value, i));}
            return list;
        }
        return java.util.List.of(value);
    }

    @Override
    public Object visitCompactWithExpression(Mvel3Parser.CompactWithExpressionContext ctx) {
        String name   = ctx.identifier().getText();
        Object target = evalContext.getVariable(name);
        if (target == null) {
            throw createException("Cannot apply compact-with on null: " + name, ctx);
        }
        Object   previousWithTarget = this.withTarget;
        Class<?> previousWithType   = this.withType;
        this.withTarget = target;
        this.withType   = new DeclaredTypes(evalContext).classOf(name, ctx);
        try {
            for (Mvel3Parser.CompactWithAssignmentContext assignment : ctx.compactWithAssignment()) {
                String property = assignment.identifier().getText();
                setProperty(target, ownerOf(target, withType, property), property, unwrapClassRef(visit(assignment.expression())), false, assignment);
            }
        } finally {
            this.withTarget = previousWithTarget;
            this.withType   = previousWithType;
        }
        return target;
    }

    @Override
    public Object visitModifyStatement(Mvel3Parser.ModifyStatementContext ctx) {
        String name = ctx.identifier().getText();
        if (withTarget == null && !evalContext.hasVariable(name)) {
            throw createException("Undefined variable: " + name, ctx);
        }
        Object target = evalContext.hasVariable(name) ? evalContext.getVariable(name) : getProperty(withTarget, ownerOf(withTarget, withType, name), name, ctx);
        if (target == null) {
            throw createException("Cannot apply modify on null", ctx);
        }
        return executeOnTarget(target, new DeclaredTypes(evalContext).classOf(name, ctx), ctx.statement());
    }

    @Override
    public Object visitWithStatement(Mvel3Parser.WithStatementContext ctx) {
        Object target = visit(ctx.expression());
        if (target == null) {
            throw createException("Cannot apply with on null", ctx);
        }
        return executeOnTarget(target, new DeclaredTypes(evalContext).classOf(ctx.expression()), ctx.statement());
    }

    /** Whether an assignment to the name in a with-block goes to the object, and not to a variable. */
    private boolean isSetOnTarget(String name) {
        if (withTarget == null) {return false;}
        if (withTarget instanceof java.util.Map || !evalContext.hasVariable(name)) {return true;}
        String setter = accessorName("set", name);
        for (java.lang.reflect.Method method : withTarget.getClass().getMethods()) {
            if (method.getParameterCount() == 1 && (method.getName().equals(setter) || method.getName().equals(name))) {return true;}
        }
        try {
            withTarget.getClass().getField(name);
            return true;
        } catch (NoSuchFieldException e) {
            return false;
        }
    }

    private Object executeOnTarget(Object target, Class<?> type, java.util.List<Mvel3Parser.StatementContext> statements) {
        Object   previousWithTarget = this.withTarget;
        Class<?> previousWithType   = this.withType;
        this.withTarget = target;
        this.withType   = type;
        try {
            for (Mvel3Parser.StatementContext stmt : statements) {
                visitStatement(stmt);
            }
        } finally {
            this.withTarget = previousWithTarget;
            this.withType   = previousWithType;
        }
        return null;
    }

    @Override
    public Object visitMethodCallExpression(Mvel3Parser.MethodCallExpressionContext ctx) {
        if (ctx.methodCall().identifier() == null) {
            throw createException("Only the first statement of a constructor can call another one", ctx);
        }
        String methodName = ctx.methodCall().identifier().getText();
        if (withTarget != null) {
            Object[] args = evaluateArguments(ctx.methodCall().arguments());
            try {
                return invokeMethod(withTarget, ownerOf(withTarget, withType, methodName, args.length), methodName, args, ctx);
            } catch (Exception e) {
                throw wrapException(e, ctx);
            }
        }
        InterpretedClass.ClassScope scope = evalContext.getClassScope();
        if (scope != null) {
            Object[] args = evaluateArguments(ctx.methodCall().arguments());
            for (; scope != null; scope = scope.getOuterClassScope()) {
                var method = scope.findMethod(methodName, args);
                if (method != null) {return scope.call(method, args);}
            }
        }
        java.util.List<Class<?>> owners = evalContext.getStaticImportsOf(methodName);
        if (!owners.isEmpty()) {
            Object[] args = evaluateArguments(ctx.methodCall().arguments());
            for (Class<?> owner : owners) {
                if (MethodInvoker.hasStatic(owner, methodName, args)) {
                    try {
                        return MethodInvoker.invokeStatic(owner, methodName, args, method -> setLastCall(ctx, method));
                    } catch (Exception e) {
                        throw wrapException(e, ctx);
                    }
                }
            }
        }
        throw createException("No method " + methodName + " is known here", ctx);
    }

    @Override
    public Object visitExpressionLambda(Mvel3Parser.ExpressionLambdaContext ctx) {
        var lambdaCtx = ctx.lambdaExpression();
        var paramsCtx = lambdaCtx.lambdaParameters();

        java.util.List<String> paramNames = new java.util.ArrayList<>();

        if (!paramsCtx.identifier().isEmpty()) {
            for (var id : paramsCtx.identifier()) {
                paramNames.add(id.getText());
            }
        } else if (paramsCtx.formalParameterList() != null) {
            for (var fp : paramsCtx.formalParameterList().formalParameter()) {
                paramNames.add(fp.variableDeclaratorId().identifier().getText());
            }
        } else if (paramsCtx.lambdaLVTIList() != null) {
            for (var lvti : paramsCtx.lambdaLVTIList().lambdaLVTIParameter()) {
                paramNames.add(lvti.identifier().getText());
            }
        }

        org.antlr.v4.runtime.tree.ParseTree body;
        if (lambdaCtx.lambdaBody().expression() != null) {
            body = lambdaCtx.lambdaBody().expression();
        } else {
            body = lambdaCtx.lambdaBody().block();
        }

        return new InterpretedLambda(paramNames, body, evalContext, expression);
    }

    @Override
    public Object visitMethodReferenceExpression(Mvel3Parser.MethodReferenceExpressionContext ctx) {
        String methodName = ctx.identifier() != null ? ctx.identifier().getText() : null;

        if (ctx.expression() != null) {
            if (ctx.expression() instanceof Mvel3Parser.PrimaryExpressionContext pec
                && pec.primary().identifier() != null) {
                String name = pec.primary().identifier().getText();
                if (evalContext.hasVariable(name)) {
                    Object target = evalContext.getVariable(name);
                    if (target == null) {throw createException("Cannot create method reference on null", ctx);}
                    Class<?> declared = declaredClassOf(pec, target);
                    return declared == null || declared.isPrimitive() ? new InterpretedMethodReference(target, methodName)
                                                                      : new InterpretedMethodReference(target, declared, methodName);
                }
                Class<?> type = evalContext.resolveClass(name);
                return new InterpretedMethodReference(type, methodName).in(evalContext);
            }
            Object target = unwrapClassRef(visit(ctx.expression()));
            if (target == null) {
                throw createException("Cannot create method reference on null", ctx);
            }
            if (target instanceof Class<?> type) {return new InterpretedMethodReference(type, methodName).in(evalContext);}
            Class<?> declared = declaredClassOf(ctx.expression(), target);
            return declared == null || declared.isPrimitive() ? new InterpretedMethodReference(target, methodName)
                                                              : new InterpretedMethodReference(target, declared, methodName);
        }

        if (ctx.typeType() != null) {
            if (ctx.NEW() != null) {
                Class<?> componentType = resolveArrayComponentType(ctx.typeType());
                Class<?> created       = componentType != null ? componentType.arrayType() : resolveTypeFromTypeType(ctx.typeType());
                return new InterpretedMethodReference(created, InterpretedMethodReference.CONSTRUCTOR).in(evalContext);
            }
            String   typeName = ctx.typeType().getText();
            Class<?> type     = evalContext.resolveClass(typeName);
            return new InterpretedMethodReference(type, methodName).in(evalContext);
        }

        if (ctx.classType() != null) {
            return new InterpretedMethodReference(evalContext.resolveClass(ctx.classType().getText()),
                                                  InterpretedMethodReference.CONSTRUCTOR).in(evalContext);
        }

        throw createException("Unsupported method reference: " + ctx.getText(), ctx);
    }

    @Override
    public Object visitObjectCreationExpression(Mvel3Parser.ObjectCreationExpressionContext ctx) {
        Mvel3Parser.CreatorContext creator = ctx.creator();
        if (creator.classCreatorRest() != null) {
            // The name without its type arguments, which may follow any part of it: Outer<String>.Inner<Long>
            String className = creator.createdName().identifier().stream()
                                      .map(org.antlr.v4.runtime.RuleContext::getText)
                                      .collect(java.util.stream.Collectors.joining("."));
            Class<?> clazz = evalContext.resolveClass(className);
            Object[] args  = evaluateArguments(creator.classCreatorRest().arguments());
            if (creator.classCreatorRest().classBody() != null) {
                return createAnonymousClass(clazz, null, args, creator.classCreatorRest().classBody(), ctx);
            }
            return constructInstance(clazz, args, ctx);
        }
        if (creator.arrayCreatorRest() != null) {
            String                              typeName      = creator.createdName().getText();
            Class<?>                            componentType = evalContext.resolveClass(typeName);
            Mvel3Parser.ArrayCreatorRestContext acr           = creator.arrayCreatorRest();
            if (acr.arrayInitializer() != null) {
                int extraDims = (int) acr.children.stream().filter(c -> c.getText().equals("[")).count();
                Class<?> actualType = componentType;
                for (int d = 0; d < extraDims; d++) {
                    actualType = java.lang.reflect.Array.newInstance(actualType, 0).getClass();
                }
                return buildArrayFromInitializer(actualType, acr.arrayInitializer());
            }
            if (!acr.expression().isEmpty()) {
                int[] dims = new int[acr.expression().size()];
                for (int i = 0; i < dims.length; i++) {
                    dims[i] = ((Number) visit(acr.expression(i))).intValue();
                }
                return java.lang.reflect.Array.newInstance(componentType, dims);
            }
        }
        throw createException("Unsupported object creation: " + ctx.getText(), ctx);
    }

    private Object createAnonymousClass(Class<?> type, InterpretedClass parentCode, Object[] args, Mvel3Parser.ClassBodyContext body, ParserRuleContext ctx) {
        try {
            return InterpretedClass.anonymous(type, parentCode, body, evalContext, expression).create(args);
        } catch (IllegalArgumentException e) {
            throw createException(e.getMessage(), ctx);
        }
    }

    @Override
    public Object visitLocalTypeDeclaration(Mvel3Parser.LocalTypeDeclarationContext ctx) {
        try {
            evalContext.declareClass(InterpretedClass.declared(ctx, evalContext, expression));
        } catch (IllegalArgumentException e) {
            throw createException(e.getMessage(), ctx);
        }
        return null;
    }

    /** Evaluates the arguments of super(...) or this(...). */
    Object[] argumentsOf(Mvel3Parser.ArgumentsContext arguments, EvalContext context) {
        evalContext = context;
        return evaluateArguments(arguments);
    }

    /** Runs the statements of a constructor. */
    void run(java.util.List<Mvel3Parser.BlockStatementContext> statements, EvalContext context) {
        evalContext = context;
        statements.forEach(this::visit);
    }

    /** The value that a field starts with. */
    Object initializerValue(Mvel3Parser.VariableInitializerContext initializer, Class<?> type, EvalContext context) {
        evalContext = context;
        return initializer.arrayInitializer() != null ? buildArrayFromInitializer(type, initializer.arrayInitializer())
                                                      : unwrapClassRef(visit(initializer.expression()));
    }

    private Object buildArrayFromInitializer(Class<?> arrayType, Mvel3Parser.ArrayInitializerContext init) {
        Class<?> componentType = arrayType.getComponentType();
        java.util.List<Object> values = new java.util.ArrayList<>();
        for (Mvel3Parser.VariableInitializerContext vi : init.variableInitializer()) {
            if (vi.arrayInitializer() != null) {
                values.add(buildArrayFromInitializer(componentType, vi.arrayInitializer()));
            } else {
                values.add(visit(vi.expression()));
            }
        }
        Object array = java.lang.reflect.Array.newInstance(componentType, values.size());
        for (int i = 0; i < values.size(); i++) {
            java.lang.reflect.Array.set(array, i, coerceArrayElement(componentType, values.get(i)));
        }
        return array;
    }

    private static Object coerceArrayElement(Class<?> componentType, Object value) {
        return Conversions.assign(value, componentType);
    }


    /** Creates an object of an inner class for another object, as in <code>order.new Line(3)</code>. */
    private Object createInner(Object outer, Mvel3Parser.InnerCreatorContext creator, ParserRuleContext ctx) {
        String                       name = creator.identifier().getText();
        Object[]                     args = evaluateArguments(creator.classCreatorRest().arguments());
        Mvel3Parser.ClassBodyContext body = creator.classCreatorRest().classBody();
        InterpretedClass             code = InterpretedClass.innerClassOf(outer, name);
        if (code != null) {
            return body != null ? createAnonymousClass(code.getType(), code, args, body, ctx) : constructInstance(code.getType(), code, args, ctx);
        }
        for (Class<?> c = outer.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> inner : c.getDeclaredClasses()) {
                if (inner.getSimpleName().equals(name)) {
                    Object[] all = new Object[args.length + 1];
                    all[0] = outer;
                    System.arraycopy(args, 0, all, 1, args.length);
                    return body != null ? createAnonymousClass(inner, null, all, body, ctx) : constructInstance(inner, all, ctx);
                }
            }
        }
        throw createException("No class " + name + " in " + outer.getClass().getName(), ctx);
    }

    private Object constructInstance(Class<?> clazz, Object[] args, org.antlr.v4.runtime.ParserRuleContext ctx) {
        return constructInstance(clazz, null, args, ctx);
    }

    /** @param code the code of the class if it belongs to a certain object, or null */
    private Object constructInstance(Class<?> clazz, InterpretedClass code, Object[] args, org.antlr.v4.runtime.ParserRuleContext ctx) {
        if (InterpretedObject.class.isAssignableFrom(clazz)) {
            if (clazz.isEnum() || java.lang.reflect.Modifier.isAbstract(clazz.getModifiers())) {
                throw createException("No object of " + clazz.getSimpleName() + " can be created: it is "
                                      + (clazz.isEnum() ? "an enum" : clazz.isInterface() ? "an interface" : "abstract"), ctx);
            }
            try {
                args = InterpretedClass.withCode(clazz, args, code, evalContext);
            } catch (IllegalArgumentException e) {
                throw createException(e.getMessage(), ctx);
            }
        }
        var c = MethodInvoker.Target.select(java.util.List.of(clazz.getConstructors()), args);
        if (c != null) {
            try {
                return c.executable().newInstance(c.arguments(args));
            } catch (java.lang.reflect.InvocationTargetException e) {
                if (e.getCause() instanceof Exception cause) {throw wrapException(cause, ctx);}
                throw MethodInvoker.sneaky(e.getCause());
            } catch (Exception e) {
                throw wrapException(e, ctx);
            }
        }
        throw createException("No matching constructor for " + clazz.getSimpleName()
                              + " with " + (args.length - (InterpretedObject.class.isAssignableFrom(clazz) ? 1 : 0)) + " argument(s)", ctx);
    }

    private static Class<?> boxType(Class<?> c) {
        return MethodInvoker.boxType(c);
    }


    @Override
    public Object visitBlock(Mvel3Parser.BlockContext ctx) {
        EvalContext outer = evalContext;
        evalContext = new EvalContext(outer);
        try {
            Object result = null;
            for (Mvel3Parser.BlockStatementContext bs : ctx.blockStatement()) {
                result = visitBlockStatement(bs);
            }
            return result;
        } finally {
            evalContext = outer;
        }
    }

    @Override
    public Object visitBlockStatement(Mvel3Parser.BlockStatementContext ctx) {
        if (ctx.localVariableDeclaration() != null) {
            return visitLocalVariableDeclaration(ctx.localVariableDeclaration());
        }
        if (ctx.statement() != null) {
            return visitStatement(ctx.statement());
        }
        return ctx.localTypeDeclaration() != null ? visitLocalTypeDeclaration(ctx.localTypeDeclaration()) : null;
    }

    @Override
    public Object visitStatement(Mvel3Parser.StatementContext ctx) {
        if (ctx.blockLabel != null) {
            return visit(ctx.blockLabel);
        }
        if (ctx.IF() != null) {
            return handleIfStatement(ctx);
        }
        if (ctx.FOR() != null) {
            return handleForStatement(ctx);
        }
        if (ctx.WHILE() != null && ctx.DO() == null) {
            return handleWhileStatement(ctx);
        }
        if (ctx.DO() != null) {
            return handleDoWhileStatement(ctx);
        }
        if (ctx.RETURN() != null) {
            Object value = ctx.expression().isEmpty() ? null : visit(ctx.expression(0));
            throw new ReturnValue(value);
        }
        if (ctx.identifierLabel != null) {
            try {
                return visit(ctx.statement(0));
            } catch (BreakSignal e) {
                if (!ctx.identifierLabel.getText().equals(e.getLabel())) {throw e;}
                return null;
            }
        }
        if (ctx.BREAK() != null) {
            throw new BreakSignal(ctx.identifier() == null ? null : ctx.identifier().getText());
        }
        if (ctx.CONTINUE() != null) {
            throw new ContinueSignal(ctx.identifier() == null ? null : ctx.identifier().getText());
        }
        if (ctx.SYNCHRONIZED() != null) {
            Object lock = visit(ctx.expression(0));
            synchronized (lock) {
                return visit(ctx.block());
            }
        }
        if (ctx.ASSERT() != null) {
            if (ASSERTIONS && !toBoolean(visit(ctx.expression(0)))) {
                throw ctx.expression().size() > 1 ? new AssertionError(visit(ctx.expression(1))) : new AssertionError();
            }
            return null;
        }
        if (ctx.THROW() != null) {
            Object thrown = visit(ctx.expression(0));
            // Intentionally raw RuntimeException: MVEL's throw/catch expects getMessage() to return the thrown value
            throw org.mvel3.MvelRuntime.toThrow(thrown);
        }
        if (ctx.TRY() != null) {
            return handleTryStatement(ctx);
        }
        if (ctx.SWITCH() != null) {
            return handleSwitchStatement(ctx);
        }
        if (ctx.switchExpression() != null) {
            return handleSwitchRules(ctx.switchExpression(), true);
        }
        if (ctx.YIELD() != null) {
            throw new YieldSignal(visit(ctx.expression(0)));
        }
        if (ctx.modifyStatement() != null) {
            return visitModifyStatement(ctx.modifyStatement());
        }
        if (ctx.withStatement() != null) {
            return visitWithStatement(ctx.withStatement());
        }
        if (ctx.statementExpression != null) {
            return visit(ctx.statementExpression);
        }
        if (ctx.SEMI() != null) {
            return null; // an empty statement
        }
        throw createException("Unsupported statement: " + ctx.getText(), ctx);
    }

    /** As for compiled scripts, assertions are only checked if the JVM runs with -ea. */
    private static final boolean ASSERTIONS = Mvel3InterpreterVisitor.class.desiredAssertionStatus();

    /** Passes on a break or continue that names the label of another loop. */
    private static void checkLabel(RuntimeException signal, String label, ParserRuleContext loop) {
        if (label == null) {return;}
        for (var parent = loop.getParent();
             parent instanceof Mvel3Parser.StatementContext outer && outer.identifierLabel != null;
             parent = parent.getParent()) {
            if (outer.identifierLabel.getText().equals(label)) {return;}
        }
        throw signal;
    }

    private Object handleIfStatement(Mvel3Parser.StatementContext ctx) {
        Object condition = visit(ctx.expression(0));
        if (toBoolean(condition)) {
            return visit(ctx.statement(0));
        } else if (ctx.ELSE() != null) {
            return visit(ctx.statement(1));
        }
        return null;
    }

    private Object handleForStatement(Mvel3Parser.StatementContext ctx) {
        EvalContext outer = evalContext;
        evalContext = EvalContext.transparent(outer);
        try {
            Mvel3Parser.EnhancedForControlContext efc = ctx.forControl().enhancedForControl();
            return efc != null ? handleEnhancedFor(efc, ctx) : handleBasicFor(ctx);
        } finally {
            evalContext = outer;
        }
    }

    private Object handleBasicFor(Mvel3Parser.StatementContext ctx) {
        Mvel3Parser.ForControlContext fc = ctx.forControl();
        if (fc.forInit() != null) {
            if (fc.forInit().localVariableDeclaration() != null) {
                visitLocalVariableDeclaration(fc.forInit().localVariableDeclaration());
            } else if (fc.forInit().expressionList() != null) {
                for (var expr : fc.forInit().expressionList().expression()) {
                    visit(expr);
                }
            }
        }
        Object result = null;
        while (true) {
            if (fc.expression() != null) {
                Object condition = visit(fc.expression());
                if (!toBoolean(condition)) {break;}
            }
            try {
                result = visit(ctx.statement(0));
            } catch (BreakSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                break;
            } catch (ContinueSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                // fall through to update
            }
            if (fc.forUpdate != null) {
                for (var expr : fc.forUpdate.expression()) {
                    visit(expr);
                }
            }
        }
        return result;
    }

    private Object handleEnhancedFor(Mvel3Parser.EnhancedForControlContext efc,
                                     Mvel3Parser.StatementContext ctx) {
        String varName  = efc.variableDeclaratorId().identifier().getText();
        Object iterable = visit(efc.expression());
        Object result   = null;
        Class<?> type   = efc.typeType() != null ? resolveDeclaredType(efc.typeType()) : null;
        java.util.Iterator<?> items;
        boolean isArray = iterable != null && iterable.getClass().isArray() && iterable.getClass().getComponentType().isPrimitive();
        if (iterable instanceof Iterable<?> iter) {
            items = iter.iterator();
        } else if (iterable != null && iterable.getClass().isArray()) {
            items = java.util.stream.IntStream.range(0, java.lang.reflect.Array.getLength(iterable))
                                              .mapToObj(i -> java.lang.reflect.Array.get(iterable, i)).iterator();
        } else {
            throw new InterpreterException("Cannot iterate over: " + (iterable == null ? "null" : iterable.getClass().getName()),
                                           0, 0, expression, efc.getText(), null);
        }
        EvalContext outer = evalContext;
        while (items.hasNext()) {
            evalContext = new EvalContext(outer); // each time a new variable, which a lambda can keep
            Object item = items.next();
            evalContext.declareVariable(varName, type, item);
            if (item != null) {
                evalContext.setStaticType(varName, isArray ? unboxed(item.getClass()) : item.getClass());
            }
            try {
                result = visit(ctx.statement(0));
            } catch (BreakSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                break;
            } catch (ContinueSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                // continue to next iteration
            } finally {
                evalContext = outer;
            }
        }
        return result;
    }

    private Object handleWhileStatement(Mvel3Parser.StatementContext ctx) {
        Object result = null;
        while (toBoolean(visit(ctx.expression(0)))) {
            try {
                result = visit(ctx.statement(0));
            } catch (BreakSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                break;
            } catch (ContinueSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                // continue to next iteration
            }
        }
        return result;
    }

    private Object handleDoWhileStatement(Mvel3Parser.StatementContext ctx) {
        Object result = null;
        do {
            try {
                result = visit(ctx.statement(0));
            } catch (BreakSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                break;
            } catch (ContinueSignal e) {
                checkLabel(e, e.getLabel(), ctx);
                // continue to condition check
            }
        } while (toBoolean(visit(ctx.expression(0))));
        return result;
    }

    private Object handleTryStatement(Mvel3Parser.StatementContext ctx) {
        Object    result  = null;
        Throwable pending = null;
        try {
            result = ctx.resourceSpecification() == null ? visit(ctx.block())
                                                         : runWithResources(ctx.resourceSpecification().resources().resource(), ctx.block());
        } catch (ReturnValue | BreakSignal | ContinueSignal | YieldSignal e) {
            pending = e;
        } catch (Throwable e) {
            Throwable actual = (e instanceof InterpreterException ie && ie.getCause() != null) ? ie.getCause() : e;
            boolean   caught = false;
            for (Mvel3Parser.CatchClauseContext cc : ctx.catchClause()) {
                if (matchesCatchType(cc.catchType(), actual)) {
                    EvalContext outer = evalContext;
                    evalContext = new EvalContext(outer);
                    evalContext.declareVariable(cc.identifier().getText(), actual);
                    try {
                        result = visit(cc.block());
                    } catch (Throwable catchEx) {
                        pending = catchEx;
                    } finally {
                        evalContext = outer;
                    }
                    caught = true;
                    break;
                }
            }
            if (!caught) {
                pending = e;
            }
        }
        if (ctx.finallyBlock() != null) {
            visit(ctx.finallyBlock().block());
        }
        if (pending != null) {
            throw MethodInvoker.sneaky(pending);
        }
        return result;
    }

    /** Java closes the resources in the reverse order, before any catch clause runs. */
    private Object runWithResources(java.util.List<Mvel3Parser.ResourceContext> resources, Mvel3Parser.BlockContext body) throws Exception {
        if (resources.isEmpty()) {
            return visit(body);
        }
        Mvel3Parser.ResourceContext first = resources.get(0);
        Object value;
        if (first.expression() == null) {
            value = evalContext.getVariable(first.qualifiedName().getText());
        } else {
            value = visit(first.expression());
            evalContext.declareVariable(first.identifier() != null ? first.identifier().getText()
                                                                   : first.variableDeclaratorId().identifier().getText(), value);
        }
        try (AutoCloseable resource = (AutoCloseable) value) {
            return runWithResources(resources.subList(1, resources.size()), body);
        }
    }

    private Object handleSwitchStatement(Mvel3Parser.StatementContext ctx) {
        Object selector = visit(ctx.expression(0));
        if (selector == null) {
            throw nullAccess("No case for null", ctx);
        }
        Object result   = null;
        var    groups   = ctx.switchBlockStatementGroup();
        int    first    = findGroup(groups, selector);
        try {
            for (var group : first < 0 ? java.util.List.<Mvel3Parser.SwitchBlockStatementGroupContext>of() : groups.subList(first, groups.size())) {
                for (Mvel3Parser.BlockStatementContext bs : group.blockStatement()) {
                    result = visitBlockStatement(bs);
                }
            }
        } catch (BreakSignal e) {
            checkLabel(e, e.getLabel(), ctx);
            // break exits the switch
        }
        return result;
    }


    /** The index of the group for the value: the default only if no case fits, wherever it stands. */
    private int findGroup(java.util.List<Mvel3Parser.SwitchBlockStatementGroupContext> groups, Object selector) {
        int defaultGroup = -1;
        for (int i = 0; i < groups.size(); i++) {
            for (Mvel3Parser.SwitchLabelContext label : groups.get(i).switchLabel()) {
                if (label.DEFAULT() != null) {
                    defaultGroup = i;
                } else if (label.constantExpression != null && isCaseFor(label.constantExpression, selector)) {
                    return i;
                }
            }
        }
        return defaultGroup;
    }

    private boolean matchesCatchType(Mvel3Parser.CatchTypeContext catchType, Throwable actual) {
        for (Mvel3Parser.QualifiedNameContext qn : catchType.qualifiedName()) {
            String typeName = qn.getText();
            try {
                Class<?> exType = evalContext.resolveClass(typeName);
                if (exType.isInstance(actual)) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }


    @Override
    public Object visitLocalVariableDeclaration(Mvel3Parser.LocalVariableDeclarationContext ctx) {
        if (ctx.VAR() != null) {
            java.util.List<Mvel3Parser.IdentifierContext> identifiers = ctx.identifier();
            Object                                        value       = unwrapClassRef(visit(ctx.expression()));

            if (ctx.LPAREN() != null && identifiers.size() > 1) {
                org.mvel3.units.BaseTuple tuple = (org.mvel3.units.BaseTuple) value;
                for (int i = 0; i < identifiers.size(); i++) {
                    String name = identifiers.get(i).getText();
                    if (!"_".equals(name)) {
                        evalContext.declareVariable(name, tuple.get(i));
                    }
                }
                return value;
            }

            if (ctx.LBRACK() != null) {
                value = listToArray(value);
            }

            String name = identifiers.get(0).getText();
            evalContext.declareVariable(name, ctx.LBRACK() != null ? null : typeOfNew(ctx.expression(), value), value);
            evalContext.setStaticType(name, staticTypeOf(ctx.expression(), value));
            if (isFinal(ctx) && Constants.isConstant(ctx.expression(), evalContext)) {evalContext.setConstant(name);}
            if (ctx.expression() instanceof Mvel3Parser.ObjectCreationExpressionContext creation) {
                evalContext.setTypeText(name, creation.creator().createdName() == null ? null : creation.creator().createdName().getText());
            }
            return value;
        }
        if (ctx.variableDeclarators() != null) {
            Mvel3Parser.TypeTypeContext typeCtx            = ctx.typeType();
            Class<?>                    arrayComponentType = resolveArrayComponentType(typeCtx);
            boolean                     isIterableType     = typeCtx != null && typeCtx.mvelIterableType() != null;
            boolean                     isNonEmpty         = isIterableType && hasNonEmptyConstraint(typeCtx.mvelIterableType());

            java.lang.reflect.Type declaredType = resolveDeclaredType(typeCtx) == null ? null : evalContext.resolveType(typeCtx.getText());
            Object lastValue = null;
            for (Mvel3Parser.VariableDeclaratorContext decl : ctx.variableDeclarators().variableDeclarator()) {
                String name  = decl.variableDeclaratorId().identifier().getText();
                Object value = null;
                if (decl.variableInitializer() != null) {
                    if (decl.variableInitializer().expression() != null) {
                        value = unwrapClassRef(visit(decl.variableInitializer().expression()));
                        if (decl.variableInitializer().expression() instanceof Mvel3Parser.ListCreationLiteralExpressionContext) {
                            value = listLiteralToCollection((java.util.List<?>) value, typeCtx);
                        }
                        if (decl.variableInitializer().expression() instanceof Mvel3Parser.MapCreationLiteralExpressionContext) {
                            value = mapLiteralToMap((java.util.Map<?, ?>) value, typeCtx);
                        }
                        if (arrayComponentType != null && value instanceof java.util.List<?>) {
                            value = listToTypedArray((java.util.List<?>) value, arrayComponentType);
                        } else if (isIterableType) {
                            value = wrapAsMvelIterable(value);
                        }
                    } else if (decl.variableInitializer().arrayInitializer() != null) {
                        if (isIterableType) {
                            value = buildIterableFromArrayInitializer(decl.variableInitializer().arrayInitializer());
                        } else if (arrayComponentType != null) {
                            value = buildArrayFromInitializer(
                                    java.lang.reflect.Array.newInstance(arrayComponentType, 0).getClass(),
                                    decl.variableInitializer().arrayInitializer());
                        }
                    }
                    if (isNonEmpty && value instanceof org.mvel3.collections.MvelIterable<?>) {
                        value = org.mvel3.collections.MvelIterables.requireNonEmpty(
                                (org.mvel3.collections.MvelIterable<?>) value,
                                typeCtx.mvelIterableType().getText(), name,
                                typeCtx.getStart().getLine(),
                                typeCtx.getStart().getCharPositionInLine());
                    }
                }
                if (decl.variableInitializer() == null) {
                    evalContext.declareVariable(name, null);
                    evalContext.setVariableType(name, declaredType);
                } else {
                    value = evalContext.declareVariable(name, declaredType, value);
                }
                evalContext.setTypeText(name, typeCtx == null ? null : typeCtx.getText());
                if (isFinal(ctx) && typeCtx != null && Constants.isConstantType(typeCtx.getText()) && decl.variableInitializer() != null
                    && Constants.isConstant(decl.variableInitializer().expression(), evalContext)) {
                    evalContext.setConstant(name);
                }
                lastValue = value;
            }
            return lastValue;
        }
        return null;
    }

    private static boolean isFinal(Mvel3Parser.LocalVariableDeclarationContext ctx) {
        return ctx.variableModifier().stream().anyMatch(modifier -> modifier.FINAL() != null);
    }

    /** The declared type, or null if values are not converted to it. */
    private Class<?> resolveDeclaredType(Mvel3Parser.TypeTypeContext typeCtx) {
        if (typeCtx == null || typeCtx.mvelIterableType() != null || typeCtx.getText().endsWith("]")) {return null;}
        try {
            return evalContext.resolveClass(typeCtx.getText());
        } catch (IllegalArgumentException e) {
            return null; // such as a trait of the meta model
        }
    }

    /** Creates the map that a map literal stands for, going by the declared type, as compiled mode does. */
    private static Object mapLiteralToMap(java.util.Map<?, ?> values, Mvel3Parser.TypeTypeContext typeCtx) {
        String type = typeCtx.getText().replaceFirst("<.*", "");
        return switch (type.substring(type.lastIndexOf('.') + 1)) {
            case "HashMap" -> new java.util.HashMap<>(values);
            case "TreeMap", "SortedMap", "NavigableMap" -> new java.util.TreeMap<>(values);
            default -> values;
        };
    }

    /** Creates the collection that a list literal stands for, going by the declared type, as compiled mode does. */
    private static Object listLiteralToCollection(java.util.List<?> values, Mvel3Parser.TypeTypeContext typeCtx) {
        String text      = typeCtx.getText();
        int    generics  = text.indexOf('<');
        String type      = generics < 0 ? text : text.substring(0, generics);
        String simple    = type.substring(type.lastIndexOf('.') + 1);
        String signature = simple + (generics < 0 ? "" : text.substring(generics).replace(",", ", "));
        return switch (simple) {
            case "List", "ArrayList", "Collection", "Iterable" -> new org.mvel3.units.ReifiableArrayList<>(signature, values);
            case "LinkedList" -> new org.mvel3.units.ReifiableLinkedList<>(signature, values);
            case "Set", "HashSet" -> new org.mvel3.units.ReifiableHashSet<>(signature, values);
            case "SortedSet", "NavigableSet", "TreeSet" -> new org.mvel3.units.ReifiableTreeSet<>(signature, values);
            case "Queue", "Deque" -> new java.util.ArrayDeque<>(values);
            default -> values;
        };
    }

    @SuppressWarnings("unchecked")
    private static Object wrapAsMvelIterable(Object value) {
        if (value instanceof org.mvel3.collections.MvelIterable) {return value;}
        if (value instanceof Iterable) {return org.mvel3.collections.MvelIterable.from((Iterable) value);}
        return value;
    }

    private static boolean hasNonEmptyConstraint(Mvel3Parser.MvelIterableTypeContext ctx) {
        for (int i = 0; i < ctx.getChildCount(); i++) {
            if (ctx.getChild(i) instanceof org.antlr.v4.runtime.tree.TerminalNode tn && "+".equals(tn.getText())) {
                return true;
            }
        }
        return false;
    }

    private Object buildIterableFromArrayInitializer(Mvel3Parser.ArrayInitializerContext init) {
        java.util.List<Mvel3Parser.VariableInitializerContext> items = init.variableInitializer();
        if (items.isEmpty()) {
            return org.mvel3.collections.MvelIterable.empty();
        }
        Object[] values = new Object[items.size()];
        for (int i = 0; i < items.size(); i++) {
            Mvel3Parser.VariableInitializerContext vi = items.get(i);
            values[i] = vi.expression() != null ? visit(vi.expression()) : visit(vi);
        }
        return org.mvel3.collections.MvelIterable.of(values);
    }


    private Object listToArray(Object value) {
        if (!(value instanceof java.util.List<?> list)) {
            return value;
        }
        if (list.isEmpty()) {
            return new Object[0];
        }
        Class<?> componentType = inferCommonType(list);
        return listToTypedArray(list, componentType);
    }

    private static Class<?> inferCommonType(java.util.List<?> list) {
        Class<?> common = null;
        for (Object elem : list) {
            if (elem == null) {continue;}
            Class<?> elemType = elem.getClass();
            if (common == null) {
                common = elemType;
            } else if (common != elemType) {
                if (Number.class.isAssignableFrom(common) && Number.class.isAssignableFrom(elemType)) {
                    common = widenNumericType(common, elemType);
                } else {
                    return Object.class;
                }
            }
        }
        return common != null ? common : Object.class;
    }

    private static Class<?> widenNumericType(Class<?> a, Class<?> b) {
        if (a == Double.class || b == Double.class) {return Double.class;}
        if (a == Float.class || b == Float.class) {return Float.class;}
        if (a == Long.class || b == Long.class) {return Long.class;}
        return Integer.class;
    }

    private static Object listToTypedArray(java.util.List<?> list, Class<?> componentType) {
        Class<?> primitiveType = toPrimitive(componentType);
        Object   array         = java.lang.reflect.Array.newInstance(primitiveType, list.size());
        for (int i = 0; i < list.size(); i++) {
            Object elem = list.get(i);
            if (elem instanceof java.util.List<?> innerList && primitiveType.isArray()) {
                elem = listToTypedArray(innerList, primitiveType.getComponentType());
            } else {
                elem = coerceArrayElement(primitiveType, elem);
            }
            java.lang.reflect.Array.set(array, i, elem);
        }
        return array;
    }

    private static Class<?> toPrimitive(Class<?> type) {
        if (type == Integer.class) {return int.class;}
        if (type == Long.class) {return long.class;}
        if (type == Double.class) {return double.class;}
        if (type == Float.class) {return float.class;}
        if (type == Byte.class) {return byte.class;}
        if (type == Short.class) {return short.class;}
        if (type == Character.class) {return char.class;}
        if (type == Boolean.class) {return boolean.class;}
        return type;
    }

    private Class<?> resolveArrayComponentType(Mvel3Parser.TypeTypeContext typeCtx) {
        if (typeCtx == null) {return null;}
        if (typeCtx.mvelArrayType() != null) {
            return resolveTypeFromTypeType(typeCtx.mvelArrayType().typeType());
        }
        int dims = typeCtx.LBRACK().size();
        if (dims > 0) {
            Class<?> baseType = null;
            if (typeCtx.classOrInterfaceType() != null) {
                baseType = evalContext.resolveClassOrVariable(typeCtx.classOrInterfaceType().getText());
            } else if (typeCtx.primitiveType() != null) {
                baseType = evalContext.resolveClass(typeCtx.primitiveType().getText());
            }
            if (baseType != null) {
                for (int i = 1; i < dims; i++) {
                    baseType = java.lang.reflect.Array.newInstance(baseType, 0).getClass();
                }
                return baseType;
            }
        }
        return null;
    }

    private Class<?> resolveTypeFromTypeType(Mvel3Parser.TypeTypeContext typeCtx) {
        if (typeCtx.classOrInterfaceType() != null) {
            return evalContext.resolveClass(typeCtx.classOrInterfaceType().getText());
        }
        if (typeCtx.primitiveType() != null) {
            return evalContext.resolveClass(typeCtx.primitiveType().getText());
        }
        if (typeCtx.mvelArrayType() != null) {
            Class<?> elementType = resolveTypeFromTypeType(typeCtx.mvelArrayType().typeType());
            return java.lang.reflect.Array.newInstance(elementType, 0).getClass();
        }
        if (typeCtx.mvelIterableType() != null) {
            return org.mvel3.collections.MvelIterable.class;
        }
        return Object.class;
    }


    /** The type in which to look for a property of an object: its class, or the type that Java gives the expression, if that can matter. */
    private Class<?> ownerOf(Object target, Mvel3Parser.ExpressionContext expr, String property) {
        return target instanceof SuperRef || !DeclaredTypes.hasSeveral(target.getClass(), property)
               ? target.getClass() : ownerOf(target, new DeclaredTypes(evalContext).classOf(expr), property);
    }

    private static Class<?> ownerOf(Object target, Class<?> declared, String property) {
        return declared != null && declared.isInstance(target) && DeclaredTypes.hasSeveral(target.getClass(), property)
               && ReflectivePropertyResolver.has(declared, property) ? declared : target.getClass();
    }

    /** The type whose methods there are to choose from: the class of the object, or the type that Java gives the expression, if that can matter. */
    private Class<?> ownerOf(Object target, Mvel3Parser.ExpressionContext expr, String method, int arguments) {
        return !DeclaredTypes.hasSeveral(target.getClass(), method, arguments)
               ? target.getClass() : ownerOf(target, new DeclaredTypes(evalContext).classOf(expr), method, arguments);
    }

    private static Class<?> ownerOf(Object target, Class<?> declared, String method, int arguments) {
        return declared != null && declared.isInstance(target) && DeclaredTypes.hasSeveral(target.getClass(), method, arguments)
               ? declared : target.getClass();
    }

    private Object resolveProperty(Object target, Class<?> owner, String name, ParserRuleContext ctx) {
        if (target instanceof SuperRef parent) {
            evalContext.checkMember(parent.scope().getSelf(), ctx, name);
            return parent.scope().getSuperField(name);
        }
        evalContext.checkMember(target, ctx, name, accessorName("get", name), accessorName("is", name));
        if (target instanceof java.util.Map<?, ?> map && map.containsKey(name)) {
            return map.get(name); // rather than a property of the map itself, such as its size
        }
        for (PropertyResolver resolver : evalContext.getResolvers()) {
            if (resolver.canResolve(target, name)) {
                try {
                    Object value = owner != target.getClass() && resolver instanceof ReflectivePropertyResolver
                                   ? ReflectivePropertyResolver.get(owner, target, name) : resolver.resolve(target, name);
                    lastPropertyAccess = ctx;
                    lastOwner          = owner;
                    lastProperty       = name;
                    return value;
                } catch (Exception e) {
                    throw wrapException(e, ctx);
                }
            }
        }
        if (target instanceof java.util.Map<?, ?> map) {
            return map.get(name);
        }
        throw createException(
                "Cannot resolve property '" + name + "' on " + target.getClass().getName(), ctx);
    }

    private static String accessorName(String prefix, String property) {
        return property.isEmpty() ? prefix : prefix + Character.toUpperCase(property.charAt(0)) + property.substring(1);
    }

    /** Calls a method of a value, if the class filter permits it. */
    private Object invokeMethod(Object target, Class<?> owner, String name, Object[] args, ParserRuleContext ctx) {
        evalContext.checkMember(target, ctx, name);
        java.lang.reflect.Method[] called = new java.lang.reflect.Method[1];
        Object result = MethodInvoker.invoke(target, owner, name, args, method -> called[0] = method);
        setLastCall(ctx, called[0]);
        return result;
    }

    /** The last call that was evaluated and its method. With them an argument that is a call has a type. */
    private ParserRuleContext        lastCall;
    private java.lang.reflect.Method lastMethod;

    private ParserRuleContext lastPropertyAccess;
    private Class<?>          lastOwner;
    private String            lastProperty;
    /** The last access to an element of an array of primitives. */
    private ParserRuleContext lastPrimitive;

    private void setLastCall(ParserRuleContext ctx, java.lang.reflect.Method method) {
        lastCall   = ctx;
        lastMethod = method;
    }

    /** The type that Java gives the expression, or null if it is not known. */
    private Class<?> staticTypeOf(Mvel3Parser.ExpressionContext expr, Object value) {
        if (expr instanceof Mvel3Parser.PrimaryExpressionContext primaryExpr) {
            Mvel3Parser.PrimaryContext primary = primaryExpr.primary();
            if (primary.expression() != null) {return staticTypeOf(primary.expression(), value);}
            if (primary.literal() != null) {return value == null ? void.class : unboxed(value.getClass());}
            if (primary.identifier() == null) {return declaredClassOf(expr, value);}
            String name = primary.identifier().getText();
            if (evalContext.hasVariable(name)) {
                if (evalContext.getVariableType(name) != null) {return evalContext.getStaticType(name);}
                Class<?> declared = declaredClassOf(expr, value);
                return declared != null ? declared : evalContext.getStaticType(name);
            }
            java.lang.reflect.Field constant = evalContext.findImportedConstant(name);
            return constant == null ? null : constant.getType();
        }
        if (expr instanceof Mvel3Parser.CastExpressionContext cast) {
            return cast.typeType().size() > 1 ? null : evalContext.resolveClass(InterpreterValidator.withoutGenerics(cast.typeType(0).getText()));
        }
        if (expr == lastCall && (expr instanceof Mvel3Parser.MemberReferenceExpressionContext || expr instanceof Mvel3Parser.MethodCallExpressionContext)) {
            Class<?> type = lastMethod.getReturnType();
            return lastMethod.getGenericReturnType() instanceof Class<?> ? type : declaredOrActualClass(expr, value);
        }
        if (expr == lastPropertyAccess && value != null) {
            Class<?> type = ReflectivePropertyResolver.typeOf(lastOwner, lastProperty);
            return type == null ? declaredOrActualClass(expr, value) : type;
        }
        if (expr instanceof Mvel3Parser.SquareBracketExpressionContext && value != null) {
            return expr == lastPrimitive ? unboxed(value.getClass()) : declaredOrActualClass(expr, value);
        }
        if (expr instanceof Mvel3Parser.BinaryOperatorExpressionContext binary && !isAssignment(binary)
            || expr instanceof Mvel3Parser.UnaryOperatorExpressionContext) {
            return value == null ? null : unboxed(value.getClass());
        }
        return declaredClassOf(expr, value);
    }

    private Class<?> declaredOrActualClass(Mvel3Parser.ExpressionContext expr, Object value) {
        Class<?> declared = declaredClassOf(expr, value);
        return declared != null || value == null ? declared : value.getClass();
    }

    /** The type that the code shows for an expression, or null if it shows none that the value has. */
    private Class<?> declaredClassOf(Mvel3Parser.ExpressionContext expr, Object value) {
        Class<?> declared = new DeclaredTypes(evalContext).classOf(expr);
        return declared != null && (value == null || MethodInvoker.boxType(declared).isInstance(value)) ? declared : null;
    }

    private Object[] evaluateArguments(Mvel3Parser.ArgumentsContext argsCtx) {
        if (argsCtx == null || argsCtx.expressionList() == null) {
            return new Object[0];
        }
        return argsCtx.expressionList().expression().stream().map(argument -> {
            Object value = unwrapClassRef(visit(argument));
            return TypedArgument.of(value, staticTypeOf(argument, value));
        }).toArray();
    }

    /** The class if the value is the name of one, or null. */
    private static Class<?> classOf(Object value) {
        return value instanceof ClassRef ref ? ref.cls() : value instanceof Class<?> type ? type : null;
    }

    private static Object unwrapClassRef(Object value) {
        return value instanceof ClassRef cr ? cr.cls() : value;
    }


    protected EvalContext getEvalContext() {
        return evalContext;
    }

    protected InterpreterException createException(String message, ParserRuleContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        return new InterpreterException(message, line, column, expression, ctx.getText(), null);
    }

    /** An exception for the use of null, which a script can catch as a NullPointerException. */
    private InterpreterException nullAccess(String message, ParserRuleContext ctx) {
        return wrapException(new NullPointerException(message), ctx);
    }

    protected InterpreterException wrapException(Exception e, ParserRuleContext ctx) {
        if (e instanceof InterpreterException ie) return ie;
        if (e instanceof org.mvel3.ClassFilterException rejected) throw rejected;
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        return new InterpreterException(e.getMessage(), line, column, expression, ctx.getText(), e);
    }
}
