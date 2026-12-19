package org.mvel3.imperfect.bayes.naive;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.Probability;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Naive Bayes Classification for Email Spam Detection
 *
 * Theme: an email provider building a spam filter. Each test is a
 * scenario the filter would encounter — from classifying obvious spam
 * to handling ambiguous messages with multiple features.
 *
 * Sections build progressively: basic classification, multiple features,
 * edge cases, multi-class problems, and integration with MVEL3's
 * Probability type.
 */
class NaiveBayesTutorialTest {

    // ── Section 1: Basic Classification ────────────────────────────

    @Nested
    class BasicClassification {

        @Test
        void twoClassClassification_spamVsHam() {
            // An email is either spam (30% prevalence) or ham (70%).
            // Spam emails contain "FREE" 80% of the time; ham only 5%.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("containsFree",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.80, 0.20},   // P(containsFree | spam)
                                                   {0.05, 0.95}})) // P(containsFree | ham)
                    .build();

            Map<String, Probability> result = classifier.classify(
                    Map.of("containsFree", "yes"));

            // Hand-computed: P(spam|FREE) = (0.3 × 0.8) / (0.3 × 0.8 + 0.7 × 0.05)
            //                             = 0.24 / 0.275 ≈ 0.873
            assertThat(result.get("spam").value())
                    .as("P(spam | contains FREE) ≈ 87.3%")
                    .isCloseTo(0.873, within(0.001));

            assertThat(result.get("ham").value())
                    .as("P(ham | contains FREE) ≈ 12.7%")
                    .isCloseTo(0.127, within(0.001));
        }

        @Test
        void priorsDominateWithNoFeatures() {
            // With no observed features, the classifier returns the priors.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("subject",
                            new FeatureLikelihood(
                                    List.of("urgent", "normal"),
                                    new double[][]{{0.6, 0.4},
                                                   {0.1, 0.9}}))
                    .build();

            Map<String, Probability> result = classifier.classify(Map.of());

            assertThat(result.get("spam").value())
                    .as("No evidence → returns prior P(spam)")
                    .isCloseTo(0.3, within(0.001));
        }

        @Test
        void posteriorsSumToOne() {
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("hasLink",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.7, 0.3},
                                                   {0.2, 0.8}}))
                    .build();

            Map<String, Probability> result = classifier.classify(
                    Map.of("hasLink", "yes"));

            double sum = result.values().stream()
                    .mapToDouble(Probability::value).sum();
            assertThat(sum).as("Posteriors must sum to 1.0")
                    .isCloseTo(1.0, within(1e-9));
        }

        @Test
        void classifyReturnsWinner() {
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("containsFree",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.80, 0.20},
                                                   {0.05, 0.95}}))
                    .build();

            String winner = classifier.classifyWinner(
                    Map.of("containsFree", "yes"));

            assertThat(winner).isEqualTo("spam");
        }
    }

    // ── Section 2: Multiple Features ───────────────────────────────

    @Nested
    class MultipleFeatures {

        @Test
        void multipleFeaturesCompoundEvidence() {
            // Real spam filters combine many signals: subject urgency,
            // link count, sender reputation, and word patterns.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("subjectUrgency",
                            new FeatureLikelihood(
                                    List.of("urgent", "normal"),
                                    new double[][]{{0.70, 0.30},
                                                   {0.05, 0.95}}))
                    .feature("linkCount",
                            new FeatureLikelihood(
                                    List.of("many", "few", "none"),
                                    new double[][]{{0.60, 0.30, 0.10},
                                                   {0.05, 0.25, 0.70}}))
                    .feature("senderReputation",
                            new FeatureLikelihood(
                                    List.of("unknown", "known"),
                                    new double[][]{{0.85, 0.15},
                                                   {0.20, 0.80}}))
                    .build();

            // All features scream "spam"
            Map<String, Probability> allSpammy = classifier.classify(Map.of(
                    "subjectUrgency", "urgent",
                    "linkCount", "many",
                    "senderReputation", "unknown"));

            // Only one feature says spam
            Map<String, Probability> mixedSignals = classifier.classify(Map.of(
                    "subjectUrgency", "urgent",
                    "linkCount", "none",
                    "senderReputation", "known"));

            assertThat(allSpammy.get("spam").value())
                    .as("All spam signals → very high spam probability")
                    .isGreaterThan(0.95);

            assertThat(mixedSignals.get("spam").value())
                    .as("Mixed signals → moderate spam probability")
                    .isLessThan(allSpammy.get("spam").value());
        }

        @Test
        void featureOrderDoesNotAffectResult() {
            // The naive independence assumption means feature order
            // doesn't matter — multiplication is commutative.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.4, 0.6)
                    .feature("f1",
                            new FeatureLikelihood(
                                    List.of("a", "b"),
                                    new double[][]{{0.8, 0.2},
                                                   {0.3, 0.7}}))
                    .feature("f2",
                            new FeatureLikelihood(
                                    List.of("x", "y"),
                                    new double[][]{{0.6, 0.4},
                                                   {0.1, 0.9}}))
                    .build();

            Map<String, Probability> r1 = classifier.classify(Map.of(
                    "f1", "a", "f2", "x"));
            Map<String, Probability> r2 = classifier.classify(Map.of(
                    "f2", "x", "f1", "a"));

            assertThat(r1.get("spam").value())
                    .isCloseTo(r2.get("spam").value(), within(1e-12));
        }
    }

    // ── Section 3: Handling Missing and Unknown Data ────────────────

    @Nested
    class MissingAndUnknownData {

        @Test
        void unknownFeatureNameIsIgnored() {
            // If a feature name isn't in the model, it's silently skipped.
            // This handles cases like new email metadata fields.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("hasLink",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.7, 0.3},
                                                   {0.2, 0.8}}))
                    .build();

            Map<String, Probability> result = classifier.classify(
                    Map.of("newUnknownFeature", "someValue"));

            assertThat(result.get("spam").value())
                    .as("Unknown feature → reverts to prior")
                    .isCloseTo(0.3, within(0.001));
        }

        @Test
        void unknownFeatureValueIsIgnored() {
            // If a feature value isn't in the likelihood table, skip it.
            // This handles unseen categories gracefully.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.5, 0.5)
                    .feature("language",
                            new FeatureLikelihood(
                                    List.of("english", "spanish"),
                                    new double[][]{{0.6, 0.4},
                                                   {0.5, 0.5}}))
                    .build();

            Map<String, Probability> result = classifier.classify(
                    Map.of("language", "klingon"));

            assertThat(result.get("spam").value())
                    .as("Unknown value → reverts to prior")
                    .isCloseTo(0.5, within(0.001));
        }

        @Test
        void partialFeaturesOnlyUsesKnownOnes() {
            // Real emails don't always have every feature. The classifier
            // should use whatever is available and ignore the rest.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.3, 0.7)
                    .feature("subject",
                            new FeatureLikelihood(
                                    List.of("urgent", "normal"),
                                    new double[][]{{0.7, 0.3},
                                                   {0.1, 0.9}}))
                    .feature("sender",
                            new FeatureLikelihood(
                                    List.of("unknown", "known"),
                                    new double[][]{{0.8, 0.2},
                                                   {0.2, 0.8}}))
                    .build();

            // Only provide subject, not sender
            Map<String, Probability> withSubject = classifier.classify(
                    Map.of("subject", "urgent"));

            // Provide both
            Map<String, Probability> withBoth = classifier.classify(Map.of(
                    "subject", "urgent", "sender", "unknown"));

            assertThat(withBoth.get("spam").value())
                    .as("Additional evidence strengthens classification")
                    .isGreaterThan(withSubject.get("spam").value());
        }
    }

    // ── Section 4: Multi-Class Classification ──────────────────────

    @Nested
    class MultiClassClassification {

        @Test
        void threeClassEmailRouting() {
            // Beyond spam/ham: route emails to inbox, promotions, or spam.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("inbox", "promotions", "spam")
                    .priors(0.5, 0.3, 0.2)
                    .feature("hasUnsubscribe",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.05, 0.95},   // inbox: rarely has unsubscribe
                                                   {0.90, 0.10},   // promotions: almost always
                                                   {0.60, 0.40}})) // spam: often
                    .feature("personalGreeting",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.80, 0.20},   // inbox: usually personal
                                                   {0.10, 0.90},   // promotions: generic
                                                   {0.05, 0.95}})) // spam: almost never
                    .build();

            // A personal email without unsubscribe → inbox
            Map<String, Probability> personal = classifier.classify(Map.of(
                    "hasUnsubscribe", "no", "personalGreeting", "yes"));
            assertThat(classifier.classifyWinner(
                    Map.of("hasUnsubscribe", "no", "personalGreeting", "yes")))
                    .isEqualTo("inbox");

            // Has unsubscribe, no greeting → promotions
            Map<String, Probability> promo = classifier.classify(Map.of(
                    "hasUnsubscribe", "yes", "personalGreeting", "no"));
            assertThat(promo.get("promotions").value())
                    .as("Unsubscribe + no greeting → likely promotions")
                    .isGreaterThan(promo.get("inbox").value());

            // All posteriors sum to 1
            double sum = personal.values().stream()
                    .mapToDouble(Probability::value).sum();
            assertThat(sum).isCloseTo(1.0, within(1e-9));
        }

        @Test
        void uniformPriorsUniformLikelihoods_equalPosteriors() {
            // When priors are equal and likelihoods are uniform,
            // all classes should have equal posterior probability.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("A", "B", "C")
                    .priors(1.0 / 3, 1.0 / 3, 1.0 / 3)
                    .feature("x",
                            new FeatureLikelihood(
                                    List.of("v1", "v2"),
                                    new double[][]{{0.5, 0.5},
                                                   {0.5, 0.5},
                                                   {0.5, 0.5}}))
                    .build();

            Map<String, Probability> result = classifier.classify(
                    Map.of("x", "v1"));

            assertThat(result.get("A").value())
                    .isCloseTo(1.0 / 3, within(1e-9));
            assertThat(result.get("B").value())
                    .isCloseTo(1.0 / 3, within(1e-9));
            assertThat(result.get("C").value())
                    .isCloseTo(1.0 / 3, within(1e-9));
        }
    }

    // ── Section 5: Numerical Stability ─────────────────────────────

    @Nested
    class NumericalStability {

        @Test
        void extremeLikelihoods_noUnderflow() {
            // When likelihoods are very small, naive multiplication
            // underflows to zero. Log-space computation prevents this.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("rare", "common")
                    .priors(0.001, 0.999)
                    .feature("f1",
                            new FeatureLikelihood(
                                    List.of("a", "b"),
                                    new double[][]{{0.999, 0.001},
                                                   {0.001, 0.999}}))
                    .feature("f2",
                            new FeatureLikelihood(
                                    List.of("x", "y"),
                                    new double[][]{{0.999, 0.001},
                                                   {0.001, 0.999}}))
                    .feature("f3",
                            new FeatureLikelihood(
                                    List.of("p", "q"),
                                    new double[][]{{0.999, 0.001},
                                                   {0.001, 0.999}}))
                    .build();

            Map<String, Probability> result = classifier.classify(Map.of(
                    "f1", "a", "f2", "x", "f3", "p"));

            assertThat(result.get("rare").value())
                    .as("Extreme likelihoods should not underflow")
                    .isGreaterThan(0.0)
                    .isLessThan(1.0);

            assertThat(Double.isNaN(result.get("rare").value())).isFalse();
            assertThat(Double.isNaN(result.get("common").value())).isFalse();
        }

        @Test
        void manyFeatures_stableComputation() {
            // With many features, log-space prevents the product from
            // collapsing to zero or infinity.
            var builder = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.5, 0.5);

            for (int i = 0; i < 50; i++) {
                builder.feature("f" + i,
                        new FeatureLikelihood(
                                List.of("a", "b"),
                                new double[][]{{0.9, 0.1},
                                               {0.1, 0.9}}));
            }
            var classifier = builder.build();

            Map<String, String> observations = new java.util.HashMap<>();
            for (int i = 0; i < 50; i++) {
                observations.put("f" + i, "a");
            }

            Map<String, Probability> result = classifier.classify(observations);

            assertThat(result.get("spam").value())
                    .as("50 features all pointing to spam → near certainty")
                    .isGreaterThan(0.999);
            assertThat(Double.isNaN(result.get("ham").value())).isFalse();
        }
    }

    // ── Section 6: Validation ──────────────────────────────────────

    @Nested
    class Validation {

        @Test
        void priorsMustSumToOne() {
            assertThatThrownBy(() ->
                    NaiveBayesClassifier.builder()
                            .outcomes("spam", "ham")
                            .priors(0.3, 0.3)
                            .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("sum to 1.0");
        }

        @Test
        void priorsMustBePositive() {
            assertThatThrownBy(() ->
                    NaiveBayesClassifier.builder()
                            .outcomes("spam", "ham")
                            .priors(0.0, 1.0)
                            .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("> 0.0");
        }

        @Test
        void featureLikelihoodRowsMustMatchOutcomes() {
            assertThatThrownBy(() ->
                    NaiveBayesClassifier.builder()
                            .outcomes("spam", "ham")
                            .priors(0.5, 0.5)
                            .feature("f",
                                    new FeatureLikelihood(
                                            List.of("a", "b"),
                                            new double[][]{{0.5, 0.5}})) // only 1 row, need 2
                            .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("likelihood rows");
        }

        @Test
        void likelihoodsMustBePositive() {
            assertThatThrownBy(() ->
                    new FeatureLikelihood(
                            List.of("a", "b"),
                            new double[][]{{0.0, 1.0},
                                           {0.5, 0.5}}))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("> 0.0");
        }

        @Test
        void outcomesMustHaveAtLeastTwo() {
            assertThatThrownBy(() ->
                    NaiveBayesClassifier.builder()
                            .outcomes("only_one")
                            .priors(1.0)
                            .build())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("at least 2");
        }
    }

    // ── Section 7: Real-World Scenario ─────────────────────────────

    @Nested
    class RealWorldScenario {

        @Test
        void fullSpamFilterPipeline() {
            // A realistic spam filter with 5 features.
            // We classify three emails and verify the results match
            // what a human reviewer would expect.
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.4, 0.6)
                    .feature("subjectTone",
                            new FeatureLikelihood(
                                    List.of("urgent", "casual", "formal"),
                                    new double[][]{{0.60, 0.15, 0.25},
                                                   {0.05, 0.45, 0.50}}))
                    .feature("bodyLinks",
                            new FeatureLikelihood(
                                    List.of("many", "few", "none"),
                                    new double[][]{{0.55, 0.35, 0.10},
                                                   {0.05, 0.30, 0.65}}))
                    .feature("senderKnown",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.10, 0.90},
                                                   {0.75, 0.25}}))
                    .feature("hasAttachment",
                            new FeatureLikelihood(
                                    List.of("yes", "no"),
                                    new double[][]{{0.40, 0.60},
                                                   {0.25, 0.75}}))
                    .feature("timeOfDay",
                            new FeatureLikelihood(
                                    List.of("business", "night"),
                                    new double[][]{{0.30, 0.70},
                                                   {0.80, 0.20}}))
                    .build();

            // Email 1: "URGENT! Click now!" from unknown sender at 3am
            Map<String, Probability> obvious = classifier.classify(Map.of(
                    "subjectTone", "urgent",
                    "bodyLinks", "many",
                    "senderKnown", "no",
                    "timeOfDay", "night"));
            assertThat(obvious.get("spam").value())
                    .as("Obviously spammy email")
                    .isGreaterThan(0.95);

            // Email 2: Formal business email from known sender
            Map<String, Probability> legit = classifier.classify(Map.of(
                    "subjectTone", "formal",
                    "bodyLinks", "none",
                    "senderKnown", "yes",
                    "timeOfDay", "business"));
            assertThat(legit.get("ham").value())
                    .as("Clearly legitimate email")
                    .isGreaterThan(0.95);

            // Email 3: Ambiguous — casual tone, one link, unknown sender
            Map<String, Probability> ambiguous = classifier.classify(Map.of(
                    "subjectTone", "casual",
                    "bodyLinks", "few",
                    "senderKnown", "no"));
            assertThat(ambiguous.get("spam").value())
                    .as("Ambiguous email — not overwhelmingly spam or ham")
                    .isBetween(0.2, 0.8);
        }

        @Test
        void handComputedBayesVerification() {
            // Single-feature, two-outcome case with hand-verified math.
            //
            // P(spam) = 0.4, P(ham) = 0.6
            // P(urgent | spam) = 0.9, P(urgent | ham) = 0.1
            //
            // P(spam | urgent) = P(urgent|spam)·P(spam) / P(urgent)
            //                  = (0.9 × 0.4) / (0.9 × 0.4 + 0.1 × 0.6)
            //                  = 0.36 / 0.42
            //                  = 6/7 ≈ 0.857143
            var classifier = NaiveBayesClassifier.builder()
                    .outcomes("spam", "ham")
                    .priors(0.4, 0.6)
                    .feature("tone",
                            new FeatureLikelihood(
                                    List.of("urgent", "calm"),
                                    new double[][]{{0.9, 0.1},
                                                   {0.1, 0.9}}))
                    .build();

            Map<String, Probability> result = classifier.classify(
                    Map.of("tone", "urgent"));

            assertThat(result.get("spam").value())
                    .as("Hand-computed P(spam | urgent) = 6/7")
                    .isCloseTo(6.0 / 7.0, within(1e-9));
        }
    }
}
