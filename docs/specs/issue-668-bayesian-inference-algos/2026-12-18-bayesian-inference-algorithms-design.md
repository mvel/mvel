# Bayesian Inference Algorithms — Junction Tree and Naive Bayes

**Issue:** mvel/mvel#668
**Parent:** mvel/mvel#611 (imperfect reasoning operators)
**Depends on:** #655 (MassFunction), #656 (bayes operator)
**Decisions:** `decisions.md` (D1–D12)

## Summary

Extract the Junction Tree Bayesian inference engine from CaseHub
(`neocortex/inference-bayes`) and the Naive Bayes classifier from CaseHub
(`ras/runtime`) into MVEL3 as first-class inference engines. Create a new
`mvel3-imperfect` Maven module housing all imperfect reasoning — both the
existing types (`Probability`, `MassFunction`, `Belief`, fuzzy, etc.) and the
new inference engines. The BJT adopts MVEL3's existing types (no duplication)
and is designed around SPIs with pluggable implementations.

Validated by updating CaseHub to consume MVEL3's versions — both repos
compile and tests pass in the same pass.

## Architectural Context

### Current state

```
mvel3-core (single module)
  └── org.mvel3.imperfect      ← Probability, MassFunction, Belief, fuzzy types, operators
  └── org.mvel3.shadow          ← @ShadowDimension, ShadowSchema
  └── org.mvel3.operator        ← @InfixOperator framework
  └── org.mvel3.transpiler      ← OverloadRewriter, CoerceRewriter

casehub/neocortex/inference-bayes (standalone module, zero CaseHub deps)
  └── io.quarkmind.inference.bayes   ← BJT engine (~100 source files)
  └── io.quarkmind.perception        ← Evidence fusion engines

casehub/ras/runtime
  └── io.casehub.ras.runtime         ← NaiveBayesGanglion (classifier wrapped in RAS wiring)
```

### Target state

```
mvel3-core
  └── org.mvel3.shadow          ← @ShadowDimension, ShadowSchema (dimensions[] only, no hardcoded types)
  └── org.mvel3.operator        ← @InfixOperator framework
  └── org.mvel3.transpiler      ← OverloadRewriter, CoerceRewriter
  └── org.mvel3.spi             ← FuzzySetProvider, ImperfectModuleRegistrar (ServiceLoader SPIs)
  └── org.mvel3.imperfect       ← FuzzyOps, FuzzyValue, MembershipFunction (types + ops that stay in core)

mvel3-imperfect (new module, depends on mvel3-core)
  └── org.mvel3.imperfect                    ← Probability, MassFunction, Belief, fuzzy implementations
  └── org.mvel3.imperfect.bayes              ← BJT engine + multi-agent composition (all ~107 source files)
  └── org.mvel3.imperfect.bayes.graph        ← Graph library (internal)
  └── org.mvel3.imperfect.bayes.bitmask      ← OpenBitSet, BitMask, LongBitMask (internal)
  └── org.mvel3.imperfect.bayes.perception   ← EvidenceFusionEngine, TemporalEvidenceFusionEngine
  └── org.mvel3.imperfect.bayes.naive        ← Naive Bayes classifier

casehub/neocortex/inference-bayes → depends on mvel3-imperfect (shrinks to empty after extraction)

casehub/ras/runtime → depends on mvel3-imperfect (consumer)
  └── io.casehub.ras.runtime           ← NaiveBayesGanglion (RAS wiring around MVEL3 classifier)
```

## Design Decisions Summary

