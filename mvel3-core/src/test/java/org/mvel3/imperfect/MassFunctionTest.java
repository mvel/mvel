package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class MassFunctionTest {

    enum Disease { FLU, COLD, ALLERGY }
    enum Binary { TRUE, FALSE }

    // --- Construction and validation ---

    @Test
    void evidence_singletonHypotheses_constructsValid() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        assertThat(mf.mass(EnumSet.of(Disease.FLU))).isCloseTo(0.6, within(1e-10));
        assertThat(mf.mass(EnumSet.of(Disease.COLD))).isCloseTo(0.3, within(1e-10));
        assertThat(mf.mass(EnumSet.allOf(Disease.class))).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void evidence_subsetHypothesis_constructsValid() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        assertThat(mf.mass(EnumSet.of(Disease.COLD, Disease.ALLERGY))).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void evidence_sumExceedsOne_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of(
                EnumSet.of(Disease.FLU), 0.7,
                EnumSet.of(Disease.COLD), 0.5)));
    }

    @Test
    void evidence_negativeMass_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of(
                EnumSet.of(Disease.FLU), -0.1)));
    }

    @Test
    void evidence_emptyMap_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of()));
    }

    @Test
    void evidence_emptySet_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.evidence(Map.of(
                EnumSet.noneOf(Disease.class), 0.5)));
    }

    @Test
    void vacuous_totalIgnorance() {
        var mf = MassFunction.vacuous(Disease.class);
        assertThat(mf.mass(EnumSet.allOf(Disease.class))).isCloseTo(1.0, within(1e-10));
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.0, within(1e-10));
    }

    // --- Queries ---

    @Test
    void belief_singletonHypothesis() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.6, within(1e-10));
        assertThat(mf.belief(Disease.COLD)).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void belief_subsetQuery() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        assertThat(mf.belief(EnumSet.of(Disease.COLD, Disease.ALLERGY)))
            .isCloseTo(0.3, within(1e-10));
    }

    @Test
    void plausibility_singletonHypothesis() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        assertThat(mf.plausibility(Disease.COLD)).isCloseTo(0.4, within(1e-10));
        assertThat(mf.plausibility(Disease.FLU)).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void uncertainty_isPlausibilityMinusBelief() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        assertThat(mf.uncertainty(Disease.COLD)).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void toCrisp_returnsMaxSingletonBelief() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        assertThat(mf.toCrisp()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void toHypothesis_returnsHighestBeliefHypothesis() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        assertThat(mf.toHypothesis()).isEqualTo(Disease.FLU);
    }

    @Test
    void toBeliefMap_allHypotheses() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        Map<Disease, Double> beliefMap = mf.toBeliefMap();
        assertThat(beliefMap).containsKeys(Disease.FLU, Disease.COLD, Disease.ALLERGY);
        assertThat(beliefMap.get(Disease.FLU)).isCloseTo(0.6, within(1e-10));
    }

    // --- Combination ---

    @Test
    void combine_twoMassFunctions_dempsterRule() {
        var sensor1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        var sensor2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        var combined = MassFunction.combine(sensor1, sensor2);
        assertThat(combined.belief(Disease.FLU))
            .isGreaterThan(Math.max(sensor1.belief(Disease.FLU), sensor2.belief(Disease.FLU)));
        double totalMass = combined.masses().values().stream().mapToDouble(d -> d).sum();
        assertThat(totalMass).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void combine_withVacuous_isIdentity() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        var combined = MassFunction.combine(mf, MassFunction.vacuous(Disease.class));
        assertThat(combined.belief(Disease.FLU)).isCloseTo(mf.belief(Disease.FLU), within(1e-6));
        assertThat(combined.belief(Disease.COLD)).isCloseTo(mf.belief(Disease.COLD), within(1e-6));
    }

    @Test
    void combine_totalConflict_throws() {
        var m1 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 1.0));
        var m2 = MassFunction.evidence(Map.of(EnumSet.of(Disease.COLD), 1.0));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.combine(m1, m2));
    }

    @Test
    void add_delegatesToCombine() {
        var m1 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.6));
        var m2 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.4));
        var added = MassFunction.add(m1, m2);
        var combined = MassFunction.combine(m1, m2);
        assertThat(added.belief(Disease.FLU)).isCloseTo(combined.belief(Disease.FLU), within(1e-10));
    }

    // --- Discount ---

    @Test
    void discount_reducesConfidence() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.8));
        var discounted = MassFunction.discount(mf, 0.5);
        assertThat(discounted.belief(Disease.FLU)).isLessThan(mf.belief(Disease.FLU));
        double totalMass = discounted.masses().values().stream().mapToDouble(d -> d).sum();
        assertThat(totalMass).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void discount_zeroReliability_isVacuous() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.8));
        var discounted = MassFunction.discount(mf, 0.0);
        assertThat(discounted.belief(Disease.FLU)).isCloseTo(0.0, within(1e-10));
        assertThat(discounted.mass(EnumSet.allOf(Disease.class))).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void discount_fullReliability_isIdentity() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.8));
        var discounted = MassFunction.discount(mf, 1.0);
        assertThat(discounted.belief(Disease.FLU)).isCloseTo(mf.belief(Disease.FLU), within(1e-10));
    }

    @Test
    void discount_invalidReliability_throws() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.8));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> MassFunction.discount(mf, 1.5));
    }

    // --- Conversion bridges ---

    @Test
    void toBelief_binaryFrame() {
        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Binary.TRUE), 0.7,
            EnumSet.of(Binary.FALSE), 0.2));
        Belief b = mf.toBelief();
        assertThat(b.belief()).isCloseTo(0.7, within(1e-10));
        assertThat(b.disbelief()).isCloseTo(0.2, within(1e-10));
        assertThat(b.uncertainty()).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void toBelief_nonBinaryFrame_throws() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.5));
        assertThatIllegalStateException().isThrownBy(mf::toBelief);
    }

    @Test
    void fromBelief_roundTrip() {
        Belief b = Belief.of(0.7, 0.2, 0.1);
        var mf = MassFunction.fromBelief(b, Binary.class);
        Belief roundTripped = mf.toBelief();
        assertThat(roundTripped.belief()).isCloseTo(b.belief(), within(1e-10));
        assertThat(roundTripped.disbelief()).isCloseTo(b.disbelief(), within(1e-10));
        assertThat(roundTripped.uncertainty()).isCloseTo(b.uncertainty(), within(1e-10));
    }

    // --- Equality and toString ---

    @Test
    void equals_sameMasses() {
        var m1 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.6));
        var m2 = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.6));
        assertThat(m1).isEqualTo(m2);
    }

    @Test
    void toString_readable() {
        var mf = MassFunction.evidence(Map.of(EnumSet.of(Disease.FLU), 0.6));
        assertThat(mf.toString()).contains("MassFunction");
    }
}
