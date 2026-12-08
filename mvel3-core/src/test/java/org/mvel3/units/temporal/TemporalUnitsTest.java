package org.mvel3.units.temporal;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Quantity;
import org.mvel3.units.Time;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class TemporalUnitsTest {

    @Test
    void fiveSecondsAlias() {
        Quantity<Time> q = TemporalUnits.s("5");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void secAliasEqualsS() {
        assertThat(TemporalUnits.sec("5").siValue())
                .isEqualByComparingTo(TemporalUnits.s("5").siValue());
    }

    @Test
    void threeMinutesAlias() {
        Quantity<Time> q = TemporalUnits.min("3");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("180"));
    }

    @Test
    void twoHoursAlias() {
        Quantity<Time> q = TemporalUnits.h("2");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("7200"));
    }

    @Test
    void hrAliasEqualsH() {
        assertThat(TemporalUnits.hr("2").siValue())
                .isEqualByComparingTo(TemporalUnits.h("2").siValue());
    }

    @Test
    void fiveHundredMillisAlias() {
        Quantity<Time> q = TemporalUnits.ms("500");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.500"));
    }

    @Test
    void oneDayAlias() {
        Quantity<Time> q = TemporalUnits.d("1");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("86400"));
    }

    @Test
    void daysAliasEqualsD() {
        assertThat(TemporalUnits.days("3").siValue())
                .isEqualByComparingTo(TemporalUnits.d("3").siValue());
    }

    @Test
    void toMillisConversion() {
        Quantity<Time> fiveSeconds = TemporalUnits.s("5");
        assertThat(TemporalUnits.toMillis(fiveSeconds)).isEqualTo(5000L);
    }

    @Test
    void toMillisSubSecondPrecision() {
        Quantity<Time> q = TemporalUnits.ms("250");
        assertThat(TemporalUnits.toMillis(q)).isEqualTo(250L);
    }

    @Test
    void toDurationConversion() {
        Quantity<Time> threeHours = TemporalUnits.h("3");
        Duration duration = TemporalUnits.toDuration(threeHours);
        assertThat(duration).isEqualTo(Duration.ofHours(3));
    }

    @Test
    void toDurationWithMixedUnits() {
        Quantity<Time> total = TemporalUnits.h("1").add(TemporalUnits.min("30"));
        Duration duration = TemporalUnits.toDuration(total);
        assertThat(duration).isEqualTo(Duration.ofMinutes(90));
    }

    @Test
    void addDifferentTemporalUnits() {
        Quantity<Time> threeHours = TemporalUnits.h("3");
        Quantity<Time> thirtyMinutes = TemporalUnits.min("30");
        Quantity<Time> total = threeHours.add(thirtyMinutes);
        assertThat(TemporalUnits.toMillis(total)).isEqualTo(12600000L);
    }

    @Test
    void fromDurationConversion() {
        Duration duration = Duration.ofSeconds(90);
        Quantity<Time> q = TemporalUnits.fromDuration(duration);
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("90"));
        assertThat(TemporalUnits.toMillis(q)).isEqualTo(90000L);
    }
}
