package org.mvel3.units;

import org.mvel3.collections.MvelIterable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Predicate;

public class ReifiableArrayList<T> extends ArrayList<T> implements MvelIterable<T>, Reifiable {

    private final String signatureKey;

    public ReifiableArrayList(String signatureKey) {
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    public ReifiableArrayList(String signatureKey, Collection<? extends T> c) {
        super(c);
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableArrayList<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableArrayList<>(signatureKey, c);
    }

    @Override
    public ReifiableArrayList<T> filter(Predicate<T> predicate) {
        ReifiableArrayList<T> result = new ReifiableArrayList<>(signatureKey);
        for (T t : this) {
            if (predicate.test(t)) {
                result.add(t);
            }
        }
        return result;
    }

    @Override
    public java.util.stream.Stream<T> stream() {
        return super.stream();
    }


}
