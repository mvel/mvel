package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Influence Diagrams for Business Decisions Under Uncertainty
 *
 * Theme: a startup evaluating product launch strategies. Each section builds
 * on the previous one, showing how to model uncertain business environments,
 * define decisions with payoffs, and compute optimal policies — with and
 * without market intelligence.
 */
class InfluenceDiagramTutorialTest {

    // ── Section 1: Building an Influence Diagram ────────────────────────────
    //
    // An influence diagram combines three node types:
    //   • Chance nodes — uncertain states (market conditions, competitor moves)
    //   • Decision nodes — choices the agent controls (launch, delay, pivot)
    //   • Utility nodes  — payoffs that depend on chance and decision outcomes
    //
    // BayesNetworkBuilder provides .decision() and .utility() alongside the
    // standard .variable() for chance nodes.

    @Nested
    class BuildingAnInfluenceDiagram {

        @Test
        void simpleDecision_twoOptionsWithKnownPayoffs() {
            // Simplest case: a decision with no uncertainty.
            // The startup must choose between launching now (revenue $100k)
            // or pivoting to a new market (revenue $60k).
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .decision("Strategy", "launch", "pivot")
                    .utility("Revenue")
                        .given("Strategy")
                        .utilities(100, 60)
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram);

            assertThat(result.decisionVariable()).isEqualTo("Strategy");
            assertThat(result.optimalPolicy().get(Map.of())).isEqualTo("launch");
            assertThat(result.maxExpectedUtility()).isCloseTo(100.0, within(0.01));
        }

