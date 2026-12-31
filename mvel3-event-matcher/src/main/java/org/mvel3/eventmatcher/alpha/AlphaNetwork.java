package org.mvel3.eventmatcher.alpha;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AlphaNetwork<R> {

    private final Map<String, List<AlphaNode<R>>> fieldNodes = new HashMap<>();

    public void addNode(String fieldPath, AlphaNode<R> node, R rule) {
        fieldNodes.computeIfAbsent(fieldPath, k -> new ArrayList<>()).add(node);
    }

    public Set<R> evaluate(String fieldPath, Object value) {
        List<AlphaNode<R>> nodes = fieldNodes.get(fieldPath);
        if (nodes == null) return Set.of();

        Set<R> result = new HashSet<>();
        for (AlphaNode<R> node : nodes) {
            result.addAll(node.evaluate(value));
        }
        return result;
    }

    public boolean containsMatch(String fieldPath, Object value, R rule) {
        List<AlphaNode<R>> nodes = fieldNodes.get(fieldPath);
        if (nodes == null) {return false;}

        for (AlphaNode<R> node : nodes) {
            if (node.getRule().equals(rule) && node.test(value)) {return true;}
        }
        return false;
    }


    public boolean isEmpty() {
        return fieldNodes.isEmpty();
    }

}
