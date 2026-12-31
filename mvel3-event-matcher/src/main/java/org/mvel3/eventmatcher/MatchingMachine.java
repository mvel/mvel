package org.mvel3.eventmatcher;

import org.mvel3.eventmatcher.alpha.AlphaNetwork;
import org.mvel3.eventmatcher.alpha.AlphaNode;
import org.mvel3.eventmatcher.expr.ExpressionNode;
import org.mvel3.eventmatcher.expr.RegexNode;
import org.mvel3.eventmatcher.expr.WhereClauseNode;
import org.mvel3.eventmatcher.trie.ByteTrie;
import org.mvel3.pattern.FieldPredicate;
import org.mvel3.pattern.StructuralPattern;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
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
    private final Map<String, Set<R>>             fieldToRules    = new HashMap<>();
    private       String[]                        orderedFields   = new String[0];
    private       boolean                         dirty           = false;

    private enum Subsystem { TRIE, FIELD_EVALUATOR, ALPHA_NETWORK }
    private final Map<String, EnumSet<Subsystem>>  fieldSubsystems = new HashMap<>();


    public void addPattern(R rule, StructuralPattern pattern) {
        for (FieldPredicate pred : pattern.fieldPredicates()) {
            ruleFields.computeIfAbsent(rule, k -> new HashSet<>()).add(pred.fieldPath());
            fieldToRules.computeIfAbsent(pred.fieldPath(), k -> new HashSet<>()).add(rule);
            routePredicate(rule, pred);
        }

        pattern.whereGuard().ifPresent(guard -> {
            whereNodes.add(WhereClauseNode.compile(guard.expression(), rule));
            rulesWithWhere.add(rule);
        });

        dirty = true;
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
        Subsystem sub = switch (pred.type()) {
            case EXACT, EXACT_OR, PREFIX -> Subsystem.TRIE;
            case EXPRESSION, REGEX -> Subsystem.FIELD_EVALUATOR;
            case NUMERIC_RANGE -> Subsystem.ALPHA_NETWORK;
        };
        fieldSubsystems.computeIfAbsent(pred.fieldPath(), k -> EnumSet.noneOf(Subsystem.class)).add(sub);
    }

    private void recomputeFieldOrder() {
        orderedFields = fieldToRules.entrySet().stream()
                                    .sorted(Comparator.comparingInt(e -> e.getValue().size()))
                                    .map(Map.Entry::getKey)
                                    .toArray(String[]::new);
        dirty         = false;
    }

    private Set<R> seedCandidates(String field, Object value) {
        Set<R> candidates = new HashSet<>();
        EnumSet<Subsystem> subsystems = fieldSubsystems.get(field);
        if (subsystems == null) { return candidates; }

        if (subsystems.contains(Subsystem.TRIE)) {
            trie.matchInto(field, String.valueOf(value).getBytes(StandardCharsets.UTF_8), candidates);
        }

        if (subsystems.contains(Subsystem.FIELD_EVALUATOR)) {
            List<AlphaNode<R>> evaluators = fieldEvaluators.get(field);
            if (evaluators != null) {
                for (AlphaNode<R> node : evaluators) {
                    if (node.test(value)) {
                        candidates.add(node.getRule());
                    }
                }
            }
        }

        if (subsystems.contains(Subsystem.ALPHA_NETWORK)) {
            candidates.addAll(alphaNetwork.evaluate(field, value));
        }

        return candidates;
    }

    private void narrowCandidates(String field, Object value, Set<R> candidates) {
        Set<R> requiring = fieldToRules.get(field);
        if (requiring == null) {return;}

        EnumSet<Subsystem> subsystems = fieldSubsystems.get(field);
        boolean checkTrie = subsystems.contains(Subsystem.TRIE);
        boolean checkEval = subsystems.contains(Subsystem.FIELD_EVALUATOR);
        boolean checkAlpha = subsystems.contains(Subsystem.ALPHA_NETWORK);
        byte[] bytes = checkTrie ? String.valueOf(value).getBytes(StandardCharsets.UTF_8) : null;

        candidates.removeIf(rule -> {
            if (!requiring.contains(rule)) {return false;}
            if (checkTrie && trie.containsMatch(field, bytes, rule)) {return false;}

            if (checkEval) {
                List<AlphaNode<R>> evaluators = fieldEvaluators.get(field);
                if (evaluators != null) {
                    for (AlphaNode<R> node : evaluators) {
                        if (node.getRule().equals(rule) && node.test(value)) {return false;}
                    }
                }
            }

            if (checkAlpha && alphaNetwork.containsMatch(field, value, rule)) {return false;}

            return true;
        });
    }


    public boolean hasWhereNodes() {
        return !whereNodes.isEmpty();
    }

    public Set<R> match(Map<String, Object> flatEvent) {
        return match(flatEvent, flatEvent);
    }

    public Set<R> match(Map<String, Object> flatEvent, Map<String, Object> originalEvent) {
        if (dirty) {recomputeFieldOrder();}

        Set<R> candidates = null;

        for (String field : orderedFields) {
            Object value = flatEvent.get(field);

            if (value == null) {
                Set<R> requiring = fieldToRules.get(field);
                if (requiring == null) {continue;}
                if (candidates == null) {
                    candidates = new HashSet<>(ruleFields.keySet());
                }
                candidates.removeAll(requiring);
                if (candidates.isEmpty()) {return Set.of();}
                continue;
            }

            if (candidates == null) {
                candidates = seedCandidates(field, value);
                Set<R> requiring = fieldToRules.get(field);
                if (requiring != null && requiring.size() < ruleFields.size()) {
                    for (R rule : ruleFields.keySet()) {
                        if (!requiring.contains(rule)) candidates.add(rule);
                    }
                }
                if (candidates.isEmpty()) {return Set.of();}
            } else {
                narrowCandidates(field, value, candidates);
                if (candidates.isEmpty()) {return Set.of();}
            }
        }

        if (candidates == null || candidates.isEmpty()) {return Set.of();}

        if (whereNodes.isEmpty()) {return candidates;}

        Set<R> result = new HashSet<>();
        for (R rule : candidates) {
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