| # | Decision | Choice |
|---|----------|--------|
| D1 | Extraction scope | Full BJT + NB; everything moves except agent-specific wiring |
| D2 | Type adoption | BJT adopts MVEL3's Probability, MassFunction, etc. — no duplication |
| D3 | Multi-agent composition | Full move — zero agent-framework deps confirmed; CaseHub `inference-bayes` shrinks to empty |
| D4 | Validation strategy | Dual-repo — migrate and update CaseHub to consume MVEL3 in same pass |
| D5 | Module structure | New `mvel3-imperfect` module for all imperfect reasoning |
| D6 | Core coupling fix | FuzzyOps stays in core; @Imperfect drops boolean shortcuts; ShadowSchema uses dimensions[] only |
| D7 | SPI-first architecture | Entire engine designed around SPIs and hook points (revised by D10) |
| D8 | Package structure | `org.mvel3.imperfect.bayes` sub-package of imperfect domain |
| D9 | Integration model | Dual materialization via shadows — no new MVEL syntax |
| D10 | SPI scope — targeted | Only `InferenceEngine`, `StructureLearnerSpi`, `ParameterLearnerSpi` are SPIs; everything else concrete |
| D11 | Module initialization | `ServiceLoader`-based `ImperfectModuleRegistrar` SPI for operator/dimension registration |
| D12 | FuzzySetProvider relocation | Move from `org.mvel3.imperfect` to `org.mvel3.spi` in `mvel3-core` |

## What Moves to MVEL3

### Junction Tree Engine (~107 source files, ~7,500+ lines)

| Area | Key Classes | Lines | SPI Interface |
|------|------------|-------|---------------|
| Core data model | `BayesVariable`, `BayesVariableState`, `BayesNetwork`, `VariableSpec`, `CptSpec`, `Variable`, `Evidence`, `EvidenceInfluence` | ~350 | — |
| JT construction | `JunctionTreeBuilder`, `JunctionTree`, `JunctionTreeClique`, `JunctionTreeSeparator`, `SeparatorState`, `SeparatorSet`, `CliqueState`, `CliqueBitSet`, `EliminationCandidate` | ~650 | — |
| Inference engine | `BayesInstance` (1,443), `BayesAbsorption`, `BayesProjection`, `PotentialMultiplier`, `Marginalizer`, `LogSpace`, `MaxProjection`, `BayesLikelyhood`, `MapAssignment` | ~2,000 | `InferenceEngine` |
| Builder API | `BayesNetworkBuilder` (497), `NoisyOrExpander`, `NoisyMaxExpander`, `ParentInfluence`, `NoisyMaxParent` | ~700 | — (concrete) |
| Graph library | `Graph`, `GraphNode`, `Edge`, `GraphImpl`, `GraphNodeImpl`, `EdgeImpl`, `ListGraphStore`, `MapGraphStore`, `GraphStore`, `Direction` | ~500 | — (internal) |
| Bitmask | `OpenBitSet` (1,286), `BitMask`, `BitMaskUtil`, `LongBitMask` | ~1,500 | — (internal) |
| Causal inference | `CausalEngine` (185), `CounterfactualResult` | ~210 | — (concrete) |
| Influence diagrams | `InfluenceDiagram`, `InfluenceDiagramEngine` (332), `UtilityNode`, `PolicyResult` | ~450 | — (concrete) |
| Parameter learning | `ParameterLearner` (205), `HypothesisPriorLearner`, `OnlineParameterUpdater` | ~400 | `ParameterLearnerSpi` |
| Structure learning | `StructureLearner` (34), `PcAlgorithm`, `HillClimbingSearch`, `IndependenceTest` (248), `StructuralConstraints`, `StructuralConflict`, `StructureResult`, `ContingencyTable`, `GammaFunction` | ~600 | `StructureLearnerSpi` |
| Calibration | `CalibrationDiagnostics` (122), `CalibrationReport`, `CalibrationBin`, `CalibrationCurve`, `FoldSplitter` | ~250 | — (concrete) |
| Model validation | `ModelValidator`, `ModelComparison`, `ModelScore`, `ModelSelector`, `BayesModelProxy`, `ValidationResult`, `BayesStats` | ~400 | — |
| Explanation | `ExplanationEngine`, `ExplanationTrace` | ~100 | — (concrete) |
| Evidence fusion | `EvidenceFusionEngine` | ~100 | — (convenience facade) |
| Temporal fusion | `TemporalEvidenceFusionEngine` | ~200 | — (concrete) |
| Multi-agent composition | `MultiAgentBuilder` (227), `MultiAgentInstance`, `MultiAgentComposition`, `CompositionInstance` (209), `CompositionBuilder`, `NetworkComposition`, `NetworkSlot`, `NetworkLink`, `CompositionStats`, `TransferMode`, `ConflictPolicy`, `ConflictType` | ~700 | — (concrete, full move) |
| Multi-hypothesis tracking | `HypothesisTracker` (374), `HypothesisDefinition`, `HypothesisStatus`, `TrackerSnapshot` | ~450 | — |
| Structural mutation | `NetworkMutation` (116), `StructuralChangeResult`, `NetworkSpec`, `EdgeSpec`, `EdgeResolution`, `EdgeProvenance`, `SpecStatus`, `StructureDiagnostics`, `StructureReconciler`, `ReconciliationResult` | ~500 | — |
| Listeners | `PassMessageListener`, `GlobalUpdateListener` | ~56 | — (existing hook interfaces) |
| Divergence metrics | `Divergences`, `BeliefDivergence`, `ObservationResult` | ~100 | — |

