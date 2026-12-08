package org.mvel3.units;

import java.util.HashMap;
import java.util.Map;

public record DimensionVector(Map<Class<? extends Dimension>, Integer> exponents) {

    public static final DimensionVector DIMENSIONLESS = new DimensionVector(Map.of());

    public static DimensionVector of(Class<? extends Dimension> dim) {
        return new DimensionVector(Map.of(dim, 1));
    }

    public static DimensionVector of(Map<Class<? extends Dimension>, Integer> exponents) {
        return new DimensionVector(Map.copyOf(exponents));
    }

    public static DimensionVector forDimension(Class<? extends Dimension> dim) {
        DimensionDef def = dim.getAnnotation(DimensionDef.class);
        if (def != null) {
            DimensionVector v = DIMENSIONLESS;
            for (Class<? extends Dimension> d : def.numerator()) {
                v = v.multiply(forDimension(d));
            }
            for (Class<? extends Dimension> d : def.denominator()) {
                v = v.divide(forDimension(d));
            }
            return v;
        }
        return of(dim);
    }

    public DimensionVector multiply(DimensionVector other) {
        Map<Class<? extends Dimension>, Integer> result = new HashMap<>(exponents);
        other.exponents.forEach((dim, exp) ->
            result.merge(dim, exp, Integer::sum));
        result.values().removeIf(v -> v == 0);
        return new DimensionVector(Map.copyOf(result));
    }

    public DimensionVector divide(DimensionVector other) {
        Map<Class<? extends Dimension>, Integer> result = new HashMap<>(exponents);
        other.exponents.forEach((dim, exp) ->
            result.merge(dim, -exp, Integer::sum));
        result.values().removeIf(v -> v == 0);
        return new DimensionVector(Map.copyOf(result));
    }

    public DimensionVector power(int n) {
        Map<Class<? extends Dimension>, Integer> result = new HashMap<>();
        exponents.forEach((dim, exp) -> result.put(dim, exp * n));
        result.values().removeIf(v -> v == 0);
        return new DimensionVector(Map.copyOf(result));
    }

    public boolean isDimensionless() {
        return exponents.isEmpty();
    }
}
