package org.mvel3.units;

public record Tuple5<A, B, C, D, E>(A component1, B component2, C component3, D component4, E component5) implements Tuple {

    @Override
    public int arity() {
        return 5;
    }

    @Override
    public Object component(int index) {
        return switch (index) {
            case 0 -> component1;
            case 1 -> component2;
            case 2 -> component3;
            case 3 -> component4;
            case 4 -> component5;
            default -> throw new IndexOutOfBoundsException("Tuple5 index: " + index);
        };
    }

    public static <A, B, C, D, E> Tuple5<A, B, C, D, E> of(A a, B b, C c, D d, E e) {
        return new Tuple5<>(a, b, c, d, e);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ")";
    }
}
