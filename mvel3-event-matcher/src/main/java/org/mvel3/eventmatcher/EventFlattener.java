package org.mvel3.eventmatcher;

import java.util.LinkedHashMap;
import java.util.Map;

public class EventFlattener {

    @SuppressWarnings("unchecked")
    public static Map<String, Object> flatten(Map<String, Object> nested) {
        Map<String, Object> result = new LinkedHashMap<>();
        flattenRecursive("", nested, result);
        return result;
    }

    @SuppressWarnings("unchecked")
    public static void flattenInto(Map<String, Object> nested, Map<String, Object> result) {
        result.clear();
        flattenRecursive("", nested, result);
    }

    @SuppressWarnings("unchecked")
    private static void flattenRecursive(String prefix, Map<String, Object> map, Map<String, Object> result) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map) {
                flattenRecursive(key, (Map<String, Object>) value, result);
            } else {
                result.put(key, value);
            }
        }
    }
}
