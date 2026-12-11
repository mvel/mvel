package org.mvel3.units;

import java.util.Objects;

public record Tuple2<A, B>(A component1, B component2, String signatureKey) implements Tuple {

    public Tuple2(A component1, B component2) {
        this(component1, component2, "");
    }

    @Override
    public int arity() {
        return 2;
    }

    @Override
    public Object component(int index) {
        return switch (index) {
            case 0 -> component1;
            case 1 -> component2;
            default -> throw new IndexOutOfBoundsException("Tuple2 index: " + index);
        };
    }

    public static <A, B> Tuple2<A, B> of(A a, B b) {
        return new Tuple2<>(a, b, "");
    }

    public static <A, B> Tuple2<A, B> of(A a, B b, String signatureKey) {
        return new Tuple2<>(a, b, signatureKey != null ? signatureKey : "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tuple2<?, ?> t)) return false;
        return Objects.equals(component1, t.component1) && Objects.equals(component2, t.component2);
    }

    @Override
    public int hashCode() {
        return Objects.hash(component1, component2);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ")";
    }
}
