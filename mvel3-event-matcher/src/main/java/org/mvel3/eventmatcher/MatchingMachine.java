package org.mvel3.eventmatcher;

import org.mvel3.eventmatcher.alpha.AlphaNetwork;
import org.mvel3.eventmatcher.alpha.AlphaNode;
import org.mvel3.eventmatcher.expr.ExpressionNode;
import org.mvel3.eventmatcher.expr.WhereClauseNode;
import org.mvel3.eventmatcher.trie.ByteTrie;
import org.mvel3.pattern.FieldPredicate;
import org.mvel3.pattern.StructuralPattern;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MatchingMachine<R> {

    private final ByteTrie<R> trie = new ByteTrie<>();
    private final AlphaNetwork<R> alphaNetwork = new AlphaNetwork<>();
    private final Map<String, List<ExpressionNode<R>>> exprNodes = new HashMap<>();
    private final List<WhereClauseNode<R>> whereNodes = new ArrayList<>();
    private final Set<R> rulesWithWhere = new HashSet<>();
    private final Map<R, Set<String>> ruleFields = new HashMap<>();
    private final Map<R, Integer> ruleFieldCount = new HashMap<>();

    public void addPattern(R rule, StructuralPattern pattern) {
        int fieldCount = pattern.fieldPredicates().size();
        ruleFieldCount.put(rule, fieldCount);

        for (FieldPredicate pred : pattern.fieldPredicates()) {
            ruleFields.computeIfAbsent(rule, k -> new HashSet<>()).add(pred.fieldPath());
            routePredicate(rule, pred);
        }

        pattern.whereGuard().ifPresent(guard -> {
            whereNodes.add(WhereClauseNode.compile(guard.expression(), rule));
            rulesWithWhere.add(rule);
        });
    }

    private void routePredicate(R rule, FieldPredicate pred) {
        switch (pred.type()) {
            case EXACT -> trie.addExact(pred.fieldPath(), (String) pred.value(), rule);
            case EXACT_OR -> {
                @SuppressWarnings("unchecked")
                List<String> values = (List<String>) pred.value();
                for (String v : values) {
                    trie.addExact(pred.fieldPath(), v, rule);
                }
            }
            case PREFIX -> trie.addPrefix(pred.fieldPath(), (String) pred.value(), rule);
            case EXPRESSION -> {
                ExpressionNode<R> node = ExpressionNode.compile((String) pred.value(), rule);
                exprNodes.computeIfAbsent(pred.fieldPath(), k -> new ArrayList<>()).add(node);
            }
            case REGEX -> {
                String regexExpr = "value.matches(\"" + pred.value() + "\")";
                ExpressionNode<R> node = ExpressionNode.compile(regexExpr, rule);
                exprNodes.computeIfAbsent(pred.fieldPath(), k -> new ArrayList<>()).add(node);
            }
            case NUMERIC_RANGE -> {
                AlphaNode<R> node = ExpressionNode.compile((String) pred.value(), rule);
                alphaNetwork.addNode(pred.fieldPath(), node, rule);
            }
        }
    }

    public Set<R> match(Map<String, Object> flatEvent) {
        return match(flatEvent, flatEvent);
    }

    public Set<R> match(Map<String, Object> flatEvent, Map<String, Object> originalEvent) {
        Map<R, Integer> matchCounts = new HashMap<>();

        for (Map.Entry<String, Object> entry : flatEvent.entrySet()) {
            String fieldPath = entry.getKey();
            Object value = entry.getValue();

            Set<R> trieMatches = trie.match(fieldPath, String.valueOf(value));
            for (R rule : trieMatches) {
                matchCounts.merge(rule, 1, Integer::sum);
            }

            List<ExpressionNode<R>> fieldExprs = exprNodes.get(fieldPath);
            if (fieldExprs != null) {
                for (ExpressionNode<R> node : fieldExprs) {
                    Set<R> exprMatches = node.evaluate(value);
                    for (R rule : exprMatches) {
                        matchCounts.merge(rule, 1, Integer::sum);
                    }
                }
            }

            Set<R> alphaMatches = alphaNetwork.evaluate(fieldPath, value);
            for (R rule : alphaMatches) {
                matchCounts.merge(rule, 1, Integer::sum);
            }
        }

        Set<R> survivors = new HashSet<>();
        for (Map.Entry<R, Integer> entry : matchCounts.entrySet()) {
            R rule = entry.getKey();
            int matched = entry.getValue();
            Integer required = ruleFieldCount.get(rule);
            if (required != null && matched >= required) {
                survivors.add(rule);
            }
        }

        if (whereNodes.isEmpty()) return survivors;

        Set<R> result = new HashSet<>();
        for (R rule : survivors) {
            if (!rulesWithWhere.contains(rule)) {
                result.add(rule);
                continue;
            }
            for (WhereClauseNode<R> whereNode : whereNodes) {
                Set<R> whereResult = whereNode.evaluate(originalEvent);
                if (whereResult.contains(rule)) {
                    result.add(rule);
                    break;
                }
            }
        }

        return result;
    }
}
