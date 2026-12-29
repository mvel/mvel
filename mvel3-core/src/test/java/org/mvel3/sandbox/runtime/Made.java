package org.mvel3.sandbox.runtime;

import java.util.Comparator;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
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

    static <T> Supplier<T> supplier(Supplier<T> code) {
        return (Supplier<T> & ScriptMade) code::get;
    }

    static <T> BinaryOperator<T> binaryOperator(BinaryOperator<T> code) {
        return (BinaryOperator<T> & ScriptMade) code::apply;
    }

    static <T, U> BiPredicate<T, U> biPredicate(BiPredicate<T, U> code) {
        return (BiPredicate<T, U> & ScriptMade) code::test;
    }

    static Runnable runnable(Runnable code) {
        return (Runnable & ScriptMade) code::run;
    }

    static IntConsumer intConsumer(IntConsumer code) {
        return (IntConsumer & ScriptMade) code::accept;
    }

    static IntSupplier intSupplier(IntSupplier code) {
        return (IntSupplier & ScriptMade) code::getAsInt;
    }

    static IntPredicate intPredicate(IntPredicate code) {
        return (IntPredicate & ScriptMade) code::test;
    }

    static IntUnaryOperator intUnaryOperator(IntUnaryOperator code) {
        return (IntUnaryOperator & ScriptMade) code::applyAsInt;
    }

    static LongConsumer longConsumer(LongConsumer code) {
        return (LongConsumer & ScriptMade) code::accept;
    }

    static LongSupplier longSupplier(LongSupplier code) {
        return (LongSupplier & ScriptMade) code::getAsLong;
    }

    static LongPredicate longPredicate(LongPredicate code) {
        return (LongPredicate & ScriptMade) code::test;
    }

    static LongUnaryOperator longUnaryOperator(LongUnaryOperator code) {
        return (LongUnaryOperator & ScriptMade) code::applyAsLong;
    }

    static DoubleConsumer doubleConsumer(DoubleConsumer code) {
        return (DoubleConsumer & ScriptMade) code::accept;
    }

    static DoubleSupplier doubleSupplier(DoubleSupplier code) {
        return (DoubleSupplier & ScriptMade) code::getAsDouble;
    }

    static DoublePredicate doublePredicate(DoublePredicate code) {
        return (DoublePredicate & ScriptMade) code::test;
    }

    static DoubleUnaryOperator doubleUnaryOperator(DoubleUnaryOperator code) {
        return (DoubleUnaryOperator & ScriptMade) code::applyAsDouble;
    }
}
