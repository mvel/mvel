package org.mvel3.units.currency;

import org.mvel3.units.DimensionMismatchException;
import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;

public class CurrencyMismatchException extends DimensionMismatchException {
    private final UnitType<Currency> from;
    private final UnitType<Currency> to;

    public CurrencyMismatchException(UnitType<Currency> from, UnitType<Currency> to) {
        super(from.dimensionVector(), to.dimensionVector());
        this.from = from;
        this.to = to;
    }

    @Override
    public String getMessage() {
        return "Currency mismatch: " + from.getClass().getSimpleName()
               + " and " + to.getClass().getSimpleName()
               + " — use CurrencyOps.convert() for cross-currency operations";
    }

    public UnitType<Currency> getFrom() { return from; }
    public UnitType<Currency> getTo() { return to; }
}
