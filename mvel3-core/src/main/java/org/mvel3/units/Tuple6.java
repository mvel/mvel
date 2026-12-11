package org.mvel3.units;

import java.util.Objects;

public record Tuple6<A, B, C, D, E, F>(A component1, B component2, C component3, D component4, E component5, F component6, String signatureKey) implements Tuple {

    public Tuple6(A component1, B component2, C component3, D component4, E component5, F component6) {
        this(component1, component2, component3, component4, component5, component6, "");
    }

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
        return new Tuple6<>(a, b, c, d, e, f, "");
    }

    public static <A, B, C, D, E, F> Tuple6<A, B, C, D, E, F> of(A a, B b, C c, D d, E e, F f, String signatureKey) {
        return new Tuple6<>(a, b, c, d, e, f, signatureKey != null ? signatureKey : "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tuple6<?, ?, ?, ?, ?, ?> t)) return false;
        return Objects.equals(component1, t.component1) && Objects.equals(component2, t.component2) && Objects.equals(component3, t.component3) && Objects.equals(component4, t.component4) && Objects.equals(component5, t.component5) && Objects.equals(component6, t.component6);
    }

    @Override
    public int hashCode() {
        return Objects.hash(component1, component2, component3, component4, component5, component6);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ", " + component6 + ")";
    }
}
