package org.mvel3.units.temperature;

import org.mvel3.units.AliasFor;
import org.mvel3.units.Quantity;

public class TemperatureUnits {

    @AliasFor(Kelvin.class)
    public static Quantity<Temperature> K(String v) { return Quantity.of(v, new Kelvin()); }

    @AliasFor(Kelvin.class)
    public static Quantity<Temperature> kelvin(String v) { return K(v); }

    @AliasFor(Celsius.class)
    public static Quantity<Temperature> C(String v) { return Quantity.of(v, new Celsius()); }

    @AliasFor(Celsius.class)
    public static Quantity<Temperature> celsius(String v) { return C(v); }

    @AliasFor(Fahrenheit.class)
    public static Quantity<Temperature> F(String v) { return Quantity.of(v, new Fahrenheit()); }

    @AliasFor(Fahrenheit.class)
    public static Quantity<Temperature> fahrenheit(String v) { return F(v); }
}
