---
layout: post
title: "Extracting the Inference Engine"
date: 2026-12-19
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bayesian-inference, module-split, extraction, naive-bayes, dempster-shafer, pignistic-transform]
series: issue-668-bayesian-inference-algos
---

# Extracting the Inference Engine

Continues from [Uncertainty as a First-Class Expression](2026-12-18-mdp01-uncertainty-as-expression.md).

Yesterday was about design — whether a Bayesian inference engine belongs
in an expression language, and what it would look like if it did. Today
was about moving 22,000 lines of code from one repo to another and
making them work.

## The module split

The first decision was what stays in `mvel3-core` and what moves to the
new `mvel3-imperfect` module. The plan said five files stay — the fuzzy
types that the interpreter calls directly. We found three more during
the move: `FuzzyValue` calls `BlendOperator.eval()` and
`CompensatoryAndOperator.eval()` for its convenience methods, and
references `IntuitionisticFuzzy` for cross-type conversion. Moving those
three would have created a circular dependency. Eight files stayed; 35
moved.

The package stays `org.mvel3.imperfect` in both modules — a split
package across Maven modules. No JPMS `module-info.java` exists, so
this works on the classpath without issues. If JPMS ever matters, one
side gets renamed. Not today's problem.

![Module architecture](images/2026-12-19-module-split.svg)

The interesting question was what to do with the test files. Six TCK
tests and two shadow infrastructure tests import `CertaintyFactor` and
`Probability` — types that moved. Maven doesn't support circular
test-scoped dependencies, so these tests had to move too. We added a
`test-jar` to `mvel3-core` so the TCK test utilities (`DualModeTest`,
`ExecutionMode`) are available across modules.

## The extraction

CaseHub's `inference-bayes` module is 111 source files and 67 test
files. The extraction was mechanical — a Python script that copies,
renames packages (`io.quarkmind.inference.bayes` →
`org.mvel3.imperfect.bayes`), and fixes the `setLikelyhood` spelling
that's persisted since the original Drools/KIE codebase. The
interesting bits were the compatibility fixes.

CaseHub runs on Java 21. MVEL3 targets Java 17. Two constructs needed
downgrading: `Thread.ofVirtual()` became `new Thread()` with
`setDaemon(true)`, and a pattern-matching switch in `BayesModelProxy`
became an `instanceof` chain. The virtual thread downgrade is worth
noting — the junction tree's parallel distribution creates one thread
per child separator, and the branching factor is typically 2–5. Platform
threads are heavier, but the count per propagation is bounded. No
performance issue in practice.

Jackson annotations came off `CptSpec`. The original sealed interface
used `@JsonTypeInfo` and `@JsonSubTypes` for JSON serialization — MVEL3
has no Jackson dependency, and shouldn't. The serialization concern
belongs in the consumer layer.

After the extraction: 1043 tests passing, zero failures.

## SPI interfaces

The design spec called for SPI interfaces where multiple algorithms
genuinely compete. The existing code has `ParameterLearner`,
`StructureLearner`, and `CausalEngine` as static utility classes. I
didn't want to break the existing API, so each class now exposes a
static `SPI` field — an anonymous implementation that delegates to the
static methods.

```java
public static final CausalReasoner SPI = new CausalReasoner() {
    @Override
    public BayesInstance<?> intervene(BayesNetwork net, String var, String state) {
        return CausalEngine.intervene(net, var, state);
    }
    // ...
};
```

The more visible addition is `InferenceEngine`, which `BayesInstance`
implements directly. It wraps the low-level `marginalize()` /
`getDistribution()` dance into something that returns MVEL3's native
`Probability` type:

```java
Probability p = instance.posterior("Disease", 0);
Map<String, Probability> all = instance.posteriors("Disease");
String best = instance.hypothesis("Disease");
```

This is the bridge between the BJT engine and MVEL3's shadow
architecture. A `BayesInstance` can now produce `Probability` values
that feed directly into shadow properties — the dual materialisation
path from yesterday's design spec.

## The tutorial gap

The extracted CaseHub tests verify correctness. Variable names like
`var_0` and `var_1`, fixture builders that create chain topologies,
separator normalisation tests — all important for regression, but they
teach nothing about the API.

The BJT engine has features most users won't discover from the Javadoc:
multi-agent network composition, hypothesis tracking with elimination
thresholds, causal do-calculus with counterfactual analysis, influence
diagrams with utility nodes, and structure learning from raw data. Each
of these needs a worked example that explains the concept through the
API, not just exercises it.

We wrote six tutorial test classes, each themed around a real-world
scenario:

