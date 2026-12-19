package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Multi-Agent Network Composition
 *
 * Theme: intelligence analysis — multiple agencies analyze overlapping
 * threat scenarios. Each agency maintains its own Bayesian network
 * (a "slot"), and shared variables are linked so that one agency's
 * conclusions flow into another's reasoning.
 *
 * A composition connects independent networks through shared variables.
 * When evidence arrives at one slot, propagation carries the updated
 * beliefs to downstream slots automatically.
 */
class MultiAgentTutorialTest {

    // ── CIA network: geopolitical analysis ──────────────────────────
    // Analyses political instability and its effect on threat level.
    private JunctionTree ciaNetwork() {
        return BayesNetworkBuilder.create("cia")
                .variable("PoliticalInstability", "high", "low")
                    .prior(0.3, 0.7)
                .variable("ThreatLevel", "critical", "elevated", "low")
                    .given("PoliticalInstability")
                    .cpt(0.6, 0.3, 0.1,   // instability=high → mostly critical
                         0.1, 0.3, 0.6)   // instability=low  → mostly low
                .buildJunctionTree();
    }

    // ── NSA network: signals intelligence ───────────────────────────
    // Uses intercepted communications + threat level to assess attack
    // probability. ThreatLevel is a shared variable fed from CIA.
    private JunctionTree nsaNetwork() {
        return BayesNetworkBuilder.create("nsa")
                .variable("ThreatLevel", "critical", "elevated", "low")
                    .prior(1.0 / 3, 1.0 / 3, 1.0 / 3)
                .variable("InterceptedComms", "encrypted", "routine", "silent")
                    .prior(1.0 / 3, 1.0 / 3, 1.0 / 3)
                .variable("AttackProbability", "imminent", "possible", "unlikely")
                    .given("ThreatLevel", "InterceptedComms")
                    .cpt(// ThreatLevel=critical
                         0.8, 0.15, 0.05,  // comms=encrypted
                         0.4, 0.4,  0.2,   // comms=routine
                         0.3, 0.3,  0.4,   // comms=silent
                         // ThreatLevel=elevated
                         0.5, 0.3,  0.2,   // comms=encrypted
                         0.2, 0.5,  0.3,   // comms=routine
                         0.1, 0.3,  0.6,   // comms=silent
                         // ThreatLevel=low
                         0.2, 0.3,  0.5,   // comms=encrypted
                         0.05, 0.25, 0.7,  // comms=routine
                         0.02, 0.08, 0.9)  // comms=silent
                .buildJunctionTree();
    }

    // ── FBI network: domestic threat assessment ─────────────────────
    // Uses attack probability from NSA + domestic surveillance to
    // recommend a response level.
    private JunctionTree fbiNetwork() {
        return BayesNetworkBuilder.create("fbi")
                .variable("AttackProbability", "imminent", "possible", "unlikely")
                    .prior(1.0 / 3, 1.0 / 3, 1.0 / 3)
                .variable("DomesticSurveillance", "suspicious", "normal")
                    .prior(0.2, 0.8)
                .variable("ResponseLevel", "maximum", "heightened", "standard")
                    .given("AttackProbability", "DomesticSurveillance")
                    .cpt(// AttackProbability=imminent
                         0.9, 0.08, 0.02,  // surveillance=suspicious
                         0.7, 0.2,  0.1,   // surveillance=normal
                         // AttackProbability=possible
                         0.5, 0.4,  0.1,   // surveillance=suspicious
                         0.2, 0.5,  0.3,   // surveillance=normal
                         // AttackProbability=unlikely
                         0.2, 0.3,  0.5,   // surveillance=suspicious
                         0.05, 0.15, 0.8)  // surveillance=normal
                .buildJunctionTree();
    }

    // ── Hawkish CIA variant ─────────────────────────────────────────
    // An alternative CIA model with higher threat sensitivity — used
    // to test slot variants.
    private JunctionTree ciaHawkishNetwork() {
        return BayesNetworkBuilder.create("cia-hawkish")
                .variable("PoliticalInstability", "high", "low")
                    .prior(0.5, 0.5)
                .variable("ThreatLevel", "critical", "elevated", "low")
                    .given("PoliticalInstability")
                    .cpt(0.7, 0.25, 0.05,  // instability=high → even more critical
                         0.2, 0.5,  0.3)   // instability=low  → still cautious
                .buildJunctionTree();
    }

    @Nested
    class Section1_BuildingAComposition {

        @Test
        void twoAgencyComposition_linksSharedVariable() {
            NetworkComposition composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa", "ThreatLevel")
                    .build();

            assertThat(composition.name()).isEqualTo("intel");
            assertThat(composition.slots()).hasSize(2);
            assertThat(composition.links()).hasSize(1);
            assertThat(composition.links().get(0).sourceSlot()).isEqualTo("cia");
            assertThat(composition.links().get(0).targetSlot()).isEqualTo("nsa");
        }

        @Test
        void threeAgencyChain_linksFlowDownstream() {
            NetworkComposition composition = CompositionBuilder.create("intel-chain")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .slot("fbi", fbiNetwork())
                    .link("cia", "ThreatLevel").to("nsa", "ThreatLevel")
                    .link("nsa", "AttackProbability").to("fbi", "AttackProbability")
                    .build();

            assertThat(composition.slots()).hasSize(3);
            assertThat(composition.links()).hasSize(2);
            assertThat(composition.topologicalOrder())
                    .containsExactly("cia", "nsa", "fbi");
        }

