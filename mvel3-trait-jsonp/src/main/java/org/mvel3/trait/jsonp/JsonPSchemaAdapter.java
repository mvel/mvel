package org.mvel3.trait.jsonp;

import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.SchemaAdapter;
import org.mvel3.trait.TypeDescriptor;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JsonPSchemaAdapter implements SchemaAdapter<JsonObject> {

    @Override
    public TypeDescriptor fromSource(JsonObject schema) {
        String name = schema.containsKey("title") ? schema.getString("title") : "Root";

        Set<String> requiredFields = new HashSet<>();
        if (schema.containsKey("required")) {
            JsonArray req = schema.getJsonArray("required");
            for (JsonValue v : req) {
                requiredFields.add(((JsonString) v).getString());
            }
        }

        Map<String, PropertyDescriptor> properties = new LinkedHashMap<>();
        if (schema.containsKey("properties")) {
            JsonObject props = schema.getJsonObject("properties");
            for (String propName : props.keySet()) {
                JsonObject propSchema = props.getJsonObject(propName);
                properties.put(propName, buildPropertyDescriptor(propName, propSchema, requiredFields.contains(propName), schema));
            }
        }

        return new TypeDescriptor(name, null, properties, List.of());
    }

    private PropertyDescriptor buildPropertyDescriptor(String name, JsonObject schema, boolean required, JsonObject rootSchema) {
        String refTypeName = null;
        if (schema.containsKey("$ref")) {
            String ref = schema.getString("$ref");
            refTypeName = ref.substring(ref.lastIndexOf('/') + 1);
            JsonObject resolved = resolveRef(ref, rootSchema);
            if (resolved != null) {
                schema = resolved;
            }
        }

        String type = schema.containsKey("type") ? schema.getString("type") : "object";

        if ("array".equals(type)) {
            String itemType = "Object";
            if (schema.containsKey("items")) {
                JsonObject items = schema.getJsonObject("items");
                if (items.containsKey("$ref")) {
                    String     ref         = items.getString("$ref");
                    String     itemRefName = ref.substring(ref.lastIndexOf('/') + 1);
                    JsonObject resolved    = resolveRef(ref, rootSchema);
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

    private String resolveTypeName(JsonObject schema) {
        if (schema.containsKey("title")) return schema.getString("title");
        String type = schema.containsKey("type") ? schema.getString("type") : "object";
        return switch (type) {
            case "string" -> "String";
            case "integer" -> "Integer";
            case "number" -> "Double";
            case "boolean" -> "Boolean";
            default -> "Object";
        };
    }

    private JsonObject resolveRef(String ref, JsonObject rootSchema) {
        if (!ref.startsWith("#/")) {return null;}
        String[]   segments = ref.substring(2).split("/");
        JsonObject current  = rootSchema;
        for (int i = 0; i < segments.length; i++) {
            if (current == null || !current.containsKey(segments[i])) {return null;}
            if (i < segments.length - 1) {
                current = current.getJsonObject(segments[i]);
            } else {
                return current.getJsonObject(segments[i]);
            }
        }
        return null;
    }

}
