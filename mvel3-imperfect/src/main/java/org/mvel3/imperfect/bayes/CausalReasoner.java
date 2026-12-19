package org.mvel3.imperfect.bayes;

import java.util.Map;

public interface CausalReasoner {
    BayesInstance<?> intervene(BayesNetwork network, String varName, String state);
    BayesInstance<?> intervene(BayesNetwork network, Map<String, String> interventions);
    CounterfactualResult counterfactual(BayesNetwork network, String varName, String state, String targetVar);
}
