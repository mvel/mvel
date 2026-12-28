package org.mvel3.transpiler;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.ClassExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LiteralStringValueExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.PrimitiveType.Primitive;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.transpiler.context.TranspilerContext;
import org.mvel3.util.JavaLiterals;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.mvel3.transpiler.MVELToJavaRewriter.getArgumentsWithUnwrap;

/**
 * the Expression being coerced must be cloned, rather than added. There are times that adding it doesn't always remove it from previous location.
 * So it sits in both locations and then removal from the oroginal location null's it's parent field.
 */
public class CoerceRewriter {

    public static final Primitive[] INTEGER_PRIMITIVES = new Primitive[] {Primitive.CHAR,
                                                                          Primitive.BYTE,
                                                                          Primitive.SHORT,
                                                                          Primitive.INT,
                                                                          Primitive.LONG};

    public static final Primitive[] DECIMAL_PRIMITIVES = new Primitive[] {Primitive.CHAR,
                                                                          Primitive.BYTE,
                                                                          Primitive.SHORT,
                                                                          Primitive.INT,
                                                                          Primitive.LONG,
                                                                          Primitive.FLOAT,
                                                                          Primitive.DOUBLE};

    public static final Primitive[] DECIMAL_ONLY_PRIMITIVES = new Primitive[] {Primitive.FLOAT,
                                                                               Primitive.DOUBLE};


    TranspilerContext context;


    private Map<Key, Function<Expression, Expression>> coercions = new HashMap<>();

    public CoerceRewriter(TranspilerContext context) {
        this.context = context;

        bigDecimalCoercion();
        bigIntegerCoercion();

        integerToDateCoercion();
        dateToLongCoercion();

        numberToStringCoercion();
        stringToNumberCoercion();
        boxedNumberToNarrowerPrimitiveCoercion();

    }

    private void bigDecimalCoercion() {
        ClassOrInterfaceType bigDecimalClass = MVELTranspiler.handleParserResult(context.getParser().parseClassOrInterfaceType(BigDecimal.class.getSimpleName()));

        Function<Expression, Expression> toBigDecimal = e -> {
            List<Expression> args = getArgumentsWithUnwrap(e.clone());

            if (e.isLiteralExpr() && !e.isIntegerLiteralExpr() && !e.isCharLiteralExpr()) {
                String literal = digitsOf(e);
                return new ObjectCreationExpr(null, bigDecimalClass.clone(),  NodeList.nodeList(new StringLiteralExpr(literal)));
            } else {
                return new MethodCallExpr(new NameExpr(BigDecimal.class.getSimpleName()), "valueOf", NodeList.nodeList(args));
            }

        };

        String bigDecimal = BigDecimal.class.getCanonicalName();

        Arrays.stream(DECIMAL_PRIMITIVES).forEach(p -> {
            coercions.put(key(p.name().toUpperCase(), bigDecimal), toBigDecimal);
            coercions.put(key("java.lang." + p.toBoxedType(), bigDecimal), toBigDecimal);
        });
    }

    private void bigIntegerCoercion() {
        ClassOrInterfaceType bigIntegerClass = MVELTranspiler.handleParserResult(context.getParser().parseClassOrInterfaceType(BigInteger.class.getSimpleName()));

        Function<Expression, Expression> toBigInteger = e -> {
            List<Expression> args = getArgumentsWithUnwrap(e.clone());

            if (e.isLiteralExpr() && !e.isCharLiteralExpr()) {
                String literal = digitsOf(e);
                return new ObjectCreationExpr(null, bigIntegerClass.clone(),  NodeList.nodeList(new StringLiteralExpr(literal)));
            } else {
                return new MethodCallExpr(new NameExpr(BigInteger.class.getSimpleName()), "valueOf", NodeList.nodeList(args));
            }
        };


        String bigInteger = BigInteger.class.getCanonicalName();

        Arrays.stream(INTEGER_PRIMITIVES).forEach(p -> {
            coercions.put(key(p.name().toUpperCase(), bigInteger), toBigInteger);
            coercions.put(key("java.lang." + p.toBoxedType(), bigInteger), toBigInteger);
        });

    }

