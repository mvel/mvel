package org.mvel3.eventmatcher;

import org.mvel3.eventmatcher.alpha.AlphaNetwork;
import org.mvel3.eventmatcher.alpha.AlphaNode;
import org.mvel3.eventmatcher.expr.ExpressionNode;
import org.mvel3.eventmatcher.expr.RegexNode;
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

    private final ByteTrie<R>                     trie            = new ByteTrie<>();
    private final AlphaNetwork<R>                 alphaNetwork    = new AlphaNetwork<>();
    private final Map<String, List<AlphaNode<R>>> fieldEvaluators = new HashMap<>();
    private final List<WhereClauseNode<R>>        whereNodes      = new ArrayList<>();
    private final Set<R>                          rulesWithWhere  = new HashSet<>();
    private final Map<R, Set<String>>             ruleFields      = new HashMap<>();

    public void addPattern(R rule, StructuralPattern pattern) {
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
                fieldEvaluators.computeIfAbsent(pred.fieldPath(), k -> new ArrayList<>()).add(node);
            }
            case REGEX -> {
                RegexNode<R> node = new RegexNode<>((String) pred.value(), rule);
                fieldEvaluators.computeIfAbsent(pred.fieldPath(), k -> new ArrayList<>()).add(node);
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
        Map<R, Set<String>> matchedFields = new HashMap<>();

        for (Map.Entry<String, Object> entry : flatEvent.entrySet()) {
            String fieldPath = entry.getKey();
            Object value     = entry.getValue();

            Set<R> trieMatches = trie.match(fieldPath, String.valueOf(value));
            for (R rule : trieMatches) {
                matchedFields.computeIfAbsent(rule, k -> new HashSet<>()).add(fieldPath);
            }

            List<AlphaNode<R>> evaluators = fieldEvaluators.get(fieldPath);
            if (evaluators != null) {
                for (AlphaNode<R> node : evaluators) {
                    Set<R> evalMatches = node.evaluate(value);
                    for (R rule : evalMatches) {
                        matchedFields.computeIfAbsent(rule, k -> new HashSet<>()).add(fieldPath);
                    }
                }
            }

            Set<R> alphaMatches = alphaNetwork.evaluate(fieldPath, value);
            for (R rule : alphaMatches) {
                matchedFields.computeIfAbsent(rule, k -> new HashSet<>()).add(fieldPath);
            }
        }

        Set<R> survivors = new HashSet<>();
        for (Map.Entry<R, Set<String>> entry : matchedFields.entrySet()) {
            R           rule     = entry.getKey();
            Set<String> matched  = entry.getValue();
            Set<String> required = ruleFields.get(rule);
            if (required != null && matched.containsAll(required)) {
                survivors.add(rule);
            }
        }

        if (whereNodes.isEmpty()) {return survivors;}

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
