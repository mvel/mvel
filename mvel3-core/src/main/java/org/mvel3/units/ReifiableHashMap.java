package org.mvel3.units;

import java.util.HashMap;
import java.util.Map;

public class ReifiableHashMap<K, V> extends HashMap<K, V> implements Reifiable {

    private final String signatureKey;

    public ReifiableHashMap(String signatureKey) {
        this.signatureKey = signatureKey;
    }

    public ReifiableHashMap(String signatureKey, Map<? extends K, ? extends V> m) {
        super(m);
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <K, V> ReifiableHashMap<K, V> of(String signatureKey, Map<? extends K, ? extends V> m) {
        return new ReifiableHashMap<>(signatureKey, m);
    }
}
