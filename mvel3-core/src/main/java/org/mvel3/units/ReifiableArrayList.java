package org.mvel3.units;

import java.util.ArrayList;
import java.util.Collection;

public class ReifiableArrayList<T> extends ArrayList<T> implements Reifiable {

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
}
