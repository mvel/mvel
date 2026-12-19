package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class ProbabilityBayesTest {

    @Test
    void neutralEvidence_posteriorEqualsPrior() {
        var prior = new Probability(0.3);
        assertThat(prior.bayes(1.0)).isEqualTo(prior);
    }

    @Test
    void confirmatoryEvidence_posteriorIncreases() {
        var prior = new Probability(0.3);
        var posterior = prior.bayes(5.0);
        assertThat(posterior.value()).isGreaterThan(prior.value());
    }

    @Test
    void disconfirmatoryEvidence_posteriorDecreases() {
        var prior = new Probability(0.3);
        var posterior = prior.bayes(0.2);
        assertThat(posterior.value()).isLessThan(prior.value());
    }

    @Test
    void medicalScreening_exactPosterior() {
        var prior = new Probability(0.01);
        var posterior = prior.bayes(10.0);
        assertThat(posterior.value()).isCloseTo(0.0917, within(0.001));
    }

    @Test
    void chainedUpdates_matchesCombinedLR() {
        var prior = new Probability(0.01);
        var chained = prior.bayes(10.0).bayes(5.0);
        var combined = prior.bayes(10.0 * 5.0);
        assertThat(chained.value()).isCloseTo(combined.value(), within(1e-10));
    }

    @Test
    void chainOrder_doesNotAffectResult() {
        var prior = new Probability(0.2);
        var ab = prior.bayes(3.0).bayes(0.5);
        var ba = prior.bayes(0.5).bayes(3.0);
        assertThat(ab.value()).isCloseTo(ba.value(), within(1e-10));
    }

    @Test
    void dogmaticDisbelief_absorbs() {
        var zero = new Probability(0.0);
        assertThat(zero.bayes(100.0).value()).isEqualTo(0.0);
    }

    @Test
    void dogmaticBelief_absorbs() {
        var one = new Probability(1.0);
        assertThat(one.bayes(0.01).value()).isEqualTo(1.0);
    }

    @Test
    void lrZero_posteriorIsZero() {
        var prior = new Probability(0.5);
        assertThat(prior.bayes(0.0).value()).isEqualTo(0.0);
    }

    @Test
    void lrInfinity_posteriorIsOne() {
        var prior = new Probability(0.5);
        assertThat(prior.bayes(Double.POSITIVE_INFINITY).value()).isEqualTo(1.0);
    }

    @Test
    void negativeLR_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new Probability(0.5).bayes(-1.0));
    }

    @Test
    void nanLR_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new Probability(0.5).bayes(Double.NaN));
    }

    @Test
    void conditionalForm_matchesLR() {
        var prior = new Probability(0.01);
        var pEgivenH = new Probability(0.9);
        var pEgivenNotH = new Probability(0.05);
        var fromConditional = prior.bayes(pEgivenH, pEgivenNotH);
        var fromLR = prior.bayes(0.9 / 0.05);
        assertThat(fromConditional.value()).isCloseTo(fromLR.value(), within(1e-10));
    }

    @Test
    void conditionalForm_pEgivenNotHZero_certainPosterior() {
        var prior = new Probability(0.5);
        var posterior = prior.bayes(new Probability(0.8), new Probability(0.0));
        assertThat(posterior.value()).isEqualTo(1.0);
    }

    @Test
    void conditionalForm_bothZero_priorUnchanged() {
        var prior = new Probability(0.5);
        var posterior = prior.bayes(new Probability(0.0), new Probability(0.0));
        assertThat(posterior.value()).isEqualTo(0.5);
    }

    @Test
    void logOddsCrossType_matchesLR() {
        var prior = new Probability(0.01);
        var logLR = new LogOdds(Math.log(10.0));
        var fromLogOdds = prior.bayes(logLR);
        var fromLR = prior.bayes(10.0);
        assertThat(fromLogOdds.value()).isCloseTo(fromLR.value(), within(1e-10));
    }

    @Test
    void logOddsCrossType_dogmaticAbsorbs() {
        assertThat(new Probability(0.0).bayes(new LogOdds(5.0)).value()).isEqualTo(0.0);
        assertThat(new Probability(1.0).bayes(new LogOdds(5.0)).value()).isEqualTo(1.0);
    }

    @Test
    void fullFormula_matchesLR() {
        var prior = new Probability(0.01);
        var likelihood = new Probability(0.9);
        var evidence = new Probability(0.9 * 0.01 + 0.05 * 0.99);
        var fromFormula = Probability.bayes(prior, likelihood, evidence);
        var fromLR = prior.bayes(0.9 / 0.05);
        assertThat(fromFormula.value()).isCloseTo(fromLR.value(), within(1e-10));
    }

    @Test
    void fullFormula_zeroEvidence_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> Probability.bayes(
                new Probability(0.5), new Probability(0.9), new Probability(0.0)));
    }

    @Test
    void sequentialDiagnosticTests() {
        var prior = new Probability(0.01);
        var afterBlood = prior.bayes(9.5);
        assertThat(afterBlood.value()).isCloseTo(0.0876, within(0.001));

        var afterImaging = afterBlood.bayes(16.0);
        assertThat(afterImaging.value()).isCloseTo(0.606, within(0.01));

        var afterAge = afterImaging.bayes(0.5);
        assertThat(afterAge.value()).isLessThan(afterImaging.value());
    }
}