### Naive Bayes Classifier (~90 lines portable)

| Class | Lines | Notes |
|-------|-------|-------|
| `NaiveBayesClassifier` | ~50 | Core math: log-prior + log-likelihoods → log-sum-exp normalization |
| `FeatureLikelihood` | ~36 | Likelihood table with Laplace smoothing validation |
| `SignalMapping` | ~47 | Threshold mapping: outcome → detected/weak/anti signals |

Extracted from `NaiveBayesGanglion` (197 lines). The classifier math is ~20 lines;
the rest is RAS wiring (CloudEvent, GanglionStateStore, Micrometer metrics,
FeedbackState) which stays in CaseHub.

## What Stays in CaseHub

| Area | Why |
|------|-----|
| `NaiveBayesGanglion` (RAS wiring) | CloudEvent extraction, GanglionStateStore, Micrometer metrics, FeedbackState — all RAS-specific. Wraps MVEL3's `NaiveBayesClassifier` |
| `NaiveBayesFeatureExtractor` | Functional interface coupled to CloudEvent |
| `NaiveBayesConfig` (partial) | CompiledExpression templates, outcome evidence wiring — RAS-specific. Classifier config moves |

`MultiAgentBuilder`, `MultiAgentInstance`, `MultiAgentComposition`, `NetworkComposition`,
`NetworkSlot`, and `NetworkLink` have zero agent-framework dependencies — imports are
`java.util.*` and other `io.quarkmind.inference.bayes` classes. They move wholesale to
`org.mvel3.imperfect.bayes`. CaseHub's `inference-bayes` module shrinks to empty after
the extraction.

## SPI Architecture

### Key interfaces (D7, scoped by D10)

SPI interfaces only where multiple algorithm implementations are genuinely useful.
Everything else is concrete — an interface can be extracted later if a second
implementation appears.

Existing concrete classes are renamed to `Default*` to disambiguate from the new
SPI interfaces (e.g., `StructureLearner` → `DefaultStructureLearner` implementing
`StructureLearnerSpi`).

SPI signatures match the actual implementations: `String` state values (not `Integer`
state indices), and return types that match the existing code.

```java
// Core inference — JT vs Variable Elimination vs loopy BP
public interface InferenceEngine<T> {
    void setHardEvidence(String variable, String state);
    void setLikelihood(String variable, double[] distribution);  // renamed from setLikelyhood
    void clearEvidence(String variable);
    void globalUpdate();
    Probability posterior(String variable, int stateIndex);
    double[] distribution(String variable);
    String hypothesis(String variable);  // winning state name
}

// Structure learning — PC vs hill climbing vs exact search
public interface StructureLearnerSpi {
    StructureResult learnStructure(List<Map<String, String>> data, List<String> variables,
                                   StructuralConstraints constraints);
}

// Parameter learning — MLE vs Bayesian (Dirichlet) vs gradient
public interface ParameterLearnerSpi {
    BayesNetwork fit(BayesNetwork structure, List<Map<String, String>> observations, double alpha);
}
```

#### Module initialization SPI (D11)

```java
// In mvel3-core: org.mvel3.spi
public interface ImperfectModuleRegistrar {
    void register(ImperfectRegistry registry);
}

// mvel3-imperfect provides implementation, discovered via ServiceLoader at startup.
// Registers operators, shadow dimensions, type mappings (e.g., @Imperfect dimension
// shortcuts → concrete classes). Without this, operators from mvel3-imperfect won't
// be discovered by the expression engine in mvel3-core after the module split.
```

