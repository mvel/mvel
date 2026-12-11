package org.mvel3.units;

import java.util.Objects;

public record Tuple3<A, B, C>(A component1, B component2, C component3, String signatureKey) implements Tuple {

    public Tuple3(A component1, B component2, C component3) {
        this(component1, component2, component3, "");
    }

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
        return new Tuple3<>(a, b, c, "");
    }

    public static <A, B, C> Tuple3<A, B, C> of(A a, B b, C c, String signatureKey) {
        return new Tuple3<>(a, b, c, signatureKey != null ? signatureKey : "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tuple3<?, ?, ?> t)) return false;
        return Objects.equals(component1, t.component1) && Objects.equals(component2, t.component2) && Objects.equals(component3, t.component3);
    }

    @Override
    public int hashCode() {
        return Objects.hash(component1, component2, component3);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ")";
    }
}
