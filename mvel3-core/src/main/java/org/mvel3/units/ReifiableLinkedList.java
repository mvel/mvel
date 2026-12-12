package org.mvel3.units;

import java.util.Collection;
import java.util.LinkedList;

public class ReifiableLinkedList<T> extends LinkedList<T> implements Reifiable {

    private final String signatureKey;

    public ReifiableLinkedList(String signatureKey) {
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    public ReifiableLinkedList(String signatureKey, Collection<? extends T> c) {
        super(c);
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableLinkedList<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableLinkedList<>(signatureKey, c);
    }
}