| Test class | Theme | What it teaches |
|---|---|---|
| BayesInferenceTutorialTest | Emergency medicine | Building networks, evidence, iterative updating |
| CausalReasoningTutorialTest | Epidemiology | Observation vs intervention, counterfactuals |
| MultiAgentTutorialTest | Intelligence analysis | Composing networks across agents |
| HypothesisTrackingTutorialTest | Criminal investigation | Tracking and eliminating competing hypotheses |
| InfluenceDiagramTutorialTest | Business strategy | Decision nodes, utility, optimal policy |
| NetworkLearningTutorialTest | Manufacturing QC | Learning structure and parameters from data |

The criminal investigation tests are probably the most revealing. A
`HypothesisTracker` takes a `NetworkComposition` and a set of named
hypotheses with prior weights. Each `observe()` call feeds evidence,
shifts weights, and can eliminate hypotheses that drop below a
threshold. The test reads like a detective procedural:

```java
tracker.observeHard("forensics", "DNA", "match_suspect_a");
assertThat(result.leader()).isEqualTo("Suspect A");
assertThat(result.viable()).doesNotContain("Suspect C");
```

A developer reading that test knows exactly what `HypothesisTracker`
does and how to use it, without reading a word of documentation.

## The Naive Bayes classifier

CaseHub's RAS runtime has a `NaiveBayesGanglion` — a Naive Bayes
classifier wrapped in CloudEvent handling, state store persistence,
Micrometer metrics, and signal thresholding. The math buried inside it
is clean: initialise log-priors, accumulate log-likelihoods per observed
feature, log-sum-exp normalise.

The extraction stripped everything CaseHub-specific and produced a
`NaiveBayesClassifier` with a builder API:

```java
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
// result.get("spam").value() ≈ 0.873
```

All computation happens in log space — the same `normalizeLogPosteriors`
method that CaseHub uses, which prevents underflow when you're
multiplying 50 small probabilities together. Unknown features and unknown
feature values are silently skipped, matching the original behaviour.
`classify()` returns `Map<String, Probability>`, keeping it in the
MVEL3 type system.

## The Dempster-Shafer bridge

The inference engine takes probability distributions as evidence. But
MVEL3's uncertainty types include `MassFunction` — Dempster-Shafer mass
functions that represent a richer kind of uncertainty where evidence can
support subsets of hypotheses, not just individual ones.

The pignistic probability transform bridges these worlds. For each
hypothesis *x*, it redistributes each focal element's mass proportionally:

BetP(x) = Σ [ m(A) / |A| ] for all focal elements A containing x

A sensor that says "60% flu, 10% cold, 30% don't know" produces
pignistic probabilities of 0.7, 0.2, 0.1 — the ignorance mass splits
equally across all three diseases.

```java
MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.6,
    EnumSet.of(Disease.COLD), 0.1));
// 30% remainder assigned to full frame {FLU, COLD, ALLERGY}

double[] betP = sensor.toPignisticDistribution(Disease.values());
// betP = [0.7, 0.2, 0.1]

model.setEvidence("Diagnosis", sensor, Disease.values());
```

The convenience method on `BayesInstance` does the transform internally.
Two sensors can be combined with Dempster's rule first — reinforcing
evidence sharpens the pignistic distribution, while discounting weakens
it — then the combined result feeds into the junction tree as a single
likelihood.

## The expression-language integration

The final piece was verifying that all these APIs work correctly when
called from MVEL expressions — not just from Java test code. The TCK
tests run every scenario in both compiled (transpiler → javac →
bytecode) and interpreted modes, verifying type resolution and method
dispatch across the full pipeline.

The causal intervention test is the most interesting. It builds a
confounded network — genetics affects both smoking behaviour and cancer
risk — then compares observational P(Cancer | Smoking=yes) with
interventional P(Cancer | do(Smoking=yes)). The observational query
overestimates the risk because it selects for high-risk genetics. The
do-calculus query severs that confounder. Both queries run as MVEL
expressions, and the COMPILED/INTERPRETED parameterisation confirms they
produce identical results.

## What's next

The MVEL3-side extraction is complete. CaseHub still has its own copy
of the BJT engine — issue #692 captures the work to swap CaseHub's
`inference-bayes` module over to `mvel3-imperfect` as a dependency. That
requires a published MVEL3 alpha, so it waits.

The more interesting question is what having an expression-level
inference engine opens up. A Drools rule can now build a Bayesian
network, observe evidence from working memory facts, query posteriors as
`Probability` values that flow into shadow properties — all within the
expression language. The junction tree becomes infrastructure, not a
library you wire up externally.
