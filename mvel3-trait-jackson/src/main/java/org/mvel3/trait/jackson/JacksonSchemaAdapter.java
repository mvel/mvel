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
                String   propName   = entry.getKey();
                JsonNode propSchema = entry.getValue();
                properties.put(propName, buildPropertyDescriptor(propName, propSchema, requiredFields.contains(propName), schema));
            });
        }

        return new TypeDescriptor(name, null, properties, List.of());
    }

    private PropertyDescriptor buildPropertyDescriptor(String name, JsonNode schema, boolean required, JsonNode rootSchema) {
        String refTypeName = null;
        if (schema.has("$ref")) {
            String ref = schema.get("$ref").asText();
            refTypeName = ref.substring(ref.lastIndexOf('/') + 1);
            JsonNode resolved = resolveRef(ref, rootSchema);
            if (resolved != null) {
                schema = resolved;
            }
        }

        String type = schema.has("type") ? schema.get("type").asText() : "object";

        if ("array".equals(type)) {
            String itemType = "Object";
            if (schema.has("items")) {
                JsonNode items = schema.get("items");
                if (items.has("$ref")) {
                    String   ref         = items.get("$ref").asText();
                    String   itemRefName = ref.substring(ref.lastIndexOf('/') + 1);
                    JsonNode resolved    = resolveRef(ref, rootSchema);
                    if (resolved != null) {
                        items = resolved;
                    }
                    itemType = resolveTypeName(items);
                    if ("Object".equals(itemType)) {
                        itemType = itemRefName;
                    }
                } else {
                    itemType = resolveTypeName(items);
                }
            }
            return new PropertyDescriptor(name, itemType, Cardinality.LIST, required, true);
        }

        String typeName = resolveTypeName(schema);
        if ("Object".equals(typeName) && refTypeName != null) {
            typeName = refTypeName;
        }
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

    private JsonNode resolveRef(String ref, JsonNode rootSchema) {
        if (!ref.startsWith("#/")) {return null;}
        String[] segments = ref.substring(2).split("/");
        JsonNode current  = rootSchema;
        for (String segment : segments) {
            if (current == null || !current.has(segment)) {return null;}
            current = current.get(segment);
        }
        return current;
    }

}
