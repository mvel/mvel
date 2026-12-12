package org.mvel3.imperfect;

import java.math.BigDecimal;

import org.mvel3.units.UnitType;

public interface MembershipFunction {
    double evaluate(BigDecimal crispValue);
    String name();
    default UnitType<?> unit() { return null; }
}
