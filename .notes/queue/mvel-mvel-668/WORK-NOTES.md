# Work Notes — #668 Bayesian Inference Algorithms

## Session 2026-12-19 (continued)

### Completed

- **Batch 4 complete**: NB classifier extracted + MassFunction bridge
- **Batch 6 complete**: TCK integration tests for all inference APIs
- **All MVEL3-side batches done**. Batch 5 (CaseHub consumer update) deferred to #692.

### What was done

**Batch 4, Task 6 — Naive Bayes classifier:**
- Extracted core math from CaseHub `NaiveBayesGanglion` (log-space computation)
- `NaiveBayesClassifier` with builder API — `classify()` → `Map<String, Probability>`
- `FeatureLikelihood` record — likelihood tables with Laplace smoothing validation
- `classifyWinner()` convenience method for most likely outcome
- 20 tutorial tests (email spam classification theme) across 7 sections

**Batch 4, Task 7 — MassFunction bridge:**
- `MassFunction.toPignisticDistribution(T[])` — BetP transform for DS→Bayesian
- `BayesInstance.setEvidence(String, MassFunction, T[])` — convenience bridge
- 9 tutorial tests (medical sensor fusion theme) across 3 sections

**Batch 6, Task 10 — TCK integration tests:**
- 20 parameterized tests (10 scenarios × compiled + interpreted) in `BayesInferenceIntegrationTest`
- Sections: junction tree posteriors, NB classification, causal intervention, MassFunction bridge
- All pass in both COMPILED and INTERPRETED modes

### Current state

- Branch: `issue-668-bayesian-inference-algos`
- Batches 1-4 and 6 of 6 done. Batch 5 deferred to #692.
- `mvel3-imperfect` has 148 source files, 1165+ passing tests
- 101 new tests added this session (20 NB + 9 bridge + 72 prior tutorials + 20 TCK)
- Pre-existing test failures in core unchanged
- Issue #668 is functionally complete on the MVEL3 side

### What's next

- Branch is ready for review/closure via work-end
- Batch 5 (#692) is a CaseHub consumer update — requires published MVEL3 alpha

## Session 2026-12-19

### Completed

- **Batch 2 complete**: Moved imperfect types from mvel3-core to mvel3-imperfect
- **Batch 3 complete**: Extracted BJT engine from CaseHub + SPI interfaces + Probability wrappers
- **Tutorial tests**: 6 themed test classes (72 tests) covering full BJT API
- **CaseHub consumer update deferred**: Filed as #692, blocked on MVEL3 alpha release
- **Review**: 2 Fix items (missing @Override, fully-qualified import) — fixed. 4 Notes acknowledged.

### What was done

**Batch 2 — Module split (35 source + 31 test files moved):**
- 8 files remain in core (plan said 5; added BlendOperator, CompensatoryAndOperator, IntuitionisticFuzzy due to FuzzyValue dependency)
- test-jar plugin added to mvel3-core for cross-module test utilities
- 6 TCK + 2 shadow tests moved (import moved types)

**Batch 3, Task 4 — BJT extraction (111 source + 61 test files copied):**
- Python script for bulk package rename + spelling fix
- Java 21→17 downgrades: Thread.ofVirtual() → new Thread(), pattern switch → instanceof
- Jackson annotations stripped from CptSpec
- JMH benchmarks and Jackson-only tests removed (CaseHub-specific)

**Batch 3, Task 5 — SPI interfaces:**
- InferenceEngine interface implemented by BayesInstance
- posterior()/posteriors()/hypothesis() → returns Probability
- ParameterLearnerSpi, StructureLearnerSpi, CausalReasoner interfaces
- Static utility classes expose .SPI delegation fields (preserves backward compat)

**Tutorial tests (72 tests across 6 classes):**
- BayesInferenceTutorialTest (medical diagnosis) — 16 tests
- CausalReasoningTutorialTest (epidemiology) — 12 tests
- MultiAgentTutorialTest (intelligence analysis) — 12 tests
- HypothesisTrackingTutorialTest (criminal investigation) — 14 tests
- InfluenceDiagramTutorialTest (business decisions) — 9 tests
- NetworkLearningTutorialTest (manufacturing QC) — 9 tests

## Session 2026-12-18

### Completed

- Full brainstorm and design spec with 12 decisions (D1–D12)
- Design review (decision review: light, spec review: standard) — all findings addressed in spec
- Implementation plan: 6 batches, 10 tasks
- **Batch 1 complete**: mvel3-imperfect module created, @Imperfect boolean shortcuts removed

### Key design decisions to remember

- **D2**: BJT adopts MVEL3's existing types — Probability for posteriors, MassFunction for DS→Bayesian bridge. No duplication.
- **D7/D10**: SPI interfaces where genuinely pluggable (InferenceEngine, StructureLearnerSpi, ParameterLearnerSpi, CausalReasoner). NOT everything gets an interface.
- **D9**: BJT is infrastructure, not an expression operand. Dual materialization: crisp property + shadow probability.
- **D11**: ServiceLoader for operator registration when module split is complete.
- CaseHub neocortex changes require explicit user approval before proceeding.

### Key files

- Spec: `docs/specs/issue-668-bayesian-inference-algos/2026-12-18-bayesian-inference-algorithms-design.md`
- Decisions: `docs/specs/issue-668-bayesian-inference-algos/decisions.md`
- Plan: `docs/plans/2026-12-18-bayesian-inference-algorithms.md`
- CaseHub BJT source: `~/claude/casehub/neocortex/inference-bayes/src/main/java/`
- CaseHub NB source: `~/claude/casehub/ras/runtime/src/main/java/io/casehub/ras/runtime/NaiveBayesGanglion.java`
