package org.mvel3.units.temporal;

import org.mvel3.units.AliasFor;
import org.mvel3.units.Quantity;
import org.mvel3.units.Time;

import java.math.BigDecimal;
import java.time.Duration;

public class TemporalUnits {

    private static final BigDecimal MILLIS_PER_SECOND = new BigDecimal("1000");

    @AliasFor(Seconds.class)
    public static Quantity<Time> s(String v) { return Quantity.of(v, new Seconds()); }

    @AliasFor(Seconds.class)
    public static Quantity<Time> sec(String v) { return s(v); }

    @AliasFor(Milliseconds.class)
    public static Quantity<Time> ms(String v) { return Quantity.of(v, new Milliseconds()); }

    @AliasFor(Minutes.class)
    public static Quantity<Time> min(String v) { return Quantity.of(v, new Minutes()); }

    @AliasFor(Hours.class)
    public static Quantity<Time> h(String v) { return Quantity.of(v, new Hours()); }

    @AliasFor(Hours.class)
    public static Quantity<Time> hr(String v) { return h(v); }

    @AliasFor(Days.class)
    public static Quantity<Time> d(String v) { return Quantity.of(v, new Days()); }

    @AliasFor(Days.class)
    public static Quantity<Time> days(String v) { return d(v); }

    public static long toMillis(Quantity<Time> q) {
        return q.siValue().multiply(MILLIS_PER_SECOND).longValue();
    }

    public static Duration toDuration(Quantity<Time> q) {
        return Duration.ofMillis(toMillis(q));
    }

    public static Quantity<Time> fromDuration(Duration duration) {
        BigDecimal seconds = BigDecimal.valueOf(duration.toMillis()).divide(MILLIS_PER_SECOND);
        Seconds unit = new Seconds();
        return new Quantity<>(seconds, unit, unit.dimensionVector());
    }
}
