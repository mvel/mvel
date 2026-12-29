package org.mvel3.sandbox.runtime;

import java.util.Comparator;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;

/** Marks functions as made by a script, as the compiler will do. */
final class Made {

    private Made() {}

    static <T> Predicate<T> predicate(Predicate<T> code) {
        return (Predicate<T> & ScriptMade) code::test;
    }

    static <T, R> Function<T, R> function(Function<T, R> code) {
        return (Function<T, R> & ScriptMade) code::apply;
    }

    static <T, U, R> BiFunction<T, U, R> biFunction(BiFunction<T, U, R> code) {
        return (BiFunction<T, U, R> & ScriptMade) code::apply;
    }

    static <T> UnaryOperator<T> operator(UnaryOperator<T> code) {
        return (UnaryOperator<T> & ScriptMade) code::apply;
    }

    static <T> Consumer<T> consumer(Consumer<T> code) {
        return (Consumer<T> & ScriptMade) code::accept;
    }

    static <T, U> BiConsumer<T, U> biConsumer(BiConsumer<T, U> code) {
        return (BiConsumer<T, U> & ScriptMade) code::accept;
    }

    static <T> Comparator<T> comparator(Comparator<T> code) {
        return (Comparator<T> & ScriptMade) code::compare;
    }

    static <T> ToIntFunction<T> toInt(ToIntFunction<T> code) {
        return (ToIntFunction<T> & ScriptMade) code::applyAsInt;
    }

    static <T> ToLongFunction<T> toLong(ToLongFunction<T> code) {
        return (ToLongFunction<T> & ScriptMade) code::applyAsLong;
    }

    static <T> ToDoubleFunction<T> toDouble(ToDoubleFunction<T> code) {
        return (ToDoubleFunction<T> & ScriptMade) code::applyAsDouble;
    }
}
