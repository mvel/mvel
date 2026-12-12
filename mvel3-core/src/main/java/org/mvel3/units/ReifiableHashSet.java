package org.mvel3.units;

import java.util.Collection;
import java.util.HashSet;

public class ReifiableHashSet<T> extends HashSet<T> implements Reifiable {

    private final String signatureKey;

    public ReifiableHashSet(String signatureKey) {
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    public ReifiableHashSet(String signatureKey, Collection<? extends T> c) {
        super(c);
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableHashSet<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableHashSet<>(signatureKey, c);
    }
}
