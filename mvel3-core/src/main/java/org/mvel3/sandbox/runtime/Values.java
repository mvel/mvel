package org.mvel3.sandbox.runtime;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * {@code equals}, {@code hashCode}, {@code compareTo} and {@code toString} for a script. The results are those of Java, but each element, text and number that is touched is charged,
 * also deep inside, and no code of the host runs that {@link Others} did not allow.
 *
 * <p>Where Java's hash differs from run to run, there is another one: enum constants have that of their name, objects without a {@code hashCode} of their own have a number, in order of first use.
 *
 * <p>There is one for each evaluation. It is public only so that code which was made for a script can pass it on.
 */
public final class Values {

    /** Classes of the JDK that never change, and whose work is small. Texts and large numbers are dealt with on their own. No subclass is meant. */
    private static final Set<Class<?>> SMALL = Set.of(Boolean.class, Character.class, Byte.class, Short.class, Integer.class, Long.class, Float.class, Double.class, UUID.class,
                                                      LocalDate.class, LocalTime.class, LocalDateTime.class, Instant.class, ZonedDateTime.class, OffsetDateTime.class, YearMonth.class, Year.class,
                                                      Duration.class, Period.class, OptionalInt.class, OptionalLong.class, OptionalDouble.class);

    /** Whose texts are made in one piece. */
    private static final Set<Class<?>> IS_SHORT = Set.of(Boolean.class, Character.class, Byte.class, Short.class, Integer.class, Long.class, UUID.class);

