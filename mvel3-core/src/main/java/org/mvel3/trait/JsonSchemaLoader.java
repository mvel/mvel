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
        MetaModel mm    = new MetaModel();
        JsonNode  types = root.get("types");
        if (types == null || !types.isObject()) {
            return mm;
        }

        Map<String, JsonNode>                 typeMap = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> it      = types.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> entry = it.next();
            typeMap.put(entry.getKey(), entry.getValue());
        }

        List<String> sorted = topologicalSort(typeMap);
        for (String typeName : sorted) {
            mm.register(buildTypeDescriptor(typeName, typeMap.get(typeName)));
        }
        return mm;
    }

    private static List<String> topologicalSort(Map<String, JsonNode> typeMap) {
        List<String>          sorted  = new ArrayList<>();
        java.util.Set<String> visited = new java.util.HashSet<>();
        for (String typeName : typeMap.keySet()) {
            visit(typeName, typeMap, visited, sorted);
        }
        return sorted;
    }

    private static void visit(String typeName, Map<String, JsonNode> typeMap,
                              java.util.Set<String> visited, List<String> sorted) {
        if (visited.contains(typeName)) {return;}
        visited.add(typeName);
        JsonNode typeDef = typeMap.get(typeName);
        if (typeDef != null) {
            JsonNode superNode = typeDef.get("supertypes");
            if (superNode != null && superNode.isArray()) {
                for (JsonNode s : superNode) {
                    visit(s.asText(), typeMap, visited, sorted);
                }
            }
        }
        sorted.add(typeName);
    }


    private static TypeDescriptor buildTypeDescriptor(String typeName, JsonNode typeDef) {
        Map<String, PropertyDescriptor> properties = new LinkedHashMap<>();

        JsonNode propsNode = typeDef.get("properties");
        if (propsNode != null && propsNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = propsNode.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> entry    = it.next();
                String                      propName = entry.getKey();
                JsonNode                    typeNode = entry.getValue().get("type");
                if (typeNode == null) {
                    throw new IllegalArgumentException(
                            "Property '" + propName + "' in type '" + typeName + "' is missing required field 'type'");
                }
                String propType = typeNode.asText();
                properties.put(propName, new PropertyDescriptor(
                        propName, propType, Cardinality.SINGLE, false, true));
            }
        }

        JsonNode edgesNode = typeDef.get("edges");
        if (edgesNode != null && edgesNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = edgesNode.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> entry      = it.next();
                String                      edgeName   = entry.getKey();
                JsonNode                    edgeDef    = entry.getValue();
                JsonNode                    targetNode = edgeDef.get("target");
                if (targetNode == null) {
                    throw new IllegalArgumentException(
                            "Edge '" + edgeName + "' in type '" + typeName + "' is missing required field 'target'");
                }
                String      targetType  = targetNode.asText();
                Cardinality cardinality = Cardinality.LIST;
                JsonNode    cardNode    = edgeDef.get("cardinality");
                if (cardNode != null) {
                    cardinality = Cardinality.valueOf(cardNode.asText());
                }
                properties.put(edgeName, new PropertyDescriptor(
                        edgeName, targetType, cardinality, false, false));
            }
        }

        List<String> supertypes = new ArrayList<>();
        JsonNode     superNode  = typeDef.get("supertypes");
        if (superNode != null && superNode.isArray()) {
            for (JsonNode s : superNode) {
                supertypes.add(s.asText());
            }
        }

        return new TypeDescriptor(typeName, null, properties, supertypes);
    }
}
