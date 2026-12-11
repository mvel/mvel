package org.mvel3.units;

public record Tuple7<A, B, C, D, E, F, G>(A component1, B component2, C component3, D component4, E component5, F component6, G component7) implements Tuple {

    @Override
    public int arity() {
        return 7;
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
            case 6 -> component7;
            default -> throw new IndexOutOfBoundsException("Tuple7 index: " + index);
        };
    }

    public static <A, B, C, D, E, F, G> Tuple7<A, B, C, D, E, F, G> of(A a, B b, C c, D d, E e, F f, G g) {
        return new Tuple7<>(a, b, c, d, e, f, g);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ", " + component6 + ", " + component7 + ")";
    }
}
