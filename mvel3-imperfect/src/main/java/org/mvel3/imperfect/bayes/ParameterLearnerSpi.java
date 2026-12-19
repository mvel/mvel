package org.mvel3.imperfect.bayes;

import java.util.List;
import java.util.Map;

public interface ParameterLearnerSpi {
    BayesNetwork fit(BayesNetwork structure, List<Map<String, String>> observations);
    BayesNetwork fit(BayesNetwork structure, List<Map<String, String>> observations, double alpha);
}
