package org.mvel3.units;

public record Tuple4<A, B, C, D>(A component1, B component2, C component3, D component4) implements Tuple {

    @Override
    public int arity() {
        return 4;
    }

    @Override
    public Object component(int index) {
        return switch (index) {
            case 0 -> component1;
            case 1 -> component2;
            case 2 -> component3;
            case 3 -> component4;
            default -> throw new IndexOutOfBoundsException("Tuple4 index: " + index);
        };
    }

    public static <A, B, C, D> Tuple4<A, B, C, D> of(A a, B b, C c, D d) {
        return new Tuple4<>(a, b, c, d);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ")";
    }
}
