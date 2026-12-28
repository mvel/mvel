package org.mvel3.imperfect.fuzzy;

import org.mvel3.units.UnitType;

import java.math.BigDecimal;

public interface MembershipFunction {
    double evaluate(BigDecimal crispValue);
    String name();
    default UnitType<?> unit() { return null; }

    default double[] domain() {
        throw new UnsupportedOperationException(
                "MembershipFunction '" + name() + "' must implement domain()");
    }


    default double peak() {
        throw new UnsupportedOperationException(
                "MembershipFunction '" + name() + "' must implement peak()");
    }
}
