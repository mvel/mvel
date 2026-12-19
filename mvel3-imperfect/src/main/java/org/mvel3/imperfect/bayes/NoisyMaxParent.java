package org.mvel3.imperfect.bayes;

public record NoisyMaxParent(String parentName, double[] distribution) {
    public NoisyMaxParent {
        distribution = distribution.clone();
    }
}
