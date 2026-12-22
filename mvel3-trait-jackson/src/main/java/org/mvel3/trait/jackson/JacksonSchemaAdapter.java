package org.mvel3.trait.jackson;

import com.fasterxml.jackson.databind.JsonNode;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.SchemaAdapter;
import org.mvel3.trait.TypeDescriptor;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JacksonSchemaAdapter implements SchemaAdapter<JsonNode> {

    @Override
    public TypeDescriptor fromSource(JsonNode schema) {
        String name = schema.has("title") ? schema.get("title").asText() : "Root";

        Set<String> requiredFields = new HashSet<>();
        if (schema.has("required") && schema.get("required").isArray()) {
            for (JsonNode req : schema.get("required")) {
                requiredFields.add(req.asText());
            }
        }

        Map<String, PropertyDescriptor> properties = new LinkedHashMap<>();
        if (schema.has("properties")) {
            schema.get("properties").fields().forEachRemaining(entry -> {
                String propName = entry.getKey();
                JsonNode propSchema = entry.getValue();
                properties.put(propName, buildPropertyDescriptor(propName, propSchema, requiredFields.contains(propName)));
            });
        }

        return new TypeDescriptor(name, null, properties, List.of());
    }

    private PropertyDescriptor buildPropertyDescriptor(String name, JsonNode schema, boolean required) {
        String type = schema.has("type") ? schema.get("type").asText() : "object";

        if ("array".equals(type)) {
            String itemType = "Object";
            if (schema.has("items")) {
                itemType = resolveTypeName(schema.get("items"));
            }
            return new PropertyDescriptor(name, itemType, Cardinality.LIST, required, true);
        }

        String typeName = resolveTypeName(schema);
        return new PropertyDescriptor(name, typeName, Cardinality.SINGLE, required, true);
    }

    private String resolveTypeName(JsonNode schema) {
        if (schema.has("title")) return schema.get("title").asText();
        String type = schema.has("type") ? schema.get("type").asText() : "object";
        return switch (type) {
            case "string" -> "String";
            case "integer" -> "Integer";
            case "number" -> "Double";
            case "boolean" -> "Boolean";
            default -> "Object";
        };
    }
}
