package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.Probability;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class InferenceEngineTest {

    @Test
    void posterior_returnsProbability() {
        BayesInstance<?> instance = new BayesInstance<>(
                BayesNetworkBuilder.create()
                        .variable("Rain", "true", "false").prior(0.2, 0.8)
                        .buildJunctionTree());
        instance.globalUpdate();

        Probability p = instance.posterior("Rain", 0);
        assertThat(p.value()).isCloseTo(0.2, within(0.001));
    }

    @Test
    void posteriors_returnsMapOfProbabilities() {
        BayesInstance<?> instance = new BayesInstance<>(
                BayesNetworkBuilder.create()
                        .variable("Weather", "sunny", "rainy", "cloudy").prior(0.5, 0.3, 0.2)
                        .buildJunctionTree());
        instance.globalUpdate();

        Map<String, Probability> posteriors = instance.posteriors("Weather");
        assertThat(posteriors).hasSize(3);
        assertThat(posteriors.get("sunny").value()).isCloseTo(0.5, within(0.001));
        assertThat(posteriors.get("rainy").value()).isCloseTo(0.3, within(0.001));
        assertThat(posteriors.get("cloudy").value()).isCloseTo(0.2, within(0.001));
    }

    @Test
    void hypothesis_returnsHighestPosteriorState() {
        BayesInstance<?> instance = new BayesInstance<>(
                BayesNetworkBuilder.create()
                        .variable("Disease", "flu", "cold", "healthy").prior(0.1, 0.2, 0.7)
                        .buildJunctionTree());
        instance.globalUpdate();

        String best = instance.hypothesis("Disease");
        assertThat(best).isEqualTo("healthy");
    }

    @Test
    void posterior_afterEvidence_updatesCorrectly() {
        BayesInstance<?> instance = new BayesInstance<>(
                BayesNetworkBuilder.create()
                        .variable("Disease", "flu", "cold").prior(0.3, 0.7)
                        .variable("Fever", "high", "normal")
                                .given("Disease").cpt(0.8, 0.2, 0.3, 0.7)
                        .buildJunctionTree());

        instance.setHardEvidence("Fever", "high");
        instance.globalUpdate();

        Probability pFlu = instance.posterior("Disease", 0);
        Probability pCold = instance.posterior("Disease", 1);
        assertThat(pFlu.value()).isGreaterThan(0.3);
        assertThat(pCold.value()).isLessThan(0.7);
        assertThat(pFlu.value() + pCold.value()).isCloseTo(1.0, within(0.001));
    }
}
