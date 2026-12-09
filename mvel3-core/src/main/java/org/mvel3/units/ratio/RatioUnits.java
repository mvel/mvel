package org.mvel3.units.ratio;

import org.mvel3.units.AliasFor;
import org.mvel3.units.Dimensionless;
import org.mvel3.units.Quantity;

public class RatioUnits {

    @AliasFor(Percent.class)
    public static Quantity<Dimensionless> pct(String v) {
        return Quantity.of(v, new Percent());
    }

    @AliasFor(Percent.class)
    public static Quantity<Dimensionless> percent(String v) {
        return pct(v);
    }

    @AliasFor(BasisPoint.class)
    public static Quantity<Dimensionless> bps(String v) {
        return Quantity.of(v, new BasisPoint());
    }

    @AliasFor(PerMille.class)
    public static Quantity<Dimensionless> permille(String v) {
        return Quantity.of(v, new PerMille());
    }

    @AliasFor(PartsPerMillion.class)
    public static Quantity<Dimensionless> ppm(String v) {
        return Quantity.of(v, new PartsPerMillion());
    }
}
