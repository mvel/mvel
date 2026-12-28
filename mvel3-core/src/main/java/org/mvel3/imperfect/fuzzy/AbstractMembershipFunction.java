package org.mvel3.imperfect.fuzzy;

import java.math.BigDecimal;

import org.mvel3.units.UnitType;

public abstract class AbstractMembershipFunction implements MembershipFunction {
    private final String name;
    private final UnitType<?> unit;

    protected AbstractMembershipFunction(String name) {
        this(name, null);
    }

    protected AbstractMembershipFunction(String name, UnitType<?> unit) {
        this.name = name;
        this.unit = unit;
    }

    @Override
    public final double evaluate(BigDecimal crispValue) {
        if (crispValue == null) return 0.0;
        double v = crispValue.doubleValue();
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, computeDegree(v)));
    }

    protected abstract double computeDegree(double value);

    @Override public String name() { return name; }
    @Override public UnitType<?> unit() { return unit; }
}
