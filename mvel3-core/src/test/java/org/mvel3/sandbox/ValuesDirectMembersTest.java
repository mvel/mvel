package org.mvel3.sandbox;

import com.sun.management.ThreadMXBean;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** A direct member costs one step, so it must be fast whatever a script gives it. This calls each with large and extreme values. */
class ValuesDirectMembersTest {

    private static final int  ELEMENTS     = 500_000;
    private static final int  CALLS        = 200;
    private static final long MOST_NANOS   = 1_000_000;
    /** The largest are dates with zones, which take about 1.5 kB. An exception that the JDK catches itself takes 22 kB here, and 40 µs. */
    private static final long MOST_BYTES   = 4_000;
    private static final int  DEPTH        = 1_000;

    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static final Map<Class<?>, List<Object>> PRIMITIVES = Map.of(
            int.class, List.of(0, 1, -1, 7, 31, Integer.MAX_VALUE, Integer.MIN_VALUE),
            long.class, List.of(0L, 1L, -1L, 999_999_999L, Long.MAX_VALUE, Long.MIN_VALUE),
            double.class, List.of(0d, -1d, 1e22 + 1, Double.MAX_VALUE, Double.MIN_VALUE, Double.NaN, Double.NEGATIVE_INFINITY),
            float.class, List.of(0f, Float.MAX_VALUE, Float.MIN_VALUE, Float.NaN),
            char.class, List.of('a', '\uffff'),
            boolean.class, List.of(true, false),
            byte.class, List.of((byte) 0, (byte) -128),
            short.class, List.of((short) 0, (short) -32768));

    private static final List<Object> HOSTILE = new ArrayList<>();

    /** How often the member that was attacked last gave a result. */
    private static int succeeded;

    /** Keeps the JIT from leaving out a call whose result nobody uses. */
    static volatile Object sink;

    @BeforeAll
    static void makeHostileValues() {
        String        text    = "a".repeat(64 << 20);
        List<Integer> numbers = IntStream.range(0, ELEMENTS).boxed().toList();
        BigInteger    digits  = new BigInteger("7".repeat(1_000));

        Map<Object, Object> map = new HashMap<>();
        numbers.forEach(n -> map.put(n, n));
        // An emptied map keeps its large table, and walking through it takes long
        Map<Object, Object> emptied = new HashMap<>(map);
        emptied.clear();
        Map<Object, Object> almostEmpty = new HashMap<>(map);
        almostEmpty.clear();
        almostEmpty.put(ELEMENTS - 1, 1);

        // 30 lists, which are 2^30 for who walks through them
        Object doubled = 1;
        Object entry   = 1;
        Object nested  = 1;
        for (int i = 0; i < 30; i++) {
            doubled = List.of(doubled, doubled);
            entry   = Map.entry(entry, entry);
        }
        for (int i = 0; i < 100_000; i++) {nested = new ArrayList<>(Collections.singletonList(nested));}

        HOSTILE.addAll(List.of(text, "", "Europe/Paris", new StringBuilder("abc"),
                               digits, digits.negate(), BigInteger.ZERO, new BigDecimal(digits, 5_000), new BigDecimal(digits, -9_000), new BigDecimal("1E+9000"),
                               BigDecimal.ONE, new MathContext(1_000), new MathContext(Integer.MAX_VALUE),
                               new ArrayList<>(numbers), numbers, new LinkedHashSet<>(numbers), new ArrayDeque<>(numbers), new ArrayDeque<>(1 << 22), new ArrayList<>(),
                               map, emptied, almostEmpty, new HashSet<>(numbers), new LinkedHashMap<>(map), new TreeMap<>(map), List.of(), Map.of()));
        HOSTILE.addAll(List.of(doubled, entry, nested, Collections.nCopies(Integer.MAX_VALUE, 1), map.entrySet().iterator(), almostEmpty.keySet().iterator(),
                               map.values(), emptied.entrySet(), almostEmpty.values(),
                               Optional.of(doubled), Optional.empty(), OptionalInt.of(1), OptionalLong.of(1), OptionalDouble.of(1), new UUID(1, 2),
                               1, 12, Long.MAX_VALUE, Double.MIN_VALUE, Float.MIN_VALUE, (short) 1, (byte) 1, 'a', true));
        HOSTILE.addAll(List.of(LocalDate.MIN, LocalDate.MAX, LocalDate.of(2024, 2, 29), LocalTime.MAX, LocalTime.NOON,
                               LocalDateTime.MIN, LocalDateTime.MAX, LocalDateTime.of(2024, 2, 29, 1, 1), Instant.EPOCH, Instant.MIN, Instant.MAX,
                               Duration.ZERO, Duration.ofSeconds(Long.MAX_VALUE), Duration.ofNanos(-1), Period.of(Integer.MAX_VALUE, Integer.MIN_VALUE, 1), Period.ofDays(1),
                               YearMonth.of(999_999_999, 1), YearMonth.of(2024, 2), Year.of(-999_999_999), Year.of(2024), ZoneId.of("Europe/Paris"), ZoneOffset.UTC,
                               OffsetDateTime.MIN, OffsetDateTime.MAX, OffsetDateTime.of(2024, 2, 29, 1, 1, 0, 0, ZoneOffset.UTC),
                               ZonedDateTime.of(LocalDateTime.MAX, ZoneId.of("Asia/Tokyo")), ZonedDateTime.of(2030, 3, 31, 2, 30, 0, 0, ZoneId.of("Europe/Paris")),
                               TemporalAdjusters.lastDayOfMonth()));
        HOSTILE.addAll(List.of(ChronoUnit.NANOS, ChronoUnit.DAYS, ChronoUnit.YEARS, ChronoUnit.FOREVER, DayOfWeek.FRIDAY, Month.MAY, RoundingMode.UP,
                               new ArithmeticException(text), new IllegalStateException("closed"), new IllegalArgumentException(), new NoSuchElementException()));
        HOSTILE.addAll(List.of(new int[ELEMENTS], new long[ELEMENTS], new double[ELEMENTS], new char[ELEMENTS], numbers.toArray()));
    }