#### Concrete (not SPI per D10)

| Component | Reason |
|-----------|--------|
| `CausalEngine` | Static utility class; single implementation |
| `CalibrationDiagnostics` | One standard algorithm |
| `CompositionInstance` | Full move, no SPI boundary needed (D3) |
| `ExplanationEngine` | Format-only, not algorithmic |
| `EvidenceFusionEngine` | Convenience facade |
| Graph library | Internal |

### Hook points

#### Existing interfaces (move as-is from CaseHub)

```java
// Message passing listener — three-phase: before projection, after projection, after absorption
// (NOT collect/distribute — those are the high-level JT algorithm phases)
public interface PassMessageListener {
    void beforeProjectAndAbsorb(JunctionTreeClique sourceNode, JunctionTreeSeparator sep,
                                JunctionTreeClique targetNode, double[] oldSeparatorPotentials);
    void afterProject(JunctionTreeClique sourceNode, JunctionTreeSeparator sep,
                      JunctionTreeClique targetNode, double[] oldSeparatorPotentials);
    void afterAbsorb(JunctionTreeClique sourceNode, JunctionTreeSeparator sep,
                     JunctionTreeClique targetNode, double[] oldSeparatorPotentials);
}

// Global update listener — wired into BayesInstance as a field
public interface GlobalUpdateListener {
    void beforeGlobalUpdate(CliqueState clique);
    void afterGlobalUpdate(CliqueState clique);
}
```

#### Proposed new interfaces (created during extraction)

```java
// Evidence listener — new, for Drools integration adapter (#690)
public interface EvidenceListener {
    void onEvidenceSet(String variable, int stateIndex);
    void onEvidenceRetracted(String variable);
}

// Structural mutation listener — new, for dynamic network modification
public interface StructuralChangeListener {
    void onVariableAdded(BayesVariable<?> variable);
    void onVariableRemoved(String variableName);
    void onEdgeAdded(String parent, String child);
    void onEdgeRemoved(String parent, String child);
}
```

## Integration Model: BJT ↔ Shadow Architecture

### Dual materialization

The BJT is a **stateful inference engine** — not a value type, not an expression
operand. When inference runs, each marginalized variable produces two outputs:

1. **Crisp property value** — the winning hypothesis (via `toHypothesis()`)
2. **Shadow probability** — the probability behind that crisp decision

```
patient.disease     → "flu"              (crisp — normal code sees this)
patient.disease#prob → Probability(0.85)  (shadow — imperfect reasoning sees this)
```

The crisp world and the imperfect world coexist on the same property. This is
the fundamental shadow architecture: every domain property has a visible crisp
value and an underlying imperfect landscape.

### Three-layer architecture

```
Evidence sources → [input bridges] → BJT engine → [dual output] → Domain objects → MVEL expressions
                                                       ↓                 ↓
                                                   crisp value      shadow property
                                                   toHypothesis()   Probability / IntervalProbability
```

### BJT OUTPUTS → Shadow properties

| Output | Imperfect Type | Access | Example |
|--------|---------------|--------|---------|
| Winning hypothesis | crisp property | `patient.disease` | `"flu"` |
| Marginalized posterior | `Probability` | `patient.disease#prob` | `Probability(0.85)` |
| Sensitivity range | `IntervalProbability` | sensitivity API | `[0.82, 0.88]` |
| Binary posterior | `Belief` | conversion | `Belief.dogmatic(Probability(0.85))` |
| Knowledge quality | `EpistemicState` | `patient.disease#ep` | entropy-based mapping |

### Evidence INPUTS → BJT via bridges

| Source | Imperfect Type | Use case |
|--------|---------------|----------|
| DS sensor fusion | `MassFunction` | Combine sensors with `+`, feed to BJT |
| Expert certainty | `CertaintyFactor` | MYCIN-style → Bayesian evidence |
| Opinion fusion | `SubjectiveOpinion` | Fused opinions → `toProbability()` → BJT evidence |
| Fuzzy observation | `FuzzyValue` | Defuzzified value as soft evidence |