    /** The number that a literal is, as the constructors of BigDecimal and BigInteger read it. */
    private static String digitsOf(Expression literal) {
        String text = literal.isStringLiteralExpr() ? JavaLiterals.unescape(literal.asStringLiteralExpr().getValue())
                                                    : ((LiteralStringValueExpr) literal).getValue().replace("_", "");
        if (literal.isDoubleLiteralExpr() && text.matches("0[xX].*")) {
            return String.valueOf(literal.asDoubleLiteralExpr().asDouble());
        }
        if (text.matches("0[xXbB0-7].*") && !literal.isDoubleLiteralExpr() && !literal.isStringLiteralExpr()) {
            return (literal.isLongLiteralExpr() ? literal.asLongLiteralExpr().asNumber() : literal.asIntegerLiteralExpr().asNumber()).toString();
        }
        return Character.isDigit(text.charAt(text.length() - 1)) ? text : text.substring(0, text.length() - 1); // without its suffix
    }

    private void integerToDateCoercion() {
        ParseResult<ClassOrInterfaceType> result = context.getParser().parseClassOrInterfaceType("java.util.Date");
        if (!result.isSuccessful()) {
            throw new RuntimeException("Cannot resolve type:" + result.getProblems());
        }

        final ClassOrInterfaceType dateType = result.getResult().get();

        Function<Expression, Expression> integerToDate = e -> {
            ClassOrInterfaceType type = dateType.clone();

            ObjectCreationExpr expr = new ObjectCreationExpr(null, type, NodeList.nodeList(e.clone()));

            return expr;
        };

        String date = Date.class.getCanonicalName();

        Arrays.stream(INTEGER_PRIMITIVES).forEach(p -> {
            coercions.put(key(p.name().toUpperCase(), date), integerToDate);
            coercions.put(key("java.lang." + p.toBoxedType(), date), integerToDate);
        });
    }


    /**
     * As MVEL3 does not narrow types, Date can only be coerced to long and Long.
     */
    private void dateToLongCoercion() {
        String date = Date.class.getCanonicalName();

        Function<Expression, Expression> toLong = e -> {
            MethodCallExpr getTimeCall = new MethodCallExpr(e.clone(), "getTime");
            return getTimeCall;
        };

        Arrays.stream(new Primitive[] {Primitive.LONG}).forEach(p -> {
            coercions.put(key(date, p.name().toUpperCase()), toLong);
            coercions.put(key(date, "java.lang." + p.toBoxedType()), toLong);
        });

    }

    private void numberToStringCoercion() {
        String string = String.class.getCanonicalName();

        Function<Expression, Expression> numberToString = e -> {
            MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr("String"), "valueOf");
            methodCallExpr.addArgument(e.clone());
            return methodCallExpr;
        };

        Function<Expression, Expression> objectToString = e -> {
            MethodCallExpr methodCallExpr = new MethodCallExpr(new FieldAccessExpr(new FieldAccessExpr(new NameExpr("java"), "util"), "Objects"), "toString");
            methodCallExpr.addArgument(e.clone());
            methodCallExpr.addArgument(new NullLiteralExpr());
            return methodCallExpr;
        };



        Arrays.stream(DECIMAL_PRIMITIVES).forEach(p -> {
            coercions.put(key(p.name().toUpperCase(), string), numberToString);
            coercions.put(key("java.lang." + p.toBoxedType(), string), objectToString);
        });

