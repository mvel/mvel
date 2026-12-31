package org.mvel3.eventmatcher.alpha;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AlphaNetwork<R> {

    private final Map<String, List<AlphaNode<R>>> fieldNodes = new HashMap<>();
    private final Map<R, Set<String>> ruleFields = new HashMap<>();

    public void addNode(String fieldPath, AlphaNode<R> node, R rule) {
        fieldNodes.computeIfAbsent(fieldPath, k -> new ArrayList<>()).add(node);
        ruleFields.computeIfAbsent(rule, k -> new HashSet<>()).add(fieldPath);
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


    public Set<R> evaluateAll(Map<String, Object> fieldValues) {
        Map<R, Integer> matchCounts = new HashMap<>();

        for (Map.Entry<String, Object> entry : fieldValues.entrySet()) {
            Set<R> fieldMatches = evaluate(entry.getKey(), entry.getValue());
            for (R rule : fieldMatches) {
                matchCounts.merge(rule, 1, Integer::sum);
            }
        }

        Set<R> result = new HashSet<>();
        for (Map.Entry<R, Integer> entry : matchCounts.entrySet()) {
            R rule = entry.getKey();
            int matched = entry.getValue();
            Set<String> required = ruleFields.get(rule);
            if (required != null && matched >= required.size()) {
                result.add(rule);
            }
        }

        return result;
    }

    public boolean isEmpty() {
        return fieldNodes.isEmpty();
    }

    public Set<String> getFieldsForRule(R rule) {
        return ruleFields.getOrDefault(rule, Set.of());
    }
}
