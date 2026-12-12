package org.mvel3.units;

import java.util.Collection;
import java.util.TreeSet;

public class ReifiableTreeSet<T> extends TreeSet<T> implements Reifiable {

    private final String signatureKey;

    public ReifiableTreeSet(String signatureKey) {
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    public ReifiableTreeSet(String signatureKey, Collection<? extends T> c) {
        super(c);
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableTreeSet<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableTreeSet<>(signatureKey, c);
    }
}
