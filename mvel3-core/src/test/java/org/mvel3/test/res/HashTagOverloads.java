package org.mvel3.test.res;

/** Overloads for <code>value#tag</code>. */
public class HashTagOverloads {
    public static String kind(Object v) {return "Object";}
    public static String kind(CharSequence v) {return "CharSequence";}
    public static String kind(String v) {return "String";}
    public static String kind(int v) {return "int";}
    public static String kind(long v) {return "long";}
    public static String kind(double v) {return "double";}

    public static String wide(String v) {return "String";}
    public static String wide(double v) {return "double " + v;}

    public static String either(Comparable<?> v) {return "Comparable";}
    public static String either(CharSequence v) {return "CharSequence";}
}