    @Test
    void directMembersAreFastWhateverTheyGet() {
        List<String>  problems = new ArrayList<>();
        AtomicInteger attacked = new AtomicInteger();
        assertTimeoutPreemptively(Duration.ofSeconds(90), () -> {
            deep(DEPTH, () -> {
                for (ValuesList.Entry entry : ValuesList.get().entries()) {
                    entry.members.forEach((signature, member) -> {
                        if (entry.decisions.get(signature).charge() != Charge.DIRECT && entry.decisions.get(signature).charge() != Charge.SLOW || member instanceof Field) {return;}
                        String problem = attack(entry.type, (Executable) member);
                        attacked.incrementAndGet();
                        if (succeeded == 0) {problems.add(entry.type.getName() + " " + signature + ": was never called with success");}
                        if (problem != null) {problems.add(entry.type.getName() + " " + signature + ": " + problem);}
                    });
                }
            });
        });
        assertThat(problems).isEmpty();
        assertThat(attacked).as("direct members").hasValueGreaterThan(700);
    }

    private static void deep(int frames, Runnable code) {
        if (frames == 0) {
            code.run();
        } else {
            deep(frames - 1, code);
        }
    }

    @Test
    void theCheckFindsMembersThatAreNotDirect() throws Exception {
        Method between = Duration.class.getMethod("between", java.time.temporal.Temporal.class, java.time.temporal.Temporal.class);
        deep(DEPTH, () -> assertThat(attack(Duration.class, between)).as("catches exceptions inside").isNotNull());
        assertThat(attack(ZoneId.class, ZoneId.class.getMethod("ofOffset", String.class, ZoneOffset.class))).isNotNull();
        assertThat(attack(String.class, String.class.getMethod("indexOf", String.class))).isNotNull();
        assertThat(attack(List.class, List.class.getMethod("contains", Object.class))).isNotNull();
    }

    /** Calls the member with many combinations of hostile values. Gives what went wrong, or null. */
    private static String attack(Class<?> type, Executable member) {
        boolean            onObject = member instanceof Method && !Modifier.isStatic(member.getModifiers());
        List<List<Object>> choices  = new ArrayList<>();
        if (onObject) {choices.add(valuesFor(type));}
        for (Class<?> parameter : member.getParameterTypes()) {choices.add(valuesFor(parameter));}

        succeeded = 0;
        long   combinations = choices.stream().mapToLong(List::size).reduce(1, (a, b) -> a * b);
        Random random       = new Random(1);
        for (long i = 0; i < Math.min(combinations, CALLS); i++) {
            long     number    = combinations <= CALLS ? i : Math.floorMod(random.nextLong(), combinations);
            Object[] arguments = new Object[choices.size()];
            for (int a = 0; a < arguments.length; a++) {
                List<Object> choice = choices.get(a);
                arguments[a] = choice.get((int) (number % choice.size()));
                number /= choice.size();
            }
            if (onObject && arguments[0] == null) {continue;}
            String problem = measure(member, onObject ? arguments[0] : null, onObject ? Arrays.copyOfRange(arguments, 1, arguments.length) : arguments);
            if (problem != null) {return problem;}
        }
        return null;
    }

    /** The best of several calls counts, as the machine may be busy. Only a member that is slow each time gets all of them. */
    private static String measure(Member member, Object target, Object[] arguments) {
        long nanos = Long.MAX_VALUE;
        long bytes = Long.MAX_VALUE;
        for (int i = 0; i < 20 && (nanos > MOST_NANOS || bytes > MOST_BYTES); i++) {
            long bytesBefore = THREADS.getCurrentThreadAllocatedBytes();
            long start       = System.nanoTime();
            long dropped     = 0;
            try {
                sink = member instanceof Method method ? method.invoke(target, arguments) : ((Constructor<?>) member).newInstance(arguments);
                succeeded++;
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof Error) {return "threw " + e.getCause();}
                dropped = 200_000; // the traces are charged where the script catches it
            } catch (ReflectiveOperationException e) {
                return e.toString();
            }
            nanos = Math.min(nanos, System.nanoTime() - start);
            bytes = Math.min(bytes, THREADS.getCurrentThreadAllocatedBytes() - bytesBefore - dropped);
        }
        return nanos <= MOST_NANOS && bytes <= MOST_BYTES ? null : "took " + nanos / 1_000 + " us and " + bytes + " bytes";
    }

    private static List<Object> valuesFor(Class<?> type) {
        List<Object> result = new ArrayList<>(PRIMITIVES.getOrDefault(type, List.of()));
        if (type.isPrimitive()) {return result;}
        HOSTILE.stream().filter(type::isInstance).forEach(result::add);
        if (type.isEnum()) {result.addAll(List.of(type.getEnumConstants()));}
        result.add(null);
        return result;
    }
}
