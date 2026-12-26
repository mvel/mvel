package org.mvel3.test.res;

import java.util.function.BiFunction;
import java.util.function.Function;

/** Each overload says which one it is. */
public class Overloads {
    public final String constructor;

    public Overloads(Object v) {constructor = "Object";}
    public Overloads(CharSequence v) {constructor = "CharSequence";}
    public Overloads(String v) {constructor = "String";}
    public Overloads(double v) {constructor = "double";}
    public Overloads(long v) {constructor = "long";}

    public static String of(Object v) {return "Object";}
    public static String of(CharSequence v) {return "CharSequence";}
    public static String of(String v) {return "String";}
    public static String of(double v) {return "double";}
    public static String of(long v) {return "long";}

    public static String fn(BiFunction<Object, Object, Object> f) {return "BiFunction " + f.apply("a", "b");}
    public static String fn(Function<Object, Object> f) {return "Function " + f.apply("a");}

    public static String any(Object... v) {return "Object...";}
    public static String any(String first, Object... v) {return "String, Object...";}

    public String on(Object v) {return "Object";}
    public String on(CharSequence v) {return "CharSequence";}
    public String on(String v) {return "String";}
    public String on(double v) {return "double";}
    public String on(long v) {return "long";}
}
