package org.mvel3.units;

import java.math.BigDecimal;

public class Spaces {
    public static <D extends Dimension> Quantity<D> delta(Point<D> p) {
        BigDecimal quantitySiValue = p.siValue().subtract(p.unit().siOffset());
        return new Quantity<>(quantitySiValue, p.unit(), p.dims());
    }

    public static <D extends Dimension> Point<D> point(Quantity<D> q) {
        BigDecimal pointSiValue = q.siValue().add(q.unit().siOffset());
        return new Point<>(pointSiValue, q.unit(), q.dims());
    }
}
