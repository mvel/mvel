package org.mvel3.test.res;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class StaticTestMethods {

    public static <T> boolean is(List<T> arg) {
        return true;
    }

    public static boolean is(Collection arg) {
        throw new RuntimeException("Wrong method called");
    }

    public static List<Object> getList(Class<?> arg) {
        ArrayList<Object> result = new ArrayList<>();
        result.add(arg);
        return result;
    }

    public static String throwException() {
        throw new RuntimeException("this should throw an exception");
    }
}
