package org.mvel3.units;

import java.util.Objects;

public record Tuple7<A, B, C, D, E, F, G>(A component1, B component2, C component3, D component4, E component5, F component6, G component7, String signatureKey) implements Tuple {

    public Tuple7(A component1, B component2, C component3, D component4, E component5, F component6, G component7) {
        this(component1, component2, component3, component4, component5, component6, component7, "");
    }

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
        return new Tuple7<>(a, b, c, d, e, f, g, "");
    }

    public static <A, B, C, D, E, F, G> Tuple7<A, B, C, D, E, F, G> of(A a, B b, C c, D d, E e, F f, G g, String signatureKey) {
        return new Tuple7<>(a, b, c, d, e, f, g, signatureKey != null ? signatureKey : "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tuple7<?, ?, ?, ?, ?, ?, ?> t)) return false;
        return Objects.equals(component1, t.component1) && Objects.equals(component2, t.component2) && Objects.equals(component3, t.component3) && Objects.equals(component4, t.component4) && Objects.equals(component5, t.component5) && Objects.equals(component6, t.component6) && Objects.equals(component7, t.component7);
    }

    @Override
    public int hashCode() {
        return Objects.hash(component1, component2, component3, component4, component5, component6, component7);
    }

    @Override
    public String toString() {
        return "(" + component1 + ", " + component2 + ", " + component3 + ", " + component4 + ", " + component5 + ", " + component6 + ", " + component7 + ")";
    }
}
