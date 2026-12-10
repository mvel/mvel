package org.mvel3.units.rates;

import org.mvel3.units.Dimension;
import org.mvel3.units.Quantity;
import org.mvel3.units.temporal.Days;
import org.mvel3.units.temporal.Hours;
import org.mvel3.units.temporal.Minutes;
import org.mvel3.units.temporal.Seconds;

public class RateModifiers {
    public static <D extends Dimension> Quantity<?> ph(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Hours()));
    }
    public static <D extends Dimension> Quantity<?> pd(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Days()));
    }
    public static <D extends Dimension> Quantity<?> ps(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Seconds()));
    }
    public static <D extends Dimension> Quantity<?> pm(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Minutes()));
    }
}
