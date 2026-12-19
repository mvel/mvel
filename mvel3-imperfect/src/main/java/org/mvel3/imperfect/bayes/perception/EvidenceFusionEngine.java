package org.mvel3.imperfect.bayes.perception;

import org.mvel3.imperfect.bayes.BayesInstance;
import org.mvel3.imperfect.bayes.BayesNetwork;
import org.mvel3.imperfect.bayes.BayesVariable;
import org.mvel3.imperfect.bayes.BayesVariableState;
import org.mvel3.imperfect.bayes.ExplanationEngine;
import org.mvel3.imperfect.bayes.ExplanationTrace;
import org.mvel3.imperfect.bayes.JunctionTree;
import org.mvel3.imperfect.bayes.JunctionTreeBuilder;
import org.mvel3.imperfect.bayes.MapAssignment;
import org.mvel3.imperfect.bayes.graph.GraphNode;

public class EvidenceFusionEngine {

    private       BayesNetwork          graph;
    private       JunctionTree          network;
    private       BayesInstance<?>      instance;
    private       String                targetVariable;
    private       String[]              outcomeNames;
    private final java.util.Set<String> activeEvidence = new java.util.HashSet<>();

    public void initialize(BayesNetwork graph, String targetVariable) {
        this.graph          = graph;
        this.targetVariable = targetVariable;
        this.network        = new JunctionTreeBuilder(graph).build();
        this.instance       = new BayesInstance<>(network, true);

        for (GraphNode<BayesVariable> node : graph) {
            if (node.getContent().getName().equals(targetVariable)) {
                this.outcomeNames = (String[]) node.getContent().getOutcomes();
                break;
            }
        }
    }

    public void setEvidence(String variable, double[] likelihood) {
        instance.setLikelihood(variable, likelihood);
        activeEvidence.add(variable);
    }

    public void setHardEvidence(String variable, String state) {
        instance.setHardEvidence(variable, state);
        activeEvidence.add(variable);
    }

    public void setAllEvidence(java.util.Map<String, double[]> evidence) {
        instance.batchSetEvidence(evidence);
        activeEvidence.clear();
        activeEvidence.addAll(evidence.keySet());
    }


    public void update() {
        instance.globalUpdate();
    }

    public double[] marginalize() {
        BayesVariableState state = instance.marginalize(targetVariable);
        return state.getDistribution().clone();
    }

    public MapAssignment mapInference() {
        return instance.mapInference();
    }

    public ExplanationTrace explain() {
        return ExplanationEngine.explain(graph, instance, targetVariable);
    }


    public java.util.Map<String, Double> getVariableSensitivities() {
        java.util.Map<String, Double>                       sensitivities = new java.util.LinkedHashMap<>();
        java.util.List<java.util.Map.Entry<String, Double>> entries       = new java.util.ArrayList<>();
        for (String variable : activeEvidence) {
            entries.add(java.util.Map.entry(variable, instance.sensitivity(variable, targetVariable)));
        }
        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        for (var entry : entries) {
            sensitivities.put(entry.getKey(), entry.getValue());
        }
        return sensitivities;
    }


    public String[] getOutcomeNames() {
        return outcomeNames.clone();
    }

    public org.mvel3.imperfect.bayes.BayesStats getStats() {
        return instance.getStats();
    }


    public void reset() {
        for (String variable : activeEvidence) {
            instance.unsetLikelihood(variable);
        }
        activeEvidence.clear();
    }
}
