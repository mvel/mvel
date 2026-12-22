package org.mvel3.trait.jackson;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.mvel3.trait.DataAccessor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class JacksonDataAccessor implements DataAccessor {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public Object get(Object target, String property) {
        JsonNode node = ((ObjectNode) target).get(property);
        if (node == null || node.isNull()) return null;
        if (node.isArray()) {
            List<Object> elements = new ArrayList<>(node.size());
            for (JsonNode element : node) {
                elements.add(unwrap(element));
            }
            return elements;
        }
        return unwrap(node);
    }

    @Override
    public void set(Object target, String property, Object value) {
        ((ObjectNode) target).set(property, MAPPER.valueToTree(value));
    }

    @Override
    public boolean has(Object target, String property) {
        return ((ObjectNode) target).has(property);
    }

    @Override
    public Set<String> propertyNames(Object target) {
        Set<String> names = new LinkedHashSet<>();
        ((ObjectNode) target).fieldNames().forEachRemaining(names::add);
        return names;
    }

    public static Object unwrap(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (node.isTextual()) return node.asText();
        if (node.isInt()) return node.asInt();
        if (node.isLong()) return node.asLong();
        if (node.isDouble() || node.isFloat()) return node.asDouble();
        if (node.isBoolean()) return node.asBoolean();
        return node;
    }
}