### Expression-level consumption

Existing operators work directly on BJT-produced shadows:

```mvel
// Crisp access — normal code
var diagnosis = patient.disease;              // "flu"

// Shadow access — imperfect reasoning
var pFlu = patient.disease#prob;              // Probability(0.85)

// Algebraic update with new evidence
var updated = patient.disease#prob bayes 10.0;

// Rule condition — shadow comparison
patient.disease#prob > 0.5#probability

// DS evidence combination before feeding to BJT
var combined = sensor1.reading#ds + sensor2.reading#ds;

// Discount by source reliability
patient.disease#prob discount 0.7

// Epistemic quality check
patient.disease#ep.known > 0.8
```

### Why BJT needs no MVEL syntax

The BJT populates the same shadow properties that the existing imperfect type
system already knows how to consume. No new grammar, no new operators, no new
hash-tag modifiers. The user story is:

1. Construct a BN via Java builder API (or configuration)
2. Map BN variables to domain object properties
3. Set evidence (from sensors, rules, user input)
4. Run inference → posteriors materialize as crisp values AND shadow probabilities
5. MVEL expressions / Drools rules consume the shadows algebraically

### Posteriors API

`BayesInstance` currently returns `double[]` distributions. After extraction:

```java
// Probability-returning public API
Probability pFlu = instance.posterior("Disease", 0);
Map<String, Probability> dist = instance.posteriors("Disease");

// Crisp hypothesis
String diagnosis = instance.hypothesis("Disease"); // winning state name

// Internal double[] preserved for performance-sensitive paths
double[] raw = instance.distribution("Disease");
```

Both APIs live on the `InferenceEngine` SPI interface.

### MassFunction → Evidence bridge

`MassFunction` (Dempster-Shafer) can feed soft evidence into the BJT via
`setLikelihood(String, double[])`. The bridge converts DS mass assignments to a
probability distribution using the pignistic transformation, then passes the result
as a likelihood distribution.

**New API added during extraction:** `MassFunction.toPignisticDistribution(T[] frameElements)`
does not exist on `MassFunction` today — it is added as part of this design. The
method implements the pignistic transformation BetP:

    BetP(A) = Σ_{B⊇{A}} m(B) · 1/|B| · 1/(1 - m(∅))

where m(B) is the mass assigned to focal element B, and the sum runs over all
focal elements containing A. Returns a `double[]` aligned with the frame elements
array, suitable for passing directly to `setLikelihood()`.

```java
// Signature (new method on MassFunction<T>)
public double[] toPignisticDistribution(T[] frameElements)

// Usage: DS evidence from sensor fusion
MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
    EnumSet.of(FLU), 0.6,
    EnumSet.of(COLD, ALLERGY), 0.3));

// Convert to likelihood distribution and enter into BJT
double[] likelihood = sensor.toPignisticDistribution(Disease.values());
instance.setLikelihood("Disease", likelihood);
```

The BJT's `setLikelihood()` enters the distribution via likelihood weighting
(virtual evidence) — identical to the existing `setLikelyhood()` method
(renamed to fix the typo during extraction).

### Shadow wiring

`BayesInstance` itself is not a shadow dimension — it's an engine, not a value.
Its outputs (`Probability` values) land on shadows via the existing
`@ShadowDimension` on `Probability`. The variable-to-property mapping is the
integration point, not new shadow infrastructure.

## bayes() Operator (#656) Relationship

