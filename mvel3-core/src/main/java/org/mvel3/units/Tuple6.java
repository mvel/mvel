package org.mvel3.units;

public record Tuple6<A, B, C, D, E, F>(A component1, B component2, C component3, D component4, E component5, F component6) implements Tuple {

    @Override
    public int arity() {
        return 6;
    }

    @Override
    public Object component(int index) {
        return switch (index) {
            case 0 -> component1;
            case 1 -> component2;
            case 2 -> component3;
            case 3 -> component4;
            case 4 -> component5;
            case 5 -> component6;
            default -> throw new IndexOutOfBoundsException("Tuple6 index: " + index);
        };
    }

    public static <A, B, C, D, E, F> Tuple6<A, B, C, D, E, F> of(A a, B b, C c, D d, E e, F f) {
        return new Tuple6<>(a, b, c, d, e, f);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ", " + component6 + ")";
    }
}