        @Test
        void decisionUnderUncertainty_marketConditionsAffectPayoff() {
            // The payoff depends on market conditions the startup can't control.
            // Strong market (60% likely): launch earns $200k, delay earns $80k
            // Weak market   (40% likely): launch earns $-50k, delay earns $40k
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.6, 0.4)
                    .decision("Strategy", "launch", "delay")
                    .utility("Profit")
                        .given("Market", "Strategy")
                        .utilities(
                                200, 80,    // strong market: launch=200, delay=80
                                -50, 40)    // weak market:   launch=-50, delay=40
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram);

            // launch EU = 0.6*200 + 0.4*(-50) = 120 - 20 = 100
            // delay  EU = 0.6*80  + 0.4*40    = 48 + 16  = 64
            assertThat(result.optimalPolicy().get(Map.of())).isEqualTo("launch");
            assertThat(result.actionUtilities().get("launch")).isCloseTo(100.0, within(0.01));
            assertThat(result.actionUtilities().get("delay")).isCloseTo(64.0, within(0.01));
        }

        @Test
        void multipleUtilityNodes_revenueMinusCost() {
            // Real decisions have multiple payoff dimensions. Here,
            // launch has high revenue potential but also high cost.
            // The engine sums utilities across all utility nodes.
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.6, 0.4)
                    .decision("Strategy", "launch", "delay")
                    .utility("Revenue")
                        .given("Market", "Strategy")
                        .utilities(
                                200, 50,
                                -30, 30)
                    .utility("Cost")
                        .given("Strategy")
                        .utilities(-80, -20)
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram);

            // launch EU = (0.6*200 + 0.4*(-30)) + (-80) = 108 - 80 = 28
            // delay  EU = (0.6*50  + 0.4*30)    + (-20) = 42  - 20 = 22
            assertThat(result.optimalPolicy().get(Map.of())).isEqualTo("launch");
            assertThat(result.actionUtilities().get("launch")).isCloseTo(28.0, within(0.01));
            assertThat(result.actionUtilities().get("delay")).isCloseTo(22.0, within(0.01));
        }
    }

    // ── Section 2: Solving for Optimal Policy ───────────────────────────────
    //
    // When the decision-maker can observe a variable before deciding,
    // the optimal policy is conditional: different observations lead
    // to different optimal actions.

    @Nested
    class SolvingForOptimalPolicy {

        @Test
        void conditionalPolicy_observeMarketSignalBeforeDeciding() {
            // A market research firm provides a signal that's correlated
            // with actual market conditions but not perfectly accurate.
            // The startup observes the signal before choosing a strategy.
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.5, 0.5)
                    .variable("Signal", "positive", "negative")
                        .given("Market")
                        .cpt(0.8, 0.2,     // strong market → 80% positive signal
                             0.3, 0.7)     // weak market   → 30% positive signal
                    .decision("Strategy", "launch", "delay")
                    .utility("Profit")
                        .given("Market", "Strategy")
                        .utilities(
                                200, 50,    // strong: launch=200, delay=50
                                -80, 30)    // weak:   launch=-80, delay=30
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram, "Signal");

            // With positive signal: P(strong|positive) is high → launch
            // With negative signal: P(weak|negative) is high   → delay
            assertThat(result.optimalPolicy().get(Map.of("Signal", "positive")))
                    .isEqualTo("launch");
            assertThat(result.optimalPolicy().get(Map.of("Signal", "negative")))
                    .isEqualTo("delay");
            assertThat(result.optimalPolicy()).hasSize(2);
        }

        @Test
        void threeWayDecision_optimalActionVariesByObservation() {
            // Three strategy options: launch, delay, pivot.
            // Pivot is the safe option (moderate payoff regardless of market).
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.5, 0.5)
                    .variable("Signal", "positive", "negative")
                        .given("Market")
                        .cpt(0.9, 0.1,
                             0.2, 0.8)
                    .decision("Strategy", "launch", "delay", "pivot")
                    .utility("Profit")
                        .given("Market", "Strategy")
                        .utilities(
                                300, 80, 100,    // strong: launch=300, delay=80, pivot=100
                                -100, 40, 90)    // weak:   launch=-100, delay=40, pivot=90
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram, "Signal");

            // Positive signal → high confidence in strong market → launch (highest upside)
            assertThat(result.optimalPolicy().get(Map.of("Signal", "positive")))
                    .isEqualTo("launch");
            // Negative signal → high confidence in weak market → pivot (safe $90-100)
            assertThat(result.optimalPolicy().get(Map.of("Signal", "negative")))
                    .isIn("pivot", "delay");
        }

        @Test
        void expectedUtility_higherWithInformationThanWithout() {
            // The value of information: observing the signal before deciding
            // should yield higher expected utility than deciding blindly.
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.5, 0.5)
                    .variable("Signal", "positive", "negative")
                        .given("Market")
                        .cpt(0.8, 0.2,
                             0.3, 0.7)
                    .decision("Strategy", "launch", "delay")
                    .utility("Profit")
                        .given("Market", "Strategy")
                        .utilities(
                                200, 50,
                                -80, 30)
                    .buildInfluenceDiagram();

            PolicyResult withInfo = InfluenceDiagramEngine.solve(diagram, "Signal");
            PolicyResult withoutInfo = InfluenceDiagramEngine.solve(diagram);

            assertThat(withInfo.maxExpectedUtility())
                    .isGreaterThan(withoutInfo.maxExpectedUtility());
        }
    }

    // ── Section 3: Decisions with Specific Evidence ─────────────────────────
    //
    // Sometimes you already have concrete observations. Instead of computing
    // a full conditional policy, you want the best action given what you know.

    @Nested
    class DecisionsWithEvidence {

        @Test
        void specificEvidence_bestActionGivenObservedMarket() {
            // The startup has already observed a positive market signal.
            // What's the best strategy given this specific observation?
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.5, 0.5)
                    .variable("Signal", "positive", "negative")
                        .given("Market")
                        .cpt(0.8, 0.2,
                             0.3, 0.7)
                    .decision("Strategy", "launch", "delay")
                    .utility("Profit")
                        .given("Market", "Strategy")
                        .utilities(200, 50, -80, 30)
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram,
                    Map.of("Signal", "positive"));

            assertThat(result.optimalPolicy()).hasSize(1);
            assertThat(result.optimalPolicy().get(Map.of("Signal", "positive")))
                    .isEqualTo("launch");
        }

        @Test
        void evidenceChangesOptimalDecision() {
            // The same diagram yields different optimal actions
            // depending on what was observed.
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Economy", "boom", "recession").prior(0.5, 0.5)
                    .variable("Indicator", "up", "down")
                        .given("Economy")
                        .cpt(0.9, 0.1,
                             0.2, 0.8)
                    .decision("Investment", "aggressive", "conservative")
                    .utility("Return")
                        .given("Economy", "Investment")
                        .utilities(
                                150, 60,     // boom:      aggressive=150, conservative=60
                                -40, 30)     // recession: aggressive=-40, conservative=30
                    .buildInfluenceDiagram();

            PolicyResult bullish = InfluenceDiagramEngine.solve(diagram,
                    Map.of("Indicator", "up"));
            PolicyResult bearish = InfluenceDiagramEngine.solve(diagram,
                    Map.of("Indicator", "down"));

            assertThat(bullish.optimalPolicy().get(Map.of("Indicator", "up")))
                    .isEqualTo("aggressive");
            assertThat(bearish.optimalPolicy().get(Map.of("Indicator", "down")))
                    .isEqualTo("conservative");
        }

        @Test
        void competitorAndMarket_multipleChanceNodes() {
            // A richer model: both market conditions and competitor actions
            // affect the payoff. The startup observes a market signal
            // but not the competitor's plans.
            InfluenceDiagram diagram = BayesNetworkBuilder.create()
                    .variable("Market", "strong", "weak").prior(0.6, 0.4)
                    .variable("Competitor", "aggressive", "passive").prior(0.4, 0.6)
                    .variable("Signal", "positive", "negative")
                        .given("Market")
                        .cpt(0.85, 0.15,
                             0.25, 0.75)
                    .decision("Strategy", "launch", "delay")
                    .utility("Profit")
                        .given("Market", "Competitor", "Strategy")
                        .utilities(
                                // Market=strong, Competitor=aggressive
                                120, 70,
                                // Market=strong, Competitor=passive
                                250, 80,
                                // Market=weak, Competitor=aggressive
                                -100, 20,
                                // Market=weak, Competitor=passive
                                -20, 40)
                    .buildInfluenceDiagram();

            PolicyResult result = InfluenceDiagramEngine.solve(diagram, "Signal");

            // With positive signal: strong market likely, launch despite competitor risk
            assertThat(result.optimalPolicy().get(Map.of("Signal", "positive")))
                    .isEqualTo("launch");
            // With negative signal: weak market likely, delay to avoid losses
            assertThat(result.optimalPolicy().get(Map.of("Signal", "negative")))
                    .isEqualTo("delay");
        }
    }
}
