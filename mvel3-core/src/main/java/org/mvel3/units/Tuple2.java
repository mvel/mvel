package org.mvel3.units;

public record Tuple2<A, B>(A component1, B component2) implements Tuple {

    @Override
    public int arity() {
        return 2;
    }

    @Override
    public Object component(int index) {
        return switch (index) {
            case 0 -> component1;
            case 1 -> component2;
            default -> throw new IndexOutOfBoundsException("Tuple2 index: " + index);
        };
    }

    public static <A, B> Tuple2<A, B> of(A a, B b) {
        return new Tuple2<>(a, b);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ")";
    }
}
