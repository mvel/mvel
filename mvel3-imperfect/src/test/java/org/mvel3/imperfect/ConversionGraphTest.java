package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.IntuitionisticFuzzy;
import static org.assertj.core.api.Assertions.*;

class ConversionGraphTest {

    // --- Bijective: Probability ↔ LogOdds ---

    @Test
    void probabilityToLogOddsRoundTrips() {
        var p = new Probability(0.8);
        var lo = p.toLogOdds();
        var back = lo.toProbability();
        assertThat(back.value()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void logOddsToProbabilityRoundTrips() {
        var lo = new LogOdds(1.5);
        var p = lo.toProbability();
        var back = p.toLogOdds();
        assertThat(back.logOdds()).isCloseTo(1.5, within(1e-10));
    }

    @Test
    void logOddsZeroIsFiftyPercent() {
        var p = new Probability(0.5);
        assertThat(p.toLogOdds().logOdds()).isCloseTo(0.0, within(1e-10));
    }

    // --- Interpretive: Probability → Belief (dogmatic) ---

    @Test
    void dogmaticBeliefHasZeroUncertainty() {
        var b = Belief.dogmatic(new Probability(0.75));
        assertThat(b.belief()).isCloseTo(0.75, within(1e-10));
        assertThat(b.disbelief()).isCloseTo(0.25, within(1e-10));
        assertThat(b.uncertainty()).isCloseTo(0.0, within(1e-10));
    }

    // --- Interpretive: Belief → Probability (pignistic) ---

    @Test
    void pignisticProbabilityWithVacuousPrior() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var p = Probability.pignistic(b);
        assertThat(p.value()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void pignisticOfDogmaticRoundTrips() {
        var original = new Probability(0.8);
        var dogmatic = Belief.dogmatic(original);
        var back = Probability.pignistic(dogmatic);
        assertThat(back.value()).isCloseTo(0.8, within(1e-10));
    }

    // --- Lossless: Belief → SubjectiveOpinion ---

    @Test
    void beliefWithBaseRateToSubjectiveOpinion() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var so = b.withBaseRate(0.3);
        assertThat(so.belief()).isEqualTo(b);
        assertThat(so.baseRate()).isEqualTo(0.3);
    }

    // --- Projective: SubjectiveOpinion → Probability ---

    @Test
    void subjectiveOpinionToProjectedProbability() {
        var so = SubjectiveOpinion.of(0.6, 0.2, 0.2, 0.3);
        var p = so.toProbability();
        assertThat(p.value()).isCloseTo(0.66, within(1e-10));
    }

    // --- Interpretive: FuzzyValue → PossibilityMeasure ---

    @Test
    void fuzzyToPossibilityVacuousNecessity() {
        var fv = new FuzzyValue(0.7, "warm");
        var pm = PossibilityMeasure.fromFuzzy(fv);
        assertThat(pm.possibility()).isCloseTo(0.7, within(1e-10));
        assertThat(pm.necessity()).isCloseTo(0.0, within(1e-10));
    }

    // --- Projective: IntuitionisticFuzzy → FuzzyValue ---

    @Test
    void intuitionisticToFuzzyDropsNonMembership() {
        var ifz = IntuitionisticFuzzy.of(0.7, 0.2);
        var fv = FuzzyValue.fromIntuitionistic(ifz);
        assertThat(fv.degree()).isCloseTo(0.7, within(1e-10));
        assertThat(fv.setName()).isNull();
    }

    // --- Interpretive: FuzzyValue → IntuitionisticFuzzy ---

    @Test
    void fuzzyToIntuitionisticMaximallyHesitant() {
        var fv = new FuzzyValue(0.8, "hot");
        var ifz = IntuitionisticFuzzy.fromFuzzy(fv);
        assertThat(ifz.membership()).isCloseTo(0.8, within(1e-10));
        assertThat(ifz.nonMembership()).isCloseTo(0.0, within(1e-10));
    }

    // --- Interpretive: Belief → IntervalProbability ---

    @Test
    void beliefToPlausibilityInterval() {
        var b = Belief.of(0.6, 0.2, 0.2);
        var ip = IntervalProbability.beliefInterval(b);
        assertThat(ip.lower()).isCloseTo(0.6, within(1e-10));
        assertThat(ip.upper()).isCloseTo(0.8, within(1e-10));
    }

    // --- Projective: IntervalProbability → Probability ---

    @Test
    void intervalToMidpointProbability() {
        var ip = IntervalProbability.of(0.3, 0.7);
        var p = Probability.midpoint(ip);
        assertThat(p.value()).isCloseTo(0.5, within(1e-10));
    }
}
