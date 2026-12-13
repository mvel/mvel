package org.mvel3.units;

import java.util.HashMap;
import java.util.Map;

public final class TupleTypeRegistry {

    private final Map<String, String> keys = new HashMap<>();
    private final Map<String, ReifiedType> reifiedTypes = new HashMap<>();


    public static String buildKey(Class<?>... componentTypes) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < componentTypes.length; i++) {
            if (i > 0) {sb.append(", ");}
            sb.append(componentTypes[i].getSimpleName());
        }
        sb.append(")");
        return sb.toString();
    }

    public String resolve(Class<?>... componentTypes) {
        String key = buildKey(componentTypes);
        return keys.computeIfAbsent(key, k -> k);
    }

    public String resolve(String signatureKey) {
        return keys.computeIfAbsent(signatureKey, k -> k);
    }

    public ReifiedType reify(String signatureKey, ClassLoader cl) {
        return reifiedTypes.computeIfAbsent(resolve(signatureKey), k -> ReifiedType.parse(k, cl));
    }
}
