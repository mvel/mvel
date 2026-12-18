# Decisions — #668 Bayesian Inference Algorithms

## D1: Extraction scope

**Choice:** Full BJT engine moves to MVEL3 — core inference, JT construction, causal inference, influence diagrams, parameter/structure learning, calibration, explanation, evidence fusion (including temporal). NB classifier math (~50 lines) also moves.
**Alternatives:**
- Pure-math core only, leave learning/calibration/explanation in CaseHub — reduces MVEL3 surface but fragments the inference domain
- Interfaces only in MVEL3, implementation in CaseHub — adds indirection without benefit since the code has zero CaseHub dependencies
**Rationale:** The entire inference-bayes module has zero CaseHub dependencies. It's self-contained math. Keeping it together avoids consumers needing to assemble pieces.
**Trade-offs:** MVEL3 gains ~4,000 lines of inference code. Users who don't need BN inference still pull it in (mitigated by D5 — separate module).
**Sources:** inference-bayes pom.xml (zero external deps), survey of all source files
**Exploration:** quick
**Status:** captured

## D2: MVEL3 type adoption

**Choice:** BJT adopts MVEL3's existing imperfect reasoning types wherever they overlap — `Probability` for posteriors, `MassFunction` for DS→Bayesian bridge. No parallel type hierarchy.
**Alternatives:**
- BJT keeps its own probability/evidence types — creates duplication and type conversion friction
**Rationale:** The types already exist and are wired into the expression engine (operators, shadow dimensions, hash-tags). Duplication would create tension and confusion.
**Trade-offs:** BJT code needs adaptation during extraction — `double[]` distributions become `Probability` values.
**Sources:** Probability.java, MassFunction.java, #655 spec (DS→Bayesian bridge), #656 spec (bayes operator)
**Exploration:** quick
**Status:** captured

## D3: Multi-agent composition — SPI in MVEL3

**Choice:** Composition foundations (NetworkComposition, NetworkSlot, NetworkLink, propagation algorithm) move to MVEL3 as an SPI. Agent-specific wiring (MultiAgentBuilder, MultiAgentInstance) stays in CaseHub as an SPI consumer.
**Alternatives:**
- Everything stays in CaseHub — but the composition math is general-purpose, not agent-framework-specific
- Everything moves — but MVEL3 has no agent framework, so the concrete agent classes have no consumer
**Rationale:** The math of composing BNs (linking variables, propagating evidence through links) is general. "Agent" is a label for "owner of a network." The SPI lets any framework plug in.
**Trade-offs:** SPI boundary adds an interface layer. CaseHub must implement the SPI rather than using concrete classes directly.
**Sources:** MultiAgentBuilder.java, MultiAgentComposition.java, NetworkComposition.java, NetworkSlot.java, NetworkLink.java
**Exploration:** quick
**Status:** captured — subsumed by D7 (SPI-first architecture applies to entire engine, not just multi-agent)

## D4: Validation strategy — dual-repo extraction

**Choice:** Migration and CaseHub consumer update happen in the same pass. CaseHub switches to importing from MVEL3 instead of its own copy. Both repos must compile and tests must pass.
**Alternatives:**
- Migrate to MVEL3 only, update CaseHub later — risks discovering integration issues after the fact
**Rationale:** Since both repos are on this machine, we can validate end-to-end. If CaseHub's tests pass on MVEL3's versions, the extraction is correct.
**Trade-offs:** Larger scope of work — two repos changed simultaneously. But eliminates integration risk.
**Sources:** ~/claude/casehub/neocortex/inference-bayes/, ~/claude/casehub/ras/runtime/
**Exploration:** quick
**Status:** captured

## D5: Module structure — `mvel3-imperfect`