        Arrays.stream(new String[] {BigDecimal.class.getCanonicalName(), BigInteger.class.getCanonicalName()}).forEach(p -> {
            coercions.put(key(p, string), objectToString);
        });

    }

    private void stringToNumberCoercion() {
        String string = String.class.getCanonicalName();

        // This class will preserve the coercion for target's type of primitive or Number Object wrapper.

        // This needs a function for each number type.
        Arrays.stream(DECIMAL_PRIMITIVES).forEach(p -> {
            Function<Expression, Expression> toNumber = e -> {
                MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(p.toBoxedType().getNameAsString()), "valueOf");
                methodCallExpr.addArgument(e.clone());
                return methodCallExpr;
            };

            coercions.put(key(string, "java.lang." + p.toBoxedType()), toNumber);
        });

        // This needs a function for each number type.
        // ignore Char
        Arrays.stream(DECIMAL_PRIMITIVES).forEach(p -> {
            if ( p != Primitive.CHAR) {
                Function<Expression, Expression> toNumber = e -> {
                    String         primName       = p.name().toLowerCase();
                    String         parseName      = "parse" + primName.substring(0, 1).toUpperCase() + primName.substring(1);
                    MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(p.toBoxedType().getNameAsString()), parseName);
                    methodCallExpr.addArgument(e.clone());
                    return methodCallExpr;
                };

                coercions.put(key(string, p.name().toUpperCase()), toNumber);
            }
        });

        // Now add Char
        // This does not work, so always coerce to char
        // Character x = Character.valueOf("a".charAt(0)); x += Character.valueOf("a".charAt(0));
        Function<Expression, Expression> toNumber = e -> {
            MethodCallExpr methodCallExpr = new MethodCallExpr(e.clone(), "charAt");
            methodCallExpr.addArgument(new IntegerLiteralExpr(0));
            return methodCallExpr;
        };

        coercions.put(key(string, Primitive.CHAR.name().toUpperCase()), toNumber);
        coercions.put(key(string, "java.lang." + Primitive.CHAR.toBoxedType()), toNumber);

        ClassOrInterfaceType bigIntegerClass = MVELTranspiler.handleParserResult(context.getParser().parseClassOrInterfaceType(BigInteger.class.getSimpleName()));
        ClassOrInterfaceType bigDecimalClass = MVELTranspiler.handleParserResult(context.getParser().parseClassOrInterfaceType(BigDecimal.class.getSimpleName()));

        Arrays.stream(new ClassOrInterfaceType[] {bigIntegerClass, bigDecimalClass}).forEach(p -> {
            Function<Expression, Expression> toBigNumber = e -> new ObjectCreationExpr(null, p, NodeList.nodeList(e.clone()));

            coercions.put(key(string, "java.math." + p.getNameAsString()), toBigNumber);
        });
    }

    private void boxedNumberToNarrowerPrimitiveCoercion() {
        String[][] boxedToTargets = {
            {"java.lang.Double", "INT", "SHORT", "LONG", "FLOAT"},
            {"java.lang.Float", "INT", "SHORT", "LONG"},
            {"java.lang.Long", "INT", "SHORT"},
            {"java.lang.Integer", "SHORT"},
        };

        for (String[] entry : boxedToTargets) {
            String boxedType = entry[0];
            for (int i = 1; i < entry.length; i++) {
                String target = entry[i];
                String methodName = target.toLowerCase() + "Value";
                Function<Expression, Expression> toNarrower = e -> {
                    return new MethodCallExpr(
                        new EnclosedExpr(new CastExpr(
                            new ClassOrInterfaceType(null, "Number"), e.clone())),
                        methodName);
                };
                coercions.put(key(boxedType, target), toNarrower);
            }
        }
    }

    Key key(String sourceType, String targetType) {
        return Key.create(sourceType, targetType);
    }

    private static class Key {
        private String sourceType;
        private String targetType;

        public static Key create(String sourceType, String targetType) {
            return new Key(sourceType, targetType);
        }

        public Key(String sourceType, String targetType) {
            this.sourceType = sourceType;
            this.targetType = targetType;
        }

        public String getSourceType() {
            return sourceType;
        }

        public String getTargetType() {
            return targetType;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }

            Key that = (Key) o;

            if (!sourceType.equals(that.sourceType)) {
                return false;
            }
            return targetType.equals(that.targetType);
        }

        @Override
        public int hashCode() {
            int result = sourceType.hashCode();
            result = 31 * result + targetType.hashCode();
            return result;
        }

        @Override
        public String toString() {
            return "Key{" +
                   "sourceType='" + sourceType + '\'' +
                   ", targetType='" + targetType + '\'' +
                   '}';
        }
    }

    public Expression coerce(ResolvedType sourceType, Expression sourceExpr, ResolvedType targetType) {
        Key key = key(describe(sourceType),
                      describe(targetType));
        if (sourceType.isNull()) {
            return null;
        }

        Function<Expression, Expression> coerce = coercions.get(key);

        if (coerce != null) {
            if (context.getUnit() != null && isBigNumber(targetType)) {
                // The conversion names the class, which the expression itself need not have imported.
                context.getUnit().addImport(targetType.describe());
            }
            return coerce.apply(sourceExpr);
        }

        return null;
    }

    private static final Map<String, Class<?>> NUMBERS = Map.ofEntries(
            Map.entry("char", Character.class), Map.entry("byte", Byte.class), Map.entry("short", Short.class),
            Map.entry("int", Integer.class), Map.entry("long", Long.class), Map.entry("float", Float.class),
            Map.entry("double", Double.class), Map.entry("java.lang.Character", Character.class),
            Map.entry("java.lang.Byte", Byte.class), Map.entry("java.lang.Short", Short.class),
            Map.entry("java.lang.Integer", Integer.class), Map.entry("java.lang.Long", Long.class),
            Map.entry("java.lang.Float", Float.class), Map.entry("java.lang.Double", Double.class),
            Map.entry("java.lang.Number", Number.class), Map.entry("java.math.BigDecimal", BigDecimal.class),
            Map.entry("java.math.BigInteger", BigInteger.class));

    /** From narrow to wide. Each of them can hold the numbers of those before it, or rounds them, as in Java. */
    private static final List<Class<?>> WIDENING = List.of(Byte.class, Short.class, Integer.class, Long.class,
                                                          Float.class, Double.class);

    /**
     * Converts a number that is assigned to a variable of another numeric type, where Java itself does not. It fails
     * when the code runs if the variable cannot hold the number.
     *
     * @return the converted expression, or null if nothing is to be converted, or if a literal does not fit, which
     *         javac then reports
     */
    public Expression convertNumber(ResolvedType sourceType, Expression source, ResolvedType targetType) {
        Class<?> from = sourceType.isNull() ? null : NUMBERS.get(sourceType.describe());
        Class<?> to   = NUMBERS.get(targetType.describe());
        if (from == null && to != null && MVELToJavaRewriter.isCalculatedAtRuntime(source)) {
            return withRuntime("convert", source, targetType);
        }
        if (from == null || to == null || from == to || to == Number.class) {
            return null;
        }
        boolean isWider = WIDENING.contains(from) && WIDENING.indexOf(from) < WIDENING.indexOf(to)
                          || from == Character.class && WIDENING.indexOf(to) >= 2;
        if (isWider && targetType.isPrimitive()) {
            return null; // Java does this
        }
        Number constant = constantOf(source);
        if (constant != null && unboxed(to) != null) {
            boolean isInt = from == Integer.class && (to == Byte.class || to == Short.class || to == Character.class);
            if (isInt || !fits(constant, to)) {
                return null; // Java does this too, or reports it
            }
            return cast(source, to);
        }
        if (isWider && sourceType.isPrimitive()) {
            return cast(source, to);
        }
        if ((to == BigDecimal.class || to == BigInteger.class) && sourceType.isPrimitive()
            && coercions.containsKey(key(describe(sourceType), describe(targetType)))) {
            return null; // coerce does this
        }
        return withRuntime("convert", source, targetType);
    }

    /** As {@link #convertNumber}, for the result of a compound assignment, which is cast to the type of its target. */
    public Expression castNumber(ResolvedType sourceType, Expression source, ResolvedType targetType) {
        Class<?> from = sourceType.isNull() ? null : NUMBERS.get(sourceType.describe());
        Class<?> to   = NUMBERS.get(targetType.describe());
        if (from == null || to == null || from == to || to == Number.class) {
            return null;
        }
        return sourceType.isPrimitive() && unboxed(to) != null
               ? cast(source, to) : withRuntime("cast", source, targetType);
    }

    public static boolean isNumber(ResolvedType type) {
        return NUMBERS.containsKey(type.describe());
    }

    private static Expression cast(Expression source, Class<?> to) {
        return new CastExpr(new PrimitiveType(unboxed(to)), isSimple(source) ? source.clone() : new EnclosedExpr(source.clone()));
    }

    private static Primitive unboxed(Class<?> type) {
        return Primitive.byBoxedTypeName(type.getSimpleName()).orElse(null);
    }

    private static boolean isSimple(Expression expr) {
        return expr.isLiteralExpr() || expr.isNameExpr() || expr.isMethodCallExpr() || expr.isFieldAccessExpr()
               || expr.isEnclosedExpr() || expr.isArrayAccessExpr();
    }

    static Expression withRuntime(String method, Expression source, ResolvedType targetType) {
        String name = targetType.isPrimitive() ? targetType.describe() : NUMBERS.get(targetType.describe()).getName();
        if (name.startsWith("java.lang.")) {name = name.substring("java.lang.".length());}
        Type type = targetType.isPrimitive() ? new PrimitiveType(PrimitiveType.Primitive.valueOf(name.toUpperCase()))
                                             : new ClassOrInterfaceType(null, name);
        return new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), method,
                                  NodeList.nodeList(source.clone(), new ClassExpr(type)));
    }

    /** The number that a literal stands for, or null if the expression is not one. */
    private static Number constantOf(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {return constantOf(enclosed.getInner());}
        if (expr instanceof UnaryExpr unary && unary.getOperator() == UnaryExpr.Operator.MINUS) {
            Number number = constantOf(unary.getExpression());
            return number == null ? null : new BigDecimal(number.toString()).negate();
        }
        try {
            if (expr instanceof IntegerLiteralExpr literal) {return literal.asNumber();}
            if (expr instanceof LongLiteralExpr literal) {return literal.asNumber();}
            if (expr instanceof DoubleLiteralExpr literal) {return new BigDecimal(String.valueOf(literal.asDouble()));}
            return expr instanceof CharLiteralExpr literal ? (int) JavaLiterals.unescape(literal.getValue()).charAt(0) : null;
        } catch (NumberFormatException e) {
            return null; // too large, infinite or not a number
        }
    }

    private static boolean fits(Number constant, Class<?> type) {
        if (type == Double.class || type == Float.class) {return true;}
        BigDecimal value = new BigDecimal(constant.toString());
        BigDecimal min   = new BigDecimal(type == Long.class ? Long.MIN_VALUE : type == Integer.class ? Integer.MIN_VALUE
                                          : type == Short.class ? Short.MIN_VALUE : type == Byte.class ? Byte.MIN_VALUE : 0);
        BigDecimal max   = new BigDecimal(type == Long.class ? Long.MAX_VALUE : type == Integer.class ? Integer.MAX_VALUE
                                          : type == Short.class ? Short.MAX_VALUE : type == Byte.class ? Byte.MAX_VALUE : Character.MAX_VALUE);
        return value.stripTrailingZeros().scale() <= 0 && value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
    }

    private static boolean isBigNumber(ResolvedType type) {
        String name = type.describe();
        return name.equals(BigDecimal.class.getCanonicalName()) || name.equals(BigInteger.class.getCanonicalName());
    }

    private String describe(ResolvedType type) {
        return type.isPrimitive() ? type.describe().toUpperCase() : type.describe();
    }
}

