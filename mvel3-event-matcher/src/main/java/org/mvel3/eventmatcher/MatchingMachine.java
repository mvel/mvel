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
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MatchingMachine<R> {

    private final ByteTrie                        trie            = new ByteTrie();
    private final AlphaNetwork<R>                 alphaNetwork    = new AlphaNetwork<>();
    private final Map<String, List<AlphaNode<R>>> fieldEvaluators = new HashMap<>();
    private final List<WhereClauseNode<R>>        whereNodes      = new ArrayList<>();
    private final BitSet                          rulesWithWhere  = new BitSet();
    private final Map<R, Integer>                 ruleIndex       = new HashMap<>();
    private final List<R>                         indexToRule     = new ArrayList<>();
    private final Map<String, BitSet>             fieldToRules    = new HashMap<>();
    private       String[]                        orderedFields   = new String[0];
    private       boolean                         dirty           = false;

    private enum Subsystem {TRIE, FIELD_EVALUATOR, ALPHA_NETWORK}

    private final Map<String, EnumSet<Subsystem>> fieldSubsystems = new HashMap<>();

    private int indexFor(R rule) {
        return ruleIndex.computeIfAbsent(rule, k -> {
            int idx = indexToRule.size();
            indexToRule.add(k);
            return idx;
        });
    }

    public void addPattern(R rule, StructuralPattern pattern) {
        int idx = indexFor(rule);
        for (FieldPredicate pred : pattern.fieldPredicates()) {
            fieldToRules.computeIfAbsent(pred.fieldPath(), k -> new BitSet()).set(idx);
            routePredicate(rule, idx, pred);
        }

        pattern.whereGuard().ifPresent(guard -> {
            whereNodes.add(WhereClauseNode.compile(guard.expression(), rule, idx));
            rulesWithWhere.set(idx);
        });

        dirty = true;
    }

    private void routePredicate(R rule, int idx, FieldPredicate pred) {
        switch (pred.type()) {
            case EXACT -> trie.addExact(pred.fieldPath(), (String) pred.value(), idx);
            case EXACT_OR -> {
                @SuppressWarnings("unchecked")
                List<String> values = (List<String>) pred.value();
                for (String v : values) {
                    trie.addExact(pred.fieldPath(), v, idx);
                }
            }
            case PREFIX -> trie.addPrefix(pred.fieldPath(), (String) pred.value(), idx);
            case EXPRESSION -> {
                ExpressionNode<R> node = ExpressionNode.compile((String) pred.value(), rule, idx);
                fieldEvaluators.computeIfAbsent(pred.fieldPath(), k -> new ArrayList<>()).add(node);
            }
            case REGEX -> {
                RegexNode<R> node = new RegexNode<>((String) pred.value(), rule, idx);
                fieldEvaluators.computeIfAbsent(pred.fieldPath(), k -> new ArrayList<>()).add(node);
            }
            case NUMERIC_RANGE -> {
                AlphaNode<R> node = ExpressionNode.compile((String) pred.value(), rule, idx);
                alphaNetwork.addNode(pred.fieldPath(), node);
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
                                    .sorted(Comparator.comparingInt(e -> e.getValue().cardinality()))
                                    .map(Map.Entry::getKey)
                                    .toArray(String[]::new);
        dirty         = false;
    }

    private String[] dynamicFieldOrder(Map<String, Object> flatEvent) {
        if (orderedFields.length < 3) {return orderedFields;}
        int     len        = orderedFields.length;
        int[]   scores     = new int[len];
        boolean anyDiffers = false;
        for (int i = 0; i < len; i++) {
            String field = orderedFields[i];
            Object value = flatEvent.get(field);
            if (value == null) {
                scores[i]  = 0;
                anyDiffers = true;
            } else {
                EnumSet<Subsystem> subs = fieldSubsystems.get(field);
                if (subs != null && subs.contains(Subsystem.TRIE) && subs.size() == 1) {
                    int est = trie.estimateSelectivity(field, String.valueOf(value).getBytes(StandardCharsets.UTF_8));
                    if (est >= 0) {
                        scores[i] = est;
                        if (est != fieldToRules.get(field).cardinality()) {anyDiffers = true;}
                    } else {
                        scores[i] = fieldToRules.get(field).cardinality();
                    }
                } else {
                    scores[i] = fieldToRules.get(field).cardinality();
                }
            }
        }
        if (!anyDiffers) {return orderedFields;}
        String[] reordered = orderedFields.clone();
        for (int i = 1; i < len; i++) {
            String tmpF = reordered[i];
            int    tmpS = scores[i];
            int    j    = i - 1;
            while (j >= 0 && scores[j] > tmpS) {
                reordered[j + 1] = reordered[j];
                scores[j + 1]    = scores[j];
                j--;
            }
            reordered[j + 1] = tmpF;
            scores[j + 1]    = tmpS;
        }
        return reordered;
    }


    private BitSet seedCandidates(String field, Object value) {
        BitSet             candidates = new BitSet();
        EnumSet<Subsystem> subsystems = fieldSubsystems.get(field);
        if (subsystems == null) {return candidates;}

        if (subsystems.contains(Subsystem.TRIE)) {
            trie.matchInto(field, String.valueOf(value).getBytes(StandardCharsets.UTF_8), candidates);
        }

        if (subsystems.contains(Subsystem.FIELD_EVALUATOR)) {
            List<AlphaNode<R>> evaluators = fieldEvaluators.get(field);
            if (evaluators != null) {
                for (AlphaNode<R> node : evaluators) {
                    if (node.test(value)) {
                        candidates.set(node.getRuleIndex());
                    }
                }
            }
        }

        if (subsystems.contains(Subsystem.ALPHA_NETWORK)) {
            alphaNetwork.evaluateInto(field, value, candidates);
        }

        return candidates;
    }

    private void narrowCandidates(String field, Object value, BitSet candidates) {
        BitSet requiring = fieldToRules.get(field);
        if (requiring == null) {return;}

        EnumSet<Subsystem> subsystems = fieldSubsystems.get(field);
        boolean            checkTrie  = subsystems.contains(Subsystem.TRIE);
        boolean            checkEval  = subsystems.contains(Subsystem.FIELD_EVALUATOR);
        boolean            checkAlpha = subsystems.contains(Subsystem.ALPHA_NETWORK);
        byte[]             bytes      = checkTrie ? String.valueOf(value).getBytes(StandardCharsets.UTF_8) : null;

        BitSet toRemove = new BitSet();
        for (int idx = candidates.nextSetBit(0); idx >= 0; idx = candidates.nextSetBit(idx + 1)) {
            if (!requiring.get(idx)) {continue;}
            if (checkTrie && trie.containsMatch(field, bytes, idx)) {continue;}

            if (checkEval) {
                List<AlphaNode<R>> evaluators = fieldEvaluators.get(field);
                if (evaluators != null) {
                    boolean found = false;
                    for (AlphaNode<R> node : evaluators) {
                        if (node.getRuleIndex() == idx && node.test(value)) {
                            found = true;
                            break;
                        }
                    }
                    if (found) {continue;}
                }
            }

            if (checkAlpha && alphaNetwork.containsMatch(field, value, idx)) {continue;}

            toRemove.set(idx);
        }
        candidates.andNot(toRemove);
    }


    public boolean hasWhereNodes() {
        return !whereNodes.isEmpty();
    }

    public Set<R> match(Map<String, Object> flatEvent) {
        return match(flatEvent, flatEvent);
    }

    public Set<R> match(Map<String, Object> flatEvent, Map<String, Object> originalEvent) {
        if (dirty) {recomputeFieldOrder();}

        BitSet   candidates = null;
        int      ruleCount  = indexToRule.size();
        String[] fields     = dynamicFieldOrder(flatEvent);

        for (String field : fields) {
            Object value = flatEvent.get(field);

            if (value == null) {
                BitSet requiring = fieldToRules.get(field);
                if (requiring == null) {continue;}
                if (candidates == null) {
                    candidates = new BitSet();
                    candidates.set(0, ruleCount);
                }
                candidates.andNot(requiring);
                if (candidates.isEmpty()) {return Set.of();}
                continue;
            }

            if (candidates == null) {
                candidates = seedCandidates(field, value);
                BitSet requiring = fieldToRules.get(field);
                if (requiring != null && requiring.cardinality() < ruleCount) {
                    for (int idx = 0; idx < ruleCount; idx++) {
                        if (!requiring.get(idx)) {candidates.set(idx);}
                    }
                }
                if (candidates.isEmpty()) {return Set.of();}
            } else {
                narrowCandidates(field, value, candidates);
                if (candidates.isEmpty()) {return Set.of();}
            }
        }

        if (candidates == null || candidates.isEmpty()) {return Set.of();}

        if (whereNodes.isEmpty()) {
            return bitSetToRuleSet(candidates);
        }

        BitSet result = new BitSet();
        for (int idx = candidates.nextSetBit(0); idx >= 0; idx = candidates.nextSetBit(idx + 1)) {
            if (!rulesWithWhere.get(idx)) {
                result.set(idx);
                continue;
            }
            for (WhereClauseNode<R> whereNode : whereNodes) {
                if (whereNode.getRuleIndex() == idx && whereNode.matches(originalEvent)) {
                    result.set(idx);
                    break;
                }
            }
        }
        return bitSetToRuleSet(result);
    }

    private Set<R> bitSetToRuleSet(BitSet bits) {
        Set<R> result = new HashSet<>();
        for (int idx = bits.nextSetBit(0); idx >= 0; idx = bits.nextSetBit(idx + 1)) {
            result.add(indexToRule.get(idx));
        }
        return result;
    }
}
