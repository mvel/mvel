package org.mvel3.units.temperature;

import org.mvel3.units.AliasFor;
import org.mvel3.units.Point;

public class TemperatureUnits {

    @AliasFor(Kelvin.class)
    public static Point<Temperature> K(String v) {return Point.of(v, new Kelvin());}

    @AliasFor(Kelvin.class)
    public static Point<Temperature> kelvin(String v) {return K(v);}

    @AliasFor(Celsius.class)
    public static Point<Temperature> C(String v) {return Point.of(v, new Celsius());}

    @AliasFor(Celsius.class)
    public static Point<Temperature> celsius(String v) {return C(v);}

    @AliasFor(Fahrenheit.class)
    public static Point<Temperature> F(String v) {return Point.of(v, new Fahrenheit());}

    @AliasFor(Fahrenheit.class)
    public static Point<Temperature> fahrenheit(String v) {return F(v);}
}
