package org.mvel3.units;

import java.util.Objects;

public record Tuple5<A, B, C, D, E>(A component1, B component2, C component3, D component4, E component5, String signatureKey) implements Tuple {

    public Tuple5(A component1, B component2, C component3, D component4, E component5) {
        this(component1, component2, component3, component4, component5, "");
    }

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
        return new Tuple5<>(a, b, c, d, e, "");
    }

    public static <A, B, C, D, E> Tuple5<A, B, C, D, E> of(A a, B b, C c, D d, E e, String signatureKey) {
        return new Tuple5<>(a, b, c, d, e, signatureKey != null ? signatureKey : "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tuple5<?, ?, ?, ?, ?> t)) return false;
        return Objects.equals(component1, t.component1) && Objects.equals(component2, t.component2) && Objects.equals(component3, t.component3) && Objects.equals(component4, t.component4) && Objects.equals(component5, t.component5);
    }

    @Override
    public int hashCode() {
        return Objects.hash(component1, component2, component3, component4, component5);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ")";
    }
}