**Choice:** New `mvel3-imperfect` Maven module containing ALL imperfect reasoning — existing types (Probability, MassFunction, Belief, fuzzy, etc.) + BJT engine + NB classifier. Depends on `mvel3-core` for operator/shadow/transpiler framework.
**Alternatives:**
- BJT in separate `mvel3-inference` module, types stay in core — artificial boundary through the middle of imperfect reasoning
- Everything in `mvel3-core` — bloats core for users who only need expressions
**Rationale:** Imperfect reasoning is one coherent domain. Types and engines belong together. Users who don't need it don't pull it in.
**Trade-offs:** Existing code must move packages. Core coupling (FuzzySetProvider, ShadowSchema) must be fixed.
**Sources:** OverloadRewriter (zero coupling), CoerceRewriter (zero coupling), TranspilerContext (FuzzySetProvider coupling), ShadowSchema (Probability/CertaintyFactor coupling)
**Exploration:** quick
**Status:** captured

## D6: Fix core coupling as prerequisite

**Choice:** Extract `FuzzySetProvider` as an interface in core, make `ShadowSchema` use SPI-based discovery instead of direct imperfect type imports. Fix as part of #668, not a follow-up.
**Alternatives:**
- Defer to follow-up issue — leaves the smell and blocks modularization
**Rationale:** The coupling is a design smell regardless of modularization. Only 4 coupling points exist — narrow scope fix.
**Trade-offs:** Slightly larger #668 scope, but prerequisite for clean module split.
**Sources:** TranspilerContext.java:259-270, Mvel3InterpreterVisitor.java:1242-1301, ShadowSchema.java:3-4, InterpretedEvaluator.java, EvalContext.java
**Exploration:** quick
**Status:** captured

## D7: SPI-first architecture throughout

**Choice:** The entire BJT engine is designed around SPIs and hook points with pluggable implementations. The CaseHub extraction becomes the reference implementation. Almost everything is an interface with the concrete algorithm as one implementation.
**Alternatives:**
- Concrete-first — ship the CaseHub implementation as-is, add interfaces later when a second implementation appears (YAGNI argument)
**Rationale:** MVEL3's existing imperfect types already follow this pattern (`@InfixOperator` discovery, `@ShadowDimension` annotation-based wiring). The BJT should be consistent. SPI-first means third parties can plug in alternative inference algorithms, combination rules, learning strategies without forking.
**Trade-offs:** More upfront interface design. But the CaseHub code already has clear boundaries between algorithms — the interfaces largely document what's already implicit.
**Sources:** Existing patterns: `@InfixOperator`, `@ShadowDimension`, `OverloadRewriter` convention table
**Exploration:** quick
**Status:** captured

## D8: Package structure

**Choice:** BJT lands under `org.mvel3.imperfect.bayes` as a sub-package of the imperfect reasoning domain. Graph library at `org.mvel3.imperfect.bayes.graph`. NB classifier at `org.mvel3.imperfect.bayes.naive`. Existing imperfect types stay at `org.mvel3.imperfect`.
**Alternatives:**
- `org.mvel3.inference.bayes` — separate top-level, peers with `imperfect`. Signals engine vs value types distinction, but splits the domain.
**Rationale:** Bayesian inference is part of imperfect reasoning, not a separate concern. Package hierarchy makes the relationship explicit.
**Trade-offs:** Deeper package hierarchy. But the alternative fragments a cohesive domain.
**Sources:** Existing package: `org.mvel3.imperfect`, CaseHub package: `io.quarkmind.inference.bayes`
**Exploration:** quick
**Status:** captured

## D9: Integration model — dual materialization via shadows

