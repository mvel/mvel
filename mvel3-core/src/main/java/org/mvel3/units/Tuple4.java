package org.mvel3.units;

import java.util.Objects;

public record Tuple4<A, B, C, D>(A component1, B component2, C component3, D component4, String signatureKey) implements Tuple {

    public Tuple4(A component1, B component2, C component3, D component4) {
        this(component1, component2, component3, component4, "");
    }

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
        return new Tuple4<>(a, b, c, d, "");
    }

    public static <A, B, C, D> Tuple4<A, B, C, D> of(A a, B b, C c, D d, String signatureKey) {
        return new Tuple4<>(a, b, c, d, signatureKey != null ? signatureKey : "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tuple4<?, ?, ?, ?> t)) return false;
        return Objects.equals(component1, t.component1) && Objects.equals(component2, t.component2) && Objects.equals(component3, t.component3) && Objects.equals(component4, t.component4);
    }

    @Override
    public int hashCode() {
        return Objects.hash(component1, component2, component3, component4);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ")";
    }
}