    /** Whether equals and hashCode of a class are those of {@link Object}, which run no code of the host. */
    private static final ClassValue<Boolean> IS_IDENTITY = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return isOfObject(type, "equals", Object.class) && isOfObject(type, "hashCode");
        }
    };

    /** Whether toString is that of {@link Object} or {@link Enum}. */
    private static final ClassValue<Boolean> HAS_PLAIN_TEXT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return isOfObject(type, "toString");
        }
    };

    final Meter meter;

    final         Others               others;
    private       Map<Object, Integer> numbers;

    Values(Meter meter, Others others) {
        this.meter  = meter;
        this.others = others;
    }

    boolean equal(Object left, Object right) {
        meter.step();
        if (left == right) {return true;}
        if (left == null || right == null) {return false;}
        Class<?> type = left.getClass();
        if (type == String.class) {
            if (right.getClass() != String.class || ((String) left).length() != ((String) right).length()) {return false;}
            meter.bulk(((String) left).length());
            return left.equals(right);
        }
        if (isSmall(left)) {return isSmall(right) && left.equals(right);}
        if (isNumber(type)) {
            if (right.getClass() != type) {return false;}
            meter.bulk(bytes(left));
            return left.equals(right);
        }
        if (left instanceof Enum) {return false;}
        meter.enter();
        try {
            if (left instanceof ScriptValue value) {return value.equalTo(right);}
            if (left instanceof Optional<?> l) {
                return right instanceof Optional<?> r && l.isPresent() == r.isPresent() && (l.isEmpty() || equal(l.get(), r.get()));
            }
            return !IS_IDENTITY.get(type) && others.equal(left, right);
        } finally {
            meter.exit();
        }
    }

    int hash(Object object) {
        meter.step();
        if (object == null) {return 0;}
        if (object instanceof String text) {
            meter.bulk(text.length());
            return text.hashCode();
        }
        if (object instanceof MathContext context) {return context.getPrecision() + 59 * context.getRoundingMode().name().hashCode();}
        if (isSmall(object)) {return object.hashCode();}
        if (isNumber(object.getClass())) {
            meter.bulk(bytes(object));
            return object.hashCode();
        }
        if (object instanceof Enum<?> constant) {return constant.name().hashCode();}
        meter.enter();
        try {
            if (object instanceof ScriptValue value) {return value.hash();}
            if (object instanceof Optional<?> optional) {return optional.isEmpty() ? 0 : hash(optional.get());}
            return IS_IDENTITY.get(object.getClass()) ? number(object) : others.hash(object);
        } finally {
            meter.exit();
        }
    }

    /** Stands for the hash that differs from run to run in Java. */
    int number(Object object) {
        if (numbers == null) {numbers = new IdentityHashMap<>();}
        Integer number = numbers.get(object);
        if (number == null) {
            meter.object(4);
            number = numbers.size() + 1;
            numbers.put(object, number);
        }
        return number;
    }

    /** The natural order. */
    int compare(Object left, Object right) {
        meter.step();
        if (left == null || right == null) {throw new NullPointerException("null has no order");}
        Class<?> type = left.getClass();
        if (left instanceof Enum<?> l) {
            if (!(right instanceof Enum<?> r) || l.getDeclaringClass() != r.getDeclaringClass()) {throw notComparable(left, right);}
            return Integer.compare(l.ordinal(), r.ordinal());
        }
        if (type == String.class || isNumber(type) || isSmall(left)) {
            if (right.getClass() != type || !(left instanceof Comparable)) {throw notComparable(left, right);}
            if (type == String.class) {
                meter.bulk(Math.min(((String) left).length(), ((String) right).length()));
            } else if (isNumber(type)) {
                NumberWork.ADD.charge(this, digits(left) + digits(right)); // different scales have to be made equal
            }
            @SuppressWarnings("unchecked")
            int result = ((Comparable<Object>) left).compareTo(right);
            return result;
        }
        if (left instanceof ScriptValue || !(left instanceof Comparable)) {throw notComparable(left, right);}
        meter.enter();
        try {
            return others.compare(left, right);
        } finally {
            meter.exit();
        }
    }

    private static ClassCastException notComparable(Object left, Object right) {
        return new ClassCastException(left.getClass().getName() + " cannot be compared with " + right.getClass().getName());
    }

    String text(Object object) {
        if (object instanceof String text) {
            meter.step();
            return text;
        }
        Text out = new Text(meter);
        print(object, out);
        return out.toString();
    }

    void print(Object object, Text out) {
        meter.step();
        if (object == null) {
            out.add("null");
        } else if (object instanceof String text) {
            out.add(text);
        } else if (isSmall(object)) {
            if (IS_SHORT.contains(object.getClass())) {
                meter.object(4); // the text of its own
            } else {
                meter.memory(1_100); // and what it is put together in
            }
            out.add(object.toString());
        } else if (isNumber(object.getClass())) {
            NumberWork.PRINT.charge(this, digits(object));
            out.add(object.toString());
        } else if (object instanceof Throwable error && ScriptErrors.print(error) != null) {
            meter.object(4);
            out.add(ScriptErrors.print(error));
        } else {
            meter.enter();
            try {
                if (object instanceof ScriptValue value) {
                    value.print(out);
                } else if (object instanceof Optional<?> optional) {
                    if (optional.isEmpty()) {
                        out.add("Optional.empty");
                    } else {
                        out.add("Optional[");
                        print(optional.get(), out);
                        out.add("]");
                    }
                } else if (object instanceof Enum<?> constant && HAS_PLAIN_TEXT.get(object.getClass())) {
                    out.add(constant.name());
                } else if (IS_IDENTITY.get(object.getClass()) && HAS_PLAIN_TEXT.get(object.getClass())) {
                    out.add(name(object.getClass()) + "@" + Integer.toHexString(number(object)));
                } else {
                    out.add(others.text(object));
                }
            } finally {
                meter.exit();
            }
        }
    }

    /** The names of lambdas contain numbers that differ from run to run. */
    private static String name(Class<?> type) {
        String name = type.getName();
        if (!type.isHidden()) {return name;}
        int lambda = name.indexOf("$$Lambda");
        return lambda >= 0 ? name.substring(0, lambda) + "$$Lambda" : name.substring(0, name.indexOf('/'));
    }

    /** Texts, numbers, dates and the like, which never change. Enum constants of the host count, too. */
    static boolean isPlain(Object object) {
        return object == null || object instanceof String || object instanceof Enum || isSmall(object) || isNumber(object.getClass());
    }

    static boolean isComparedByIdentity(Object object) {
        return IS_IDENTITY.get(object.getClass());
    }

    private static boolean isSmall(Object object) {
        return SMALL.contains(object.getClass()) || object instanceof ZoneId || object.getClass() == MathContext.class;
    }

    private static boolean isNumber(Class<?> type) {
        return type == BigDecimal.class || type == BigInteger.class;
    }

    private long bytes(Object number) {
        if (number instanceof BigDecimal) {meter.object(6);} // for the unscaled value
        BigInteger digits = number instanceof BigDecimal decimal ? decimal.unscaledValue() : (BigInteger) number;
        return digits.bitLength() >> 3;
    }

    private static long digits(Object number) {
        return number instanceof BigDecimal decimal ? NumberWork.digits(decimal) : NumberWork.digits((BigInteger) number);
    }

    private static boolean isOfObject(Class<?> type, String method, Class<?>... parameters) {
        try {
            Class<?> declaredBy = type.getMethod(method, parameters).getDeclaringClass();
            return declaredBy == Object.class || declaredBy == Enum.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }
}