        @Test
        void linkWithShorthand_sameVariableName() {
            NetworkComposition composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var link = composition.links().get(0);
            assertThat(link.variableMapping()).containsEntry("ThreatLevel", "ThreatLevel");
        }
    }

    @Nested
    class Section2_RunningAComposition {

        @Test
        void evidenceInUpstreamSlot_propagatesToDownstream() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "high");
            instance.update();

            double[] attack = instance.marginalize("nsa", "AttackProbability");
            assertThat(attack[0]).as("imminent attack should be most likely with high instability")
                    .isGreaterThan(attack[2]);
        }

        @Test
        void threeAgencyChain_evidencePropagatesEndToEnd() {
            var composition = CompositionBuilder.create("intel-chain")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .slot("fbi", fbiNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .link("nsa", "AttackProbability").to("fbi")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "high");
            instance.setHardEvidence("nsa", "InterceptedComms", "encrypted");
            instance.update();

            double[] response = instance.marginalize("fbi", "ResponseLevel");
            assertThat(response[0]).as("maximum response most likely: high instability + encrypted comms")
                    .isGreaterThan(response[1])
                    .isGreaterThan(response[2]);
        }

        @Test
        void stableWorld_lowResponseDominates() {
            var composition = CompositionBuilder.create("intel-chain")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .slot("fbi", fbiNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .link("nsa", "AttackProbability").to("fbi")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "low");
            instance.setHardEvidence("nsa", "InterceptedComms", "routine");
            instance.setHardEvidence("fbi", "DomesticSurveillance", "normal");
            instance.update();

            double[] response = instance.marginalize("fbi", "ResponseLevel");
            assertThat(response[2]).as("standard response most likely in stable world")
                    .isGreaterThan(response[0]);
        }

        @Test
        void linkTargetVariable_cannotReceiveDirectEvidence() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);

            assertThatThrownBy(() ->
                    instance.setHardEvidence("nsa", "ThreatLevel", "critical"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("link target");
        }

        @Test
        void updateReturnsStats_tracksSlotAndLinkActivity() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "high");
            CompositionStats stats = instance.update();

            assertThat(stats.slotsUpdated()).isEqualTo(2);
            assertThat(stats.linksTransferred()).isGreaterThanOrEqualTo(1);
            assertThat(stats.totalPropagationNanos()).isPositive();
        }

        @Test
        void queryPerSlot_eachSlotHasIndependentPosteriors() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "high");
            instance.update();

            double[] ciaThreat = instance.marginalize("cia", "ThreatLevel");
            double[] nsaThreat = instance.marginalize("nsa", "ThreatLevel");

            assertThat(ciaThreat).as("CIA's local threat posterior")
                    .hasSize(3);
            assertThat(nsaThreat).as("NSA receives CIA's threat assessment via link")
                    .hasSize(3);
        }
    }

    @Nested
    class Section3_SlotVariants {

        @Test
        void activateVariant_switchesToAlternativeModel() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                        .variant("hawkish", ciaHawkishNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "low");
            instance.update();
            double[] defaultThreat = instance.marginalize("cia", "ThreatLevel").clone();

            instance.activate("cia", "hawkish");
            instance.setHardEvidence("cia", "PoliticalInstability", "low");
            instance.update();
            double[] hawkishThreat = instance.marginalize("cia", "ThreatLevel");

            assertThat(hawkishThreat[0]).as("hawkish model rates critical threat higher even with low instability")
                    .isGreaterThan(defaultThreat[0]);
        }

        @Test
        void activateDefault_revertsToOriginalModel() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                        .variant("hawkish", ciaHawkishNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "high");
            instance.update();
            double[] originalThreat = instance.marginalize("cia", "ThreatLevel").clone();

            instance.activate("cia", "hawkish");
            instance.update();

            instance.activateDefault("cia");
            instance.setHardEvidence("cia", "PoliticalInstability", "high");
            instance.update();
            double[] revertedThreat = instance.marginalize("cia", "ThreatLevel");

            assertThat(revertedThreat).as("reverted model matches original")
                    .containsExactly(originalThreat, within(0.001));
        }

        @Test
        void variantSwitch_propagatesChangesDownstream() {
            var composition = CompositionBuilder.create("intel")
                    .slot("cia", ciaNetwork())
                        .variant("hawkish", ciaHawkishNetwork())
                    .slot("nsa", nsaNetwork())
                    .link("cia", "ThreatLevel").to("nsa")
                    .build();

            var instance = new CompositionInstance(composition);
            instance.setHardEvidence("cia", "PoliticalInstability", "low");
            instance.setHardEvidence("nsa", "InterceptedComms", "routine");
            instance.update();
            double[] defaultAttack = instance.marginalize("nsa", "AttackProbability").clone();

            instance.activate("cia", "hawkish");
            instance.setHardEvidence("cia", "PoliticalInstability", "low");
            instance.update();
            double[] hawkishAttack = instance.marginalize("nsa", "AttackProbability");

            assertThat(hawkishAttack[0]).as("hawkish CIA raises downstream attack probability")
                    .isGreaterThan(defaultAttack[0]);
        }
    }
}
