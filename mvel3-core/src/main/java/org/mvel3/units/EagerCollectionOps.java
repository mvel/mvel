package org.mvel3.units;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public final class EagerCollectionOps {

    private EagerCollectionOps() {}

    public static <T> ReifiableArrayList<T> filter(Iterable<T> source, String sigKey, Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) if (predicate.test(t)) result.add(t);
        return result;
    }

    public static <T, R> ReifiableArrayList<R> map(Iterable<T> source, Function<T, R> mapper) {
        ReifiableArrayList<R> result = new ReifiableArrayList<>("List<?>");
        for (T t : source) result.add(mapper.apply(t));
        return result;
    }

    public static <T, R> ReifiableArrayList<R> flatMap(Iterable<T> source, Function<T, Iterable<R>> mapper) {
        ReifiableArrayList<R> result = new ReifiableArrayList<>("List<?>");
        for (T t : source) for (R r : mapper.apply(t)) result.add(r);
        return result;
    }

    public static <T> ReifiableArrayList<T> take(Iterable<T> source, String sigKey, int n) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        int count = 0;
        for (T t : source) {
            if (count >= n) break;
            result.add(t);
            count++;
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> drop(Iterable<T> source, String sigKey, int n) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        int count = 0;
        for (T t : source) {
            if (count >= n) result.add(t);
            count++;
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> takeWhile(Iterable<T> source, String sigKey, Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) {
            if (!predicate.test(t)) break;
            result.add(t);
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> dropWhile(Iterable<T> source, String sigKey, Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        boolean dropping = true;
        for (T t : source) {
            if (dropping && predicate.test(t)) continue;
            dropping = false;
            result.add(t);
        }
        return result;
    }

    public static <T> ReifiableArrayList<T> distinct(Iterable<T> source, String sigKey) {
        Set<T> seen = new LinkedHashSet<>();
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) if (seen.add(t)) result.add(t);
        return result;
    }

    public static <T> ReifiableArrayList<T> peek(Iterable<T> source, String sigKey, Consumer<T> action) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(sigKey);
        for (T t : source) {
            action.accept(t);
            result.add(t);
        }
        return result;
    }
}
