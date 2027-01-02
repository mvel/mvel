package org.mvel3.eventmatcher.alpha;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AlphaNetwork<R> {

    private final Map<String, List<AlphaNode<R>>> fieldNodes = new HashMap<>();

    public void addNode(String fieldPath, AlphaNode<R> node, R rule) {
        fieldNodes.computeIfAbsent(fieldPath, k -> new ArrayList<>()).add(node);
    }

    public void evaluateInto(String fieldPath, Object value, BitSet target) {
        List<AlphaNode<R>> nodes = fieldNodes.get(fieldPath);
        if (nodes == null) {return;}
        for (AlphaNode<R> node : nodes) {
            if (node.test(value)) {
                target.set(node.getRuleIndex());
            }
        }
    }

    public boolean containsMatch(String fieldPath, Object value, int ruleIndex) {
        List<AlphaNode<R>> nodes = fieldNodes.get(fieldPath);
        if (nodes == null) {return false;}

        for (AlphaNode<R> node : nodes) {
            if (node.getRuleIndex() == ruleIndex && node.test(value)) {return true;}
        }
        return false;
    }

    public boolean isEmpty() {
        return fieldNodes.isEmpty();
    }
}
