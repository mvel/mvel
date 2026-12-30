package org.mvel3.sandbox.runtime;

import com.sun.management.ThreadMXBean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mvel3.sandbox.Limits;

import java.lang.management.ManagementFactory;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.DayOfWeek;
import java.time.DateTimeException;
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
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAdjuster;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptDatesTest {

    private static final String[] TEXTS = {"2024-02-29", "2023-02-29", "10:15", "10:15:30.123456789", "2024-02-29T10:15", "2024-02-29T10:15:30Z", "2024-03-31T02:30+01:00[Europe/Berlin]", "2024-02-29T10:15+02:00", "2024-02", "2024", "+999999999-12-31",
                                          "PT1H30M", "P2DT-3.5S", "PT999999999999999999999999S", "P1Y2M3D", "P-5W", "Europe/Berlin", "Z", "GMT+2", "+02:30", "+19:00", "Europe/Nowhere", "../etc", "123e4567-e89b-12d3-a456-426614174000", "1-2-3-4-5",
                                          "", " ", "x", "1".repeat(900), "PT" + "1".repeat(900) + "S", "2024-03-31T02:30+01:00[" + "a".repeat(900)};

    private static final List<Class<?>> TYPES = List.of(LocalDateTime.class, LocalDate.class, LocalTime.class, Instant.class, ZonedDateTime.class, OffsetDateTime.class, YearMonth.class, Year.class, Duration.class, Period.class, ZoneId.class, ZoneOffset.class, UUID.class);

    private static class HostText implements CharSequence {
        @Override
        public int length() {
            throw new AssertionError("called");
        }

        @Override
        public char charAt(int index) {
            throw new AssertionError("called");
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("called");
        }
    }

    private static Values values() {
        return ValuesTest.values(Limits.DEFAULT);
    }

    private static Object call(Method method, Object... arguments) throws Exception {
        try {
            return method.invoke(null, arguments);
        } catch (InvocationTargetException e) {
            return e.getCause().getClass() + " " + e.getCause().getMessage();
        }
    }

    @Test
    void textsAreReadAsInJava() throws Exception {
        int count = 0;
        for (Class<?> type : TYPES) {
            String name   = type.getSimpleName();
            String prefix = type == UUID.class ? "uuid" : Character.toLowerCase(name.charAt(0)) + name.substring(1);
            for (Method method : ScriptDates.class.getDeclaredMethods()) {
                if (!method.getName().matches(prefix + "(Parse|Of|FromString)")) {continue;}
                Class<?> parameter = method.getParameterTypes()[1];
                Method   java      = type.getMethod(type == UUID.class ? "fromString" : method.getName().endsWith("Of") ? "of" : "parse", parameter);
                for (String text : TEXTS) {
                    assertThat(call(method, values(), text)).as(name + " " + text).isEqualTo(call(java, text));
                }
                assertThat(call(method, values(), null).toString()).startsWith("class java.lang.NullPointerException");
                count++;
            }
        }
        assertThat(count).isEqualTo(TYPES.size());
    }

    @Test
    void adjustersBehaveAsInJava() throws Exception {
        int count = 0;
        for (Method method : TemporalAdjusters.class.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) || method.getName().equals("ofDateAdjuster")) {continue;}
            Class<?>[] types = method.getParameterTypes();
            Class<?>[] ours  = new Class<?>[types.length + 1];
            ours[0] = Values.class;
            System.arraycopy(types, 0, ours, 1, types.length);
            Method replacement = ScriptDates.class.getMethod("temporalAdjusters" + Character.toUpperCase(method.getName().charAt(0)) + method.getName().substring(1), ours);
            for (int day = 1; day <= 31; day++) {
                Object[] arguments = types.length == 0 ? new Object[0] : types.length == 1 ? new Object[]{DayOfWeek.of(day % 7 + 1)} : new Object[]{day % 9 - 4, DayOfWeek.of(day % 7 + 1)};
                Object[] all       = new Object[ours.length];
                all[0] = values();
                System.arraycopy(arguments, 0, all, 1, arguments.length);
                TemporalAdjuster adjuster = (TemporalAdjuster) replacement.invoke(null, all);
                LocalDate        date     = LocalDate.of(2024, 1, day).plusMonths(day % 3);
                assertThat(date.with(adjuster)).as(method + " " + date).isEqualTo(date.with((TemporalAdjuster) method.invoke(null, arguments)));
            }
            count++;
        }
        assertThat(count).isEqualTo(13);
    }

    @Test
    void onlyAdjustersOfOursAreValues() {
        TemporalAdjuster ours = ScriptDates.temporalAdjustersLastDayOfMonth(values());
        TemporalAdjuster host = new TemporalAdjuster() {
            @Override
            public Temporal adjustInto(Temporal temporal) {
                throw new AssertionError("called");
            }
        };
        assertThat(ScriptObjects.value(ours)).isSameAs(ours);
        assertThatThrownBy(() -> ScriptObjects.value(host)).isInstanceOf(SecurityException.class);
    }

    @Test
    void textsOfTheHostAreNotCalled() {
        assertThatThrownBy(() -> ScriptDates.localDateParse(values(), new HostText())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> ScriptDates.durationParse(values(), new StringBuilder("PT1S"))).isInstanceOf(SecurityException.class);
    }

    @Test
    void readingCosts() {
        Values values = values();
        ScriptDates.localDateParse(values, "2024-02-29");
        assertThat(values.meter.steps()).isEqualTo(3);
        assertThat(ScriptDates.dividedBy(values, Duration.ofDays(1), Duration.ofHours(5))).isEqualTo(4);
        assertThat(values.meter.steps()).isEqualTo(9);
        assertThatThrownBy(() -> ScriptDates.uuidFromString(values, "1".repeat(992))).isInstanceOf(IllegalArgumentException.class);
        assertThat(values.meter.steps()).isEqualTo(74);
        ScriptDates.dividedBy(values, Duration.ofSeconds(Long.MAX_VALUE, 999_999_999), Duration.ofSeconds(Long.MIN_VALUE, 1));
        assertThat(values.meter.steps()).as("many zeros to take off").isEqualTo(85);
    }

    private static final List<Temporal> DATES = List.of(ZonedDateTime.of(LocalDateTime.MIN, ZoneId.of("Europe/Paris")), OffsetDateTime.MIN, OffsetDateTime.MAX,
            ZonedDateTime.of(LocalDateTime.MAX, ZoneId.of("Asia/Tokyo")), ZonedDateTime.of(LocalDateTime.MIN, ZoneId.of("Pacific/Apia")), ZonedDateTime.of(LocalDateTime.MAX, ZoneId.of("America/New_York")),
            ZonedDateTime.of(1970, 12, 31, 23, 59, 0, 0, ZoneId.of("Asia/Tokyo")), ZonedDateTime.of(2024, 3, 31, 2, 30, 0, 5, ZoneId.of("Europe/Paris")), LocalDateTime.of(1600, 1, 1, 1, 1),
            Instant.MIN, Instant.MAX, Instant.EPOCH, LocalTime.NOON, LocalDate.MAX, LocalDate.EPOCH, Year.of(2024), YearMonth.of(2024, 5));

    private static Object result(Callable<?> code) {
        try {
            return code.call();
        } catch (Exception e) {
            return e.getClass();
        }
    }

    @Test
    void timeBetweenIsAsInJava() {
        for (Temporal from : DATES) {
            for (Temporal to : DATES) {
                assertThat(result(() -> ScriptDates.durationBetween(values(), from, to))).as("%s %s", from, to).isEqualTo(result(() -> Duration.between(from, to)));
                for (ChronoUnit unit : ChronoUnit.values()) {
                    Object java = result(() -> from.until(to, unit));
                    assertThat(result(() -> ScriptDates.until(values(), from, to, unit))).as("%s %s %s", from, to, unit).isEqualTo(java);
                    assertThat(result(() -> ScriptDates.between(values(), unit, from, to))).as("%s %s %s", from, to, unit).isEqualTo(java);
                }
            }
            assertThat(result(() -> ScriptDates.durationBetween(values(), from, null))).isEqualTo(result(() -> Duration.between(from, null)));
        }
    }

    /** Java throws and catches exceptions inside, whose traces are as long as the script is deep. */
    @Test
    void timeBetweenChargesForHiddenExceptions() {
        Values values = ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(Long.MAX_VALUE).withSteps(Long.MAX_VALUE));
        int    levels = 100;
        for (int i = 0; i < levels; i++) {values.meter.enter();}
        deep(10 * levels, () -> {
            for (Temporal from : DATES) {
                for (Temporal to : DATES) {
                    if (from instanceof LocalTime || to instanceof LocalTime || !from.isSupported(ChronoField.INSTANT_SECONDS) || !to.isSupported(ChronoField.INSTANT_SECONDS)) {continue;}
                    assertPaid(values, from + " " + to, () -> ScriptDates.durationBetween(values, from, to));
                    for (ChronoUnit unit : List.of(ChronoUnit.HOURS, ChronoUnit.DAYS)) {
                        assertPaid(values, from + " " + to + " " + unit, () -> ScriptDates.until(values, from, to, unit));
                        assertPaid(values, from + " " + to + " " + unit, () -> ScriptDates.between(values, unit, from, to));
                    }
                }
            }
        });
    }

    private static void assertPaid(Values values, String what, Callable<?> code) {
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long         least   = Long.MAX_VALUE;
        long         charged = 0;
        for (int i = 0; i < 5; i++) {
            long left   = values.meter.memoryLeft();
            long before = threads.getCurrentThreadAllocatedBytes();
            try {
                code.call();
            } catch (DateTimeException e) {
                ScriptErrors.caught(values, e); // as the script would
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            least   = Math.min(least, threads.getCurrentThreadAllocatedBytes() - before);
            charged = left - values.meter.memoryLeft();
        }
        assertThat(least).as(what).isLessThan(charged + 1_000);
    }

    private static void deep(int frames, Runnable code) {
        if (frames == 0) {
            code.run();
        } else {
            deep(frames - 1, code);
        }
    }

    @Test
    void timeBetweenTakesNoDatesOfTheHost() {
        Temporal host = (Temporal) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Temporal.class}, (proxy, method, arguments) -> {
            throw new AssertionError("called");
        });
        Instant now = Instant.EPOCH;
        for (Executable code : List.<Executable>of(() -> ScriptDates.durationBetween(values(), host, now), () -> ScriptDates.durationBetween(values(), now, host),
                () -> ScriptDates.until(values(), now, host, ChronoUnit.DAYS), () -> ScriptDates.between(values(), ChronoUnit.DAYS, now, host), () -> ScriptDates.between(values(), ChronoUnit.DAYS, host, now))) {
            assertThatThrownBy(code::execute).isInstanceOf(SecurityException.class);
        }
    }

    @Test
    void longTextsAreRefused() {
        String text = "P" + "0".repeat(100_000) + "1D";
        assertThatThrownBy(() -> ScriptDates.periodParse(values(), text)).isInstanceOf(java.time.format.DateTimeParseException.class).hasMessage("The text is too long for a date");
        assertThatThrownBy(() -> ScriptDates.zoneIdOf(values(), text)).isInstanceOf(java.time.DateTimeException.class);
        assertThatThrownBy(() -> ScriptDates.uuidFromString(values(), text)).isInstanceOf(IllegalArgumentException.class);
    }
}
