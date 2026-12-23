package org.mvel3.trait;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class JsonSchemaLoader {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static MetaModel load(Path path) {
        if (!Files.exists(path)) {
            throw new IllegalArgumentException("Schema file not found: " + path);
        }
        try {
            JsonNode root = MAPPER.readTree(path.toFile());
            return buildMetaModel(root);
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to read schema: " + path, e);
        }
    }

    private static MetaModel buildMetaModel(JsonNode root) {
        MetaModel mm = new MetaModel();
        JsonNode types = root.get("types");
        if (types == null || !types.isObject()) {
            return mm;
        }

        Iterator<Map.Entry<String, JsonNode>> it = types.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> entry = it.next();
            String typeName = entry.getKey();
            JsonNode typeDef = entry.getValue();
            mm.register(buildTypeDescriptor(typeName, typeDef));
        }
        return mm;
    }

    private static TypeDescriptor buildTypeDescriptor(String typeName, JsonNode typeDef) {
        Map<String, PropertyDescriptor> properties = new LinkedHashMap<>();

        JsonNode propsNode = typeDef.get("properties");
        if (propsNode != null && propsNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = propsNode.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> entry = it.next();
                String propName = entry.getKey();
                String propType = entry.getValue().get("type").asText();
                properties.put(propName, new PropertyDescriptor(
                        propName, propType, Cardinality.SINGLE, false, true));
            }
        }

        JsonNode edgesNode = typeDef.get("edges");
        if (edgesNode != null && edgesNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = edgesNode.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> entry = it.next();
                String edgeName = entry.getKey();
                JsonNode edgeDef = entry.getValue();
                String targetType = edgeDef.get("target").asText();
                Cardinality cardinality = Cardinality.LIST;
                JsonNode cardNode = edgeDef.get("cardinality");
                if (cardNode != null) {
                    cardinality = Cardinality.valueOf(cardNode.asText());
                }
                properties.put(edgeName, new PropertyDescriptor(
                        edgeName, targetType, cardinality, false, false));
            }
        }

        List<String> supertypes = new ArrayList<>();
        JsonNode superNode = typeDef.get("supertypes");
        if (superNode != null && superNode.isArray()) {
            for (JsonNode s : superNode) {
                supertypes.add(s.asText());
            }
        }

        return new TypeDescriptor(typeName, null, properties, supertypes);
    }
}
