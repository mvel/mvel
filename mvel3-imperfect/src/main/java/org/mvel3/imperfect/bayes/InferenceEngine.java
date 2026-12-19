package org.mvel3.imperfect.bayes;

import org.mvel3.imperfect.Probability;

import java.util.Map;

public interface InferenceEngine {
    void setEvidence(String variable, String state);
    void setEvidence(String variable, double[] distribution);
    void update();
    Probability posterior(String variable, int stateIndex);
    Map<String, Probability> posteriors(String variable);
    String hypothesis(String variable);
}
