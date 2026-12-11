package org.mvel3.units;

public record Tuple3<A, B, C>(A component1, B component2, C component3) implements Tuple {

    @Override
    public int arity() {
        return 3;
    }

    @Override
    public Object component(int index) {
        return switch (index) {
            case 0 -> component1;
            case 1 -> component2;
            case 2 -> component3;
            default -> throw new IndexOutOfBoundsException("Tuple3 index: " + index);
        };
    }

    public static <A, B, C> Tuple3<A, B, C> of(A a, B b, C c) {
        return new Tuple3<>(a, b, c);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ")";
    }
}
