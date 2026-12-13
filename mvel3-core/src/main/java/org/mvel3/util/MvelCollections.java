package org.mvel3.util;

import java.util.ArrayList;
import java.util.List;

public final class MvelCollections {

    private MvelCollections() {}

    public static <T> List<T> slice(List<T> list, int start, int end, int step, boolean inclusive) {
        if (step == 0) {
            throw new IllegalArgumentException("Step must not be zero");
        }
        start = Math.max(0, Math.min(start, list.size() - 1));
        end = Math.max(0, Math.min(end, list.size()));
        List<T> result = new ArrayList<>();
        if (step > 0) {
            int limit = inclusive ? end : end - 1;
            for (int i = start; i <= limit && i < list.size(); i += step) {
                result.add(list.get(i));
            }
        } else {
            int limit = inclusive ? end : end + 1;
            for (int i = start; i >= limit && i >= 0; i += step) {
                result.add(list.get(i));
            }
        }
        return result;
    }

    public static String sliceString(String str, int start, int end, int step, boolean inclusive) {
        if (step == 0) {
            throw new IllegalArgumentException("Step must not be zero");
        }
        start = Math.max(0, Math.min(start, str.length() - 1));
        end = Math.max(0, Math.min(end, str.length()));
        StringBuilder sb = new StringBuilder();
        if (step > 0) {
            int limit = inclusive ? end : end - 1;
            for (int i = start; i <= limit && i < str.length(); i += step) {
                sb.append(str.charAt(i));
            }
        } else {
            int limit = inclusive ? end : end + 1;
            for (int i = start; i >= limit && i >= 0; i += step) {
                sb.append(str.charAt(i));
            }
        }
        return sb.toString();
    }

    public static <T> java.util.List<T> sliceAssign(java.util.List<T> list, int begin, int end, java.util.List<T> values) {
        list.subList(begin, end).clear();
        list.addAll(begin, values);
        return values;
    }


}
