package org.mvel3.sandbox.runtime;

import java.time.DateTimeException;
import java.time.DayOfWeek;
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
import java.time.temporal.TemporalUnit;
import java.util.UUID;

/** What is called for those members of {@code java.time} that are not small, and for {@code UUID.fromString}. */
public final class ScriptDates {

    /** Makes an adjuster of the JDK known as one that cannot come from the host. */
    static final class Adjuster implements TemporalAdjuster, ScriptMade {
        private final TemporalAdjuster adjuster;

        private Adjuster(TemporalAdjuster adjuster) {
            this.adjuster = adjuster;
        }

        @Override
        public Temporal adjustInto(Temporal temporal) {
            return adjuster.adjustInto(temporal);
        }
    }

    private ScriptDates() {}

    /** A text that something is made of. Null passes, so that Java's own exception follows. */
    private static String text(Values values, CharSequence text) {
        String result = (String) ScriptObjects.value(text);
        if (result != null && result.length() > values.meter.limits.numberTextLength()) {throw ScriptErrors.dateTime("The text is too long for a date");}
        values.meter.steps(3 + (result == null ? 0 : result.length() >> 4));
        values.meter.memory(3_000 + (result == null ? 0 : 8L * result.length()));
        return result;
    }

    public static LocalDate localDateParse(Values values, CharSequence text) {
        return LocalDate.parse(text(values, text));
    }

    public static LocalTime localTimeParse(Values values, CharSequence text) {
        return LocalTime.parse(text(values, text));
    }

    public static LocalDateTime localDateTimeParse(Values values, CharSequence text) {
        return LocalDateTime.parse(text(values, text));
    }

    public static Instant instantParse(Values values, CharSequence text) {
        return Instant.parse(text(values, text));
    }

    public static ZonedDateTime zonedDateTimeParse(Values values, CharSequence text) {
        return ZonedDateTime.parse(text(values, text));
    }

    public static OffsetDateTime offsetDateTimeParse(Values values, CharSequence text) {
        return OffsetDateTime.parse(text(values, text));
    }

    public static YearMonth yearMonthParse(Values values, CharSequence text) {
        return YearMonth.parse(text(values, text));
    }

    public static Year yearParse(Values values, CharSequence text) {
        return Year.parse(text(values, text));
    }

    public static Duration durationParse(Values values, CharSequence text) {
        return Duration.parse(text(values, text));
    }

    public static Period periodParse(Values values, CharSequence text) {
        return Period.parse(text(values, text));
    }

    public static ZoneId zoneIdOf(Values values, String text) {
        return ZoneId.of(text(values, text));
    }

    public static ZoneOffset zoneOffsetOf(Values values, String text) {
        return ZoneOffset.of(text(values, text));
    }

    public static UUID uuidFromString(Values values, String text) {
        if (text != null && text.length() > values.meter.limits.numberTextLength()) {throw ScriptErrors.illegalArgument("The text is too long for a UUID");}
        return UUID.fromString(text(values, text));
    }

    /** Java calculates with a {@code BigDecimal} here, and takes off its zeros one by one. */
    public static long dividedBy(Values values, Duration duration, Duration other) {
        int digits = Math.max(digits(duration), digits(other));
        values.meter.steps(5 + digits / 3);
        values.meter.memory(12_500 + 1_200 * digits);
        return duration.dividedBy(other);
    }

    private static int digits(Duration duration) {
        return (int) Math.log10(1 + Math.abs((double) duration.getSeconds()));
    }

    // Java throws and catches exceptions inside if a date does not fit into another zone, or a time into the nanoseconds of a long. Their traces take 40 µs each in a deep call

    /** Of {@code ZonedDateTime} and {@code OffsetDateTime}. */
    public static long until(Values values, Temporal from, Temporal to, TemporalUnit unit) {
        ScriptObjects.value(to);
        ScriptObjects.value(unit);
        time(values, from, to, exceptions(unit));
        return from.until(to, unit);
    }

    public static long between(Values values, ChronoUnit unit, Temporal from, Temporal to) {
        ScriptObjects.value(from);
        ScriptObjects.value(to);
        time(values, from, to, exceptions(unit));
        return unit.between(from, to);
    }

    public static Duration durationBetween(Values values, Temporal from, Temporal to) {
        ScriptObjects.value(from);
        ScriptObjects.value(to);
        time(values, from, to, 4);
        if (Math.abs(year(from) - year(to)) > 290) {ScriptErrors.hidden(values, 1);}
        try {
            return Duration.between(from, to);
        } catch (DateTimeException e) {
            // Java tries it in two ways
            ScriptErrors.hidden(values, 2);
            throw e;
        }
    }

    /** For a unit of time, Java changes the zone and then the offset, and each can fail. */
    private static int exceptions(TemporalUnit unit) {
        return unit != null && unit.isDateBased() ? 1 : 2;
    }

    private static void time(Values values, Temporal from, Temporal to, int exceptions) {
        values.meter.steps(3);
        values.meter.memory(600);
        if (Math.abs(year(from)) >= Year.MAX_VALUE || Math.abs(year(to)) >= Year.MAX_VALUE) {ScriptErrors.hidden(values, exceptions);}
    }

    /** About, and 0 for a time without a date. */
    private static long year(Temporal temporal) {
        if (temporal instanceof Instant instant) {return 1970 + instant.getEpochSecond() / 31_556_952;}
        return temporal != null && temporal.isSupported(ChronoField.YEAR) ? temporal.get(ChronoField.YEAR) : 0;
    }

    private static TemporalAdjuster adjuster(Values values, TemporalAdjuster adjuster) {
        values.meter.step();
        values.meter.object(8);
        return new Adjuster(adjuster);
    }

    public static TemporalAdjuster temporalAdjustersFirstDayOfMonth(Values values) {
        return adjuster(values, TemporalAdjusters.firstDayOfMonth());
    }

    public static TemporalAdjuster temporalAdjustersLastDayOfMonth(Values values) {
        return adjuster(values, TemporalAdjusters.lastDayOfMonth());
    }

    public static TemporalAdjuster temporalAdjustersFirstDayOfNextMonth(Values values) {
        return adjuster(values, TemporalAdjusters.firstDayOfNextMonth());
    }

    public static TemporalAdjuster temporalAdjustersFirstDayOfYear(Values values) {
        return adjuster(values, TemporalAdjusters.firstDayOfYear());
    }

    public static TemporalAdjuster temporalAdjustersLastDayOfYear(Values values) {
        return adjuster(values, TemporalAdjusters.lastDayOfYear());
    }

    public static TemporalAdjuster temporalAdjustersFirstDayOfNextYear(Values values) {
        return adjuster(values, TemporalAdjusters.firstDayOfNextYear());
    }

    public static TemporalAdjuster temporalAdjustersFirstInMonth(Values values, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.firstInMonth(day));
    }

    public static TemporalAdjuster temporalAdjustersLastInMonth(Values values, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.lastInMonth(day));
    }

    public static TemporalAdjuster temporalAdjustersDayOfWeekInMonth(Values values, int ordinal, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.dayOfWeekInMonth(ordinal, day));
    }

    public static TemporalAdjuster temporalAdjustersNext(Values values, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.next(day));
    }

    public static TemporalAdjuster temporalAdjustersNextOrSame(Values values, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.nextOrSame(day));
    }

    public static TemporalAdjuster temporalAdjustersPrevious(Values values, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.previous(day));
    }

    public static TemporalAdjuster temporalAdjustersPreviousOrSame(Values values, DayOfWeek day) {
        return adjuster(values, TemporalAdjusters.previousOrSame(day));
    }
}
