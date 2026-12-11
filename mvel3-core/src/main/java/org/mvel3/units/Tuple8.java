package org.mvel3.units;

public record Tuple8<A, B, C, D, E, F, G, H>(A component1, B component2, C component3, D component4, E component5, F component6, G component7, H component8) implements Tuple {

    @Override
    public int arity() {
        return 8;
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
            case 7 -> component8;
            default -> throw new IndexOutOfBoundsException("Tuple8 index: " + index);
        };
    }

    public static <A, B, C, D, E, F, G, H> Tuple8<A, B, C, D, E, F, G, H> of(A a, B b, C c, D d, E e, F f, G g, H h) {
        return new Tuple8<>(a, b, c, d, e, f, g, h);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ", " + component6 + ", " + component7 + ", " + component8 + ")";
    }
}
