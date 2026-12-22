package org.mvel3.trait.jsonp;

import jakarta.json.JsonArray;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import org.mvel3.trait.DataAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class JsonPDataAccessor implements DataAccessor {

    @Override
    public Object get(Object target, String property) {
        JsonObject obj = (JsonObject) target;
        if (!obj.containsKey(property)) return null;
        JsonValue value = obj.get(property);
        if (value.getValueType() == JsonValue.ValueType.NULL) return null;
        if (value.getValueType() == JsonValue.ValueType.ARRAY) {
            JsonArray array = (JsonArray) value;
            List<Object> elements = new ArrayList<>(array.size());
            for (JsonValue element : array) {
                elements.add(unwrap(element));
            }
            return elements;
        }
        return unwrap(value);
    }

    @Override
    public void set(Object target, String property, Object value) {
        throw new UnsupportedOperationException(
            "JsonObject is immutable. JSON-P DataAccessor is read-only.");
    }

    @Override
    public boolean has(Object target, String property) {
        return ((JsonObject) target).containsKey(property);
    }

    @Override
    public Set<String> propertyNames(Object target) {
        return ((JsonObject) target).keySet();
    }

    public static Object unwrap(JsonValue value) {
        if (value == null) {return null;}
        return switch (value.getValueType()) {
            case STRING -> ((JsonString) value).getString();
            case NUMBER -> {
                JsonNumber num = (JsonNumber) value;
                if (num.isIntegral()) {
                    long l = num.longValue();
                    if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                        yield num.intValue();
                    }
                    yield l;
                }
                yield num.doubleValue();
            }
            case TRUE -> Boolean.TRUE;
            case FALSE -> Boolean.FALSE;
            case NULL -> null;
            case OBJECT, ARRAY -> value;
        };
    }
}
