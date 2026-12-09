package org.mvel3.units;

import java.math.BigDecimal;
import java.util.Iterator;
import java.util.NoSuchElementException;

public final class Progression<T> implements Iterable<T> {

    private final T begin;
    private final T end;
    private final T step;
    private final StepArithmetic<T> arithmetic;

    private Progression(T begin, T end, T step, StepArithmetic<T> arithmetic) {
        if (arithmetic.isZero(step)) {
            throw new IllegalArgumentException("Step must not be zero");
        }
        this.begin = begin;
        this.end = end;
        this.step = step;
        this.arithmetic = arithmetic;
    }

    public T begin() { return begin; }
    public T end() { return end; }
    public T step() { return step; }


    @SuppressWarnings("unchecked")
    public static <T> Progression<T> of(T begin, T end, T step) {
        if (begin instanceof Integer b) {return (Progression<T>) ofInt(b, (Integer) end, (Integer) step);}
        if (begin instanceof Long b) {return (Progression<T>) ofLong(b, (Long) end, (Long) step);}
        if (begin instanceof Double b) {return (Progression<T>) ofDouble(b, (Double) end, (Double) step);}
        if (begin instanceof BigDecimal b) {
            return (Progression<T>) ofBigDecimal(b, (BigDecimal) end, (BigDecimal) step);
        }
        throw new IllegalArgumentException("Unsupported progression type: " + begin.getClass().getName());
    }

    public static Progression<Integer> ofInt(int begin, int end, int step) {
        return new Progression<>(begin, end, step, new IntArithmetic());
    }

    public static Progression<Long> ofLong(long begin, long end, long step) {
        return new Progression<>(begin, end, step, new LongArithmetic());
    }

    public static Progression<Double> ofDouble(double begin, double end, double step) {
        return new Progression<>(begin, end, step, new DoubleArithmetic());
    }

    public static Progression<BigDecimal> ofBigDecimal(BigDecimal begin, BigDecimal end, BigDecimal step) {
        return new Progression<>(begin, end, step, new BigDecimalArithmetic());
    }

    @SuppressWarnings("unchecked")
    public static <D extends Dimension> Progression<Quantity<D>> ofQuantity(
            Quantity<D> begin, Quantity<D> end, Quantity<D> step) {
        return new Progression<>(begin, end, step, (StepArithmetic<Quantity<D>>) (StepArithmetic<?>) new QuantityArithmetic<>());
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private T current = begin;
            private boolean done = false;

            @Override
            public boolean hasNext() {
                if (done) return false;
                return arithmetic.isPositiveStep(step)
                        ? arithmetic.compare(current, end) <= 0
                        : arithmetic.compare(current, end) >= 0;
            }

            @Override
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                T value = current;
                T next = arithmetic.advance(current, step);
                if (arithmetic.isPositiveStep(step)
                        ? arithmetic.compare(next, current) <= 0
                        : arithmetic.compare(next, current) >= 0) {
                    done = true;
                } else {
                    current = next;
                }
                return value;
            }
        };
    }

    interface StepArithmetic<T> {
        T advance(T current, T step);
        int compare(T a, T b);
        boolean isZero(T step);
        boolean isPositiveStep(T step);
    }

    private static final class IntArithmetic implements StepArithmetic<Integer> {
        @Override public Integer advance(Integer c, Integer s) { return c + s; }
        @Override public int compare(Integer a, Integer b) { return Integer.compare(a, b); }
        @Override public boolean isZero(Integer s) { return s == 0; }
        @Override public boolean isPositiveStep(Integer s) { return s > 0; }
    }

    private static final class LongArithmetic implements StepArithmetic<Long> {
        @Override public Long advance(Long c, Long s) { return c + s; }
        @Override public int compare(Long a, Long b) { return Long.compare(a, b); }
        @Override public boolean isZero(Long s) { return s == 0; }
        @Override public boolean isPositiveStep(Long s) { return s > 0; }
    }

    private static final class DoubleArithmetic implements StepArithmetic<Double> {
        @Override public Double advance(Double c, Double s) { return c + s; }
        @Override public int compare(Double a, Double b) { return Double.compare(a, b); }
        @Override public boolean isZero(Double s) { return s == 0.0; }
        @Override public boolean isPositiveStep(Double s) { return s > 0; }
    }

    private static final class BigDecimalArithmetic implements StepArithmetic<BigDecimal> {
        @Override public BigDecimal advance(BigDecimal c, BigDecimal s) { return c.add(s); }
        @Override public int compare(BigDecimal a, BigDecimal b) { return a.compareTo(b); }
        @Override public boolean isZero(BigDecimal s) { return s.signum() == 0; }
        @Override public boolean isPositiveStep(BigDecimal s) { return s.signum() > 0; }
    }

    private static final class QuantityArithmetic<D extends Dimension> implements StepArithmetic<Quantity<D>> {
        @Override public Quantity<D> advance(Quantity<D> c, Quantity<D> s) { return c.add(s); }
        @Override public int compare(Quantity<D> a, Quantity<D> b) { return a.siValue().compareTo(b.siValue()); }
        @Override public boolean isZero(Quantity<D> s) { return s.siValue().signum() == 0; }
        @Override public boolean isPositiveStep(Quantity<D> s) { return s.siValue().signum() > 0; }
    }
}