The `bayes()` operator (issue #656) handles closed-form conditional probability
P(A|B) for the independent, two-variable case — `Probability.bayes(prior,
likelihood, evidence)`. It does not query a BJT. The BJT handles full network
inference over correlated multi-variable networks.

These are complementary, not overlapping:
- Use `bayes()` for a single Bayesian update with known prior and likelihood.
- Use `BayesNetworkBuilder` + `BayesInstance` for full network inference.

A hash-tag operator surfacing BJT posteriors (e.g., `fluProb#posterior`) is not
specified in this issue and can be addressed as a follow-on.

## Core Coupling Fix (D6)

### Current coupling (5 points)

1. `InterpretedEvaluator.java` — imports `FuzzySetProvider`
2. `EvalContext.java` — imports `FuzzySetProvider`
3. `TranspilerContext.java:259-270` — `FuzzySetProvider.class.isAssignableFrom()`
4. `Mvel3InterpreterVisitor.java:1242-1301` — `FuzzySetProvider`, `FuzzyOps` dispatch
5. `ShadowSchema.java:3-4` — imports `CertaintyFactor`, `Probability`

### Fix

1. **FuzzySetProvider** — relocates from `org.mvel3.imperfect` to `org.mvel3.spi`
   in `mvel3-core` (D12). It's already an interface. Update all 6 referencing
   files in core (`TranspilerContext`, `Mvel3InterpreterVisitor`, `InterpretedEvaluator`,
   `EvalContext`, `MVELToJavaRewriter`, `MVELTranspiler`).

   **FuzzyOps, FuzzyValue, MembershipFunction** — stay in `org.mvel3.imperfect`
   in `mvel3-core`. `FuzzyOps.evaluate()` only depends on `FuzzySetProvider`,
   `MembershipFunction`, `Quantity`, and `UnitType` — all core types. Moving
   `FuzzyOps` to `mvel3-imperfect` would create a circular dependency since the
   interpreter in `mvel3-core` calls `FuzzyOps.evaluate()` directly at lines 1250,
   1252, and 1301 of `Mvel3InterpreterVisitor`. Concrete membership function
   implementations (`GaussianMembership`, `TrapezoidalMembership`, etc.) move to
   `mvel3-imperfect`; the abstractions and dispatch stay in core.
   Coupling points 1–4 require only the import path update for `FuzzySetProvider`.

2. **ShadowSchema** — coupling point 5 (`ShadowSchema.resolveDimensions()`)
   hardcodes `CertaintyFactor.class` and `Probability.class` via the `certainty()`
   and `probability()` boolean shortcuts on `@Imperfect`. Moving these types to
   `mvel3-imperfect` would break the core compile.

   Fix: remove the `certainty()` and `probability()` shortcut elements from
   `@Imperfect`. `@Imperfect` already has a `dimensions()` element
   (`Class<?>[] dimensions() default {}`). All usages migrate to
   `@Imperfect(dimensions = {CertaintyFactor.class})` or
   `@Imperfect(dimensions = {Probability.class})`. `ShadowSchema.resolveDimensions()`
   removes the two hardcoded `if` blocks and processes only `annotation.dimensions()`.

   This is a breaking annotation API change. Affected: 7 test files
   (`ShadowSchemaTest`, `ShadowRegistryTest`, `ShadowCompanionTest`). Migration is
   mechanical — documented as a Phase 1 migration step.

## Maven Module Setup

### `mvel3-imperfect/pom.xml`

```xml
<artifactId>mvel3-imperfect</artifactId>
<name>MVEL3 Imperfect Reasoning</name>

<dependencies>
    <dependency>
        <groupId>org.mvel</groupId>
        <artifactId>mvel3-core</artifactId>
    </dependency>
</dependencies>
```

No external dependencies. The CaseHub inference-bayes module has zero external
runtime deps. `CptSpec` Jackson annotations (`@JsonTypeInfo`, `@JsonSubTypes`) are
dropped — `CptSpec` becomes a pure sealed Java interface with no serialization
framework dependency. Consumers needing JSON deserialization of `CptSpec` apply a
Jackson mixin rather than annotating the type directly:

```java
// Consumer-side mixin (e.g., in CaseHub)
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = CptSpec.DirectCpt.class, name = "direct"),
    @JsonSubTypes.Type(value = CptSpec.NoisyOr.class, name = "noisy_or"),
    @JsonSubTypes.Type(value = CptSpec.Uniform.class, name = "uniform"),
    @JsonSubTypes.Type(value = CptSpec.NoisyMax.class, name = "noisy_max")
})
public abstract class CptSpecMixin {}

// Register: mapper.addMixIn(CptSpec.class, CptSpecMixin.class);
```

### Parent POM update

Add `mvel3-imperfect` to `<modules>` in the parent POM. `mvel3-core` gains no
new dependencies.

### CaseHub dependency update

```xml
<!-- neocortex/inference-bayes/pom.xml -->
<dependency>
    <groupId>org.mvel</groupId>
    <artifactId>mvel3-imperfect</artifactId>
    <version>${mvel3.version}</version>
</dependency>
```

CaseHub's `inference-bayes` module shrinks to empty after extraction — all source
moves to `mvel3-imperfect`.

## NB Classifier Design

### Core class

```java
package org.mvel3.imperfect.bayes.naive;

public class NaiveBayesClassifier {
    private final String[] outcomes;
    private final double[] logPriors;
    private final Map<String, FeatureLikelihood> features;

    public Map<String, Probability> classify(Map<String, String> featureValues) {
        // log-prior + sum of log-likelihoods per outcome
        // log-sum-exp normalization
        // return Probability per outcome
    }
}
```

### FeatureLikelihood (moves as-is)

Likelihood table: feature values × outcomes with Laplace smoothing. Pure math,
no dependencies.

### SignalMapping (moves as-is)

Threshold mapping: target outcome → signal strength (detected/weak/anti). Pure
config, no dependencies.

## Testing Strategy

### MVEL3 side

1. **Unit tests for BJT** — port existing CaseHub `inference-bayes` test suite
   (~80 test files). Adapt imports from `io.quarkmind` to `org.mvel3.imperfect.bayes`.
   Adapt `double[]` assertions to `Probability` assertions where APIs changed.

2. **Unit tests for NB** — port the portable parts of CaseHub's NB tests. RAS-specific
   tests (CloudEvent, GanglionStateStore) stay in CaseHub.

3. **TCK tests** — new tests in `ImperfectReasoningTest` or a dedicated
   `BayesInferenceTest` for end-to-end MVEL expressions that construct BNs,
   set evidence, and query posteriors in both compiled and interpreted modes.

4. **SPI contract tests** — verify that the reference implementations satisfy the
   SPI interfaces.

### CaseHub side

1. **Existing test suite** — must pass unchanged (modulo import changes) after
   switching to MVEL3's versions. This is the primary validation.

2. **Multi-agent tests** — verify that the agent-specific code (staying in CaseHub)
   works with MVEL3's composition SPI.

## Implementation Breakdown

### Phase 1: Module split + coupling fix

1. Create `mvel3-imperfect` module with POM
2. Move all `org.mvel3.imperfect` classes from `mvel3-core` to `mvel3-imperfect`,
   except `FuzzyOps`, `FuzzyValue`, `MembershipFunction` which stay in `org.mvel3.imperfect` in core
3. Relocate `FuzzySetProvider` from `org.mvel3.imperfect` to `org.mvel3.spi` in
   `mvel3-core` (D12). Update all 6 referencing files in core.
4. Create `ImperfectModuleRegistrar` SPI in `org.mvel3.spi` (D11). Add
   `ServiceLoader` discovery in core startup. Create implementation in `mvel3-imperfect`
   that registers operators, shadow dimensions, and type mappings.
5. Fix coupling point 5: remove `certainty()`/`probability()` from `@Imperfect`,
   update `ShadowSchema.resolveDimensions()`, migrate 7 test files
6. Verify `mvel3-core` and `mvel3-imperfect` compile independently
7. Run existing test suite — all tests pass

### Phase 2: BJT extraction

1. Copy `inference-bayes` source (~107 files) to `org.mvel3.imperfect.bayes`
2. Package rename: `io.quarkmind.inference.bayes` → `org.mvel3.imperfect.bayes`,
   `io.quarkmind.perception` → `org.mvel3.imperfect.bayes.perception`
3. Fix `setLikelyhood` → `setLikelihood`, `BayesLikelyhood` → `BayesLikelihood` throughout
4. Type adoption: add `Probability`-returning methods alongside `double[]` APIs
5. Make `BayesVariable` immutable: remove `setProbabilityTable()` and `setGiven()`,
   use copy-on-update (builder/learner return new instances)
6. Extract SPI interfaces from concrete implementations; rename existing classes to `Default*`
7. Drop Jackson annotations from `CptSpec` (pure sealed interface); document mixin approach
8. Port test suite

### Phase 3: NB classifier extraction

1. Extract classifier math from `NaiveBayesGanglion` into `NaiveBayesClassifier`
2. Move `FeatureLikelihood` and `SignalMapping`
3. Adapt to return `Probability` values
4. Write unit tests

### Phase 4: CaseHub consumer update

1. Add `mvel3-imperfect` dependency to CaseHub POMs
2. Update all imports from `io.quarkmind` to `org.mvel3.imperfect`
3. Remove all source files from CaseHub `inference-bayes` (module shrinks to empty)
4. Wire `NaiveBayesGanglion` to use MVEL3's `NaiveBayesClassifier`
5. Apply Jackson mixin for `CptSpec` if JSON loading is needed
6. Run full CaseHub test suite — all tests pass

## Limitations

- **BayesVariable mutability (Phase 2 requirement, not optional):** `BayesVariable`
  has `setProbabilityTable(double[][])` and `setGiven(String[])`. After
  `ParameterLearner.fit()` or `OnlineParameterUpdater` completes, it mutates CPT
  via these setters. `BayesInstance` holds references to the same `BayesVariable`
  objects. Concurrent CPT reads during propagation while a learner updates is a
  data race in multi-agent scenarios. Fix: make `BayesVariable` immutable. Remove
  setters, use copy-on-update (builder/learner return new instances).
- **OpenBitSet (1,286 lines, Lucene-derived):** benchmarks 2.5–4× faster than
  `java.util.BitSet` for cardinality and set operations (inner-loop in JT
  calibration). Whether the speedup matters at CaseHub network sizes (10–50
  variables) requires profiling. Tracked as #691.
- **Apache License headers on ~33 source files:** core BJT classes (`BayesInstance`,
  `BayesVariable`, `JunctionTree`, `JunctionTreeBuilder`, `PassMessageListener`,
  `GlobalUpdateListener`, graph library, bitmask) carry Apache Software Foundation
  license headers (from Drools/KIE origin). MVEL3 is Apache-2.0 licensed —
  Apache-2.0 → Apache-2.0 is compatible. ASF headers are retained on extracted
  files. No re-licensing required.
- Generic type parameter on `BayesVariable<T>` may interact with lambda extractor
  limitations (known: #611).
- The CaseHub inference-bayes module has ~80 test files. Porting all of them is
  significant effort but essential for confidence in the extraction.
- **Drools working memory integration** (how BJT EvidenceListener wires to Drools
  agenda events) is out of scope for this design. Tracked as #690.
- **`setLikelyhood` misspelling:** the existing `BayesInstance` API uses
  `setLikelyhood()`, `unsetLikelyhood()`, and `BayesLikelyhood` throughout. The
  extraction fixes this to `setLikelihood()`, `unsetLikelihood()`, `BayesLikelihood`.
  The SPI uses the corrected spelling. The reference implementation is renamed to match.

## References

- [Issue #668](https://github.com/mvel/mvel/issues/668) — this issue
- [Issue #655](https://github.com/mvel/mvel/issues/655) — MassFunction (Dempster-Shafer)
- [Issue #656](https://github.com/mvel/mvel/issues/656) — bayes() operator
- [Issue #666](https://github.com/mvel/mvel/issues/666) — SimilarityOps
- [Issue #690](https://github.com/mvel/mvel/issues/690) — BJT/Drools working memory integration
- [Issue #691](https://github.com/mvel/mvel/issues/691) — OpenBitSet vs java.util.BitSet decision
- `docs/specs/issue-655-dempster-shafer-beliefmass/` — MassFunction design spec
- `docs/specs/issue-656-conditional-bayesian/` — bayes operator design spec
- `org.mvel3.imperfect.Probability` — existing probability type
- `org.mvel3.imperfect.MassFunction` — existing DS mass function type
- `~/claude/casehub/neocortex/inference-bayes/` — CaseHub BJT source
- `~/claude/casehub/ras/runtime/` — CaseHub NB classifier source
- `TranspilerContext.java:259-270` — FuzzySetProvider coupling point
- `Mvel3InterpreterVisitor.java:1242-1301` — FuzzyOps coupling point
- `ShadowSchema.java:3-4` — Probability/CertaintyFactor coupling point