**Choice:** BJT is a stateful inference engine that materializes both crisp values (winning hypothesis on the domain property) and shadow probabilities (Probability on the shadow dimension). No new MVEL syntax needed — the existing shadow + operator algebra is the BJT's expression layer. Evidence inputs bridge through existing imperfect types (MassFunction, CertaintyFactor, SubjectiveOpinion, FuzzyValue).
**Alternatives:**
- MVEL syntax for network declarations (`bn { X -> Y; P(Y|X) = [...] }`) — over-engineering; BN construction is a one-time setup, not an expression-time operation
- BJT as a first-class MVEL type with operator wiring — wrong abstraction; it's an engine, not a value
**Rationale:** The shadow architecture already solves the dual-world problem (crisp + imperfect coexist on the same property). Every imperfect type already has `toCrisp()`. The BJT just produces both outputs for every marginalized variable. No new infrastructure needed.
**Trade-offs:** BJT construction stays in Java-land (builder API). Users who want declarative BN construction need a configuration layer (YAML, JSON) — not in MVEL3 scope.
**Sources:** Shadow.java, ShadowSchema.java, ShadowCompanionTest.java, Probability.toCrisp(), MassFunction.toHypothesis()
**Exploration:** deep-analysis
**Status:** captured

## D10: SPI scope — targeted, not universal

**Choice:** SPI interfaces only where multiple algorithm implementations are genuinely useful. Not everything gets an interface.
**Alternatives:**
- Universal SPI (D7 as originally stated) — creates interface bloat where no second implementation exists
**Rationale:** Decision review (R1-08) correctly identified that only some components have competing algorithms. Explanation format and calibration have one standard algorithm each; making them SPIs is premature.
**Trade-offs:** Fewer extension points. But adding an interface later is non-breaking.

SPIs (genuinely pluggable):
- `InferenceEngine` — JT vs Variable Elimination vs loopy BP
- `StructureLearner` — PC vs hill climbing vs exact search
- `ParameterLearner` — MLE vs Bayesian (Dirichlet) vs gradient
- `CombinationRule` — Dempster vs Yager vs PCR5 (already has analog in existing types)

Concrete (single implementation, interface later if needed):
- Calibration diagnostics — one standard algorithm
- Explanation — format only, not algorithmic
- Evidence fusion — convenience facade
- Graph library — internal

**Sources:** Decision review R1-08
**Exploration:** quick
**Status:** captured — revises D7

## D11: Module initialization — ServiceLoader for operator registration

**Choice:** `ServiceLoader`-based discovery for imperfect module initialization. `mvel3-core` defines an `ImperfectModuleRegistrar` SPI. `mvel3-imperfect` provides an implementation that registers all operators, shadow dimensions, and type mappings. Core discovers and invokes it at startup.
**Alternatives:**
- Manual `Module.init()` call — requires user action, easy to forget, silent failure
- JPMS `provides/uses` — heavier, constrains module system choice
**Rationale:** Decision review (R1-04) identified that operator registration is currently implicit. After the module split, operators in `mvel3-imperfect` won't be registered unless there's a discovery mechanism. ServiceLoader is standard Java, automatic, and already well-understood.
**Trade-offs:** Adds ServiceLoader infrastructure. But it also solves the `@Imperfect(probability=true)` bootstrap problem (R1-03/R1-19) — the registrar maps shorthand flags to concrete types.
**Sources:** Decision review R1-04, R1-03, R1-19. No existing ServiceLoader usage in codebase.
**Exploration:** quick
**Status:** captured

## D12: FuzzySetProvider — relocate to core SPI package

**Choice:** Move `FuzzySetProvider` interface from `org.mvel3.imperfect` to `org.mvel3.spi` in `mvel3-core`. It's already an interface (D6 misdescribed it as needing extraction). Update all 6 referencing files in core.
**Alternatives:**
- None — this is a correction of D6's inaccurate description
**Rationale:** Decision review (R1-01, R1-02) found that FuzzySetProvider is already an interface and that 6 core files reference it (not 4 as D6 claimed — also MVELToJavaRewriter and MVELTranspiler).
**Trade-offs:** None — mechanical package move.
**Sources:** Decision review R1-01, R1-02. FuzzySetProvider.java, TranspilerContext.java, Mvel3InterpreterVisitor.java, InterpretedEvaluator.java, EvalContext.java, MVELToJavaRewriter.java, MVELTranspiler.java
**Exploration:** quick
**Status:** captured — corrects D6
