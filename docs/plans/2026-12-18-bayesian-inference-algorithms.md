# Bayesian Inference Algorithms Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-668-bayesian-inference-algos/2026-12-18-bayesian-inference-algorithms-design.md`
**Focal issue:** #668 — bayesian-inference-algorithms
**Issue group:** #668

**Goal:** Extract the Junction Tree Bayesian inference engine and Naive
Bayes classifier from CaseHub into MVEL3 as a new `mvel3-imperfect`
module, adopting existing MVEL3 imperfect types. Validate by updating
CaseHub to consume the extracted code.

**Architecture:** New `mvel3-imperfect` Maven module contains all
imperfect reasoning — existing types (Probability, MassFunction, Belief,
fuzzy, etc.) plus the BJT engine and NB classifier. `mvel3-core` retains
FuzzySetProvider/FuzzyOps interfaces and shadow infrastructure. CaseHub's
`inference-bayes` module shrinks to empty after extraction.

**Tech Stack:** Java 17, Maven, JUnit 5, AssertJ

## Global Constraints

- MVEL3 is Apache-2.0 licensed. Extracted BJT files carry ASF headers
  (Drools/KIE origin) — retain them, Apache-2.0 → Apache-2.0 is compatible.
- No external runtime dependencies in `mvel3-imperfect` (drop Jackson
  annotations from CptSpec).
- Fix `setLikelyhood` → `setLikelihood` throughout during extraction.
- `BayesVariable` becomes immutable (remove setters, copy-on-update).
- SPI interfaces only where multiple algorithms compete: `InferenceEngine`,
  `StructureLearnerSpi`, `ParameterLearnerSpi`, `CausalReasoner`.
- Existing concrete classes renamed to `Default*` where an SPI is extracted.

---

## Batch 1: Module scaffolding and @Imperfect coupling fix

After this batch: `mvel3-imperfect` module exists, `@Imperfect` boolean
shortcuts removed, all existing tests pass.

### Task 1: Create mvel3-imperfect Maven module

**Files:**
- Create: `mvel3-imperfect/pom.xml`
- Modify: `pom.xml` (parent — add module)

**Interfaces:**
- Produces: `mvel3-imperfect` module that depends on `mvel3-core`

- [ ] **Step 1: Create module POM**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/maven-v4_0_0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.mvel</groupId>
        <artifactId>mvel3-parent</artifactId>
        <version>3.0.0-SNAPSHOT</version>
    </parent>
    <artifactId>mvel3-imperfect</artifactId>
    <name>MVEL3 Imperfect Reasoning</name>
    <dependencies>
        <dependency>
            <groupId>org.mvel</groupId>
            <artifactId>mvel3-core</artifactId>
            <version>${project.version}</version>
        </dependency>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.assertj</groupId>
            <artifactId>assertj-core</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

- [ ] **Step 2: Add module to parent POM**

Add `<module>mvel3-imperfect</module>` after `mvel3-core` in the parent
POM's `<modules>` section.

- [ ] **Step 3: Create source directories**

```bash
mkdir -p mvel3-imperfect/src/main/java/org/mvel3/imperfect
mkdir -p mvel3-imperfect/src/test/java/org/mvel3/imperfect
```

- [ ] **Step 4: Verify module compiles**

Run: `mvn -pl mvel3-imperfect compile`
Expected: BUILD SUCCESS (empty module)

- [ ] **Step 5: Commit**

```bash
git add mvel3-imperfect/ pom.xml
git commit -m "feat: create mvel3-imperfect module scaffold Refs #668"
```

### Task 2: Remove @Imperfect boolean shortcuts and fix ShadowSchema

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/shadow/Imperfect.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/shadow/ShadowSchema.java`
- Modify: `../../mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java`
- Modify: `../../mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowRegistryTest.java`
- Modify: `../../mvel3-imperfect/src/test/java/org/mvel3/tck/ShadowCompanionTest.java`
- Modify: any other test files using `@Imperfect(certainty = true)` or
  `@Imperfect(probability = true)`

**Interfaces:**
- Consumes: `@Imperfect` annotation, `ShadowSchema.resolveDimensions()`
- Produces: `@Imperfect` with only `dimensions()` element; `ShadowSchema`
  processes only `annotation.dimensions()`

- [ ] **Step 1: Find all usages of boolean shortcuts**

Use `ide_search_text` for `certainty = true` and `probability = true` in
`@Imperfect` annotations across the project. Document all files.

- [ ] **Step 2: Write test for dimensions-only @Imperfect**

Add a test in `ShadowSchemaTest` that uses
`@Imperfect(dimensions = {CertaintyFactor.class})` and verifies the
schema discovers the "cf" dimension via `@ShadowDimension("cf")` on
`CertaintyFactor`.

Run test — expected: FAIL (dimensions-only path may already work, but
verify).

- [ ] **Step 3: Remove boolean shortcuts from @Imperfect**

Remove `boolean certainty() default false;` and
`boolean probability() default false;` from `Imperfect.java`. Keep only
`Class<?>[] dimensions() default {};`.

- [ ] **Step 4: Remove hardcoded dimension mapping from ShadowSchema**

In `ShadowSchema.resolveDimensions()`, remove the two `if` blocks:
```java
if (annotation.certainty()) { dims.put("cf", CertaintyFactor.class); }
if (annotation.probability()) { dims.put("prob", Probability.class); }
```

Remove the imports of `CertaintyFactor` and `Probability` from
`ShadowSchema.java`.

- [ ] **Step 5: Migrate all test annotations**

For each test using `@Imperfect(certainty = true)`, change to
`@Imperfect(dimensions = {CertaintyFactor.class})`. For
`@Imperfect(probability = true)`, change to
`@Imperfect(dimensions = {Probability.class})`.

- [ ] **Step 6: Run all tests**

Run: `mvn test -pl mvel3-core`
Expected: all tests PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/
git commit -m "refactor: remove @Imperfect boolean shortcuts, use dimensions[] only Refs #668"
```

---

## Batch 2: Move existing imperfect types to mvel3-imperfect

After this batch: all imperfect types (except FuzzySetProvider/FuzzyOps/
FuzzyValue/MembershipFunction/AbstractMembershipFunction) live in
`mvel3-imperfect`. Both modules compile. All tests pass.

### Task 3: Move imperfect source files to mvel3-imperfect

**Files:**
- Move: 38 files from `mvel3-core/src/main/java/org/mvel3/imperfect/` to
  `mvel3-imperfect/src/main/java/org/mvel3/imperfect/`
- Keep in core: `FuzzySetProvider.java`, `FuzzyOps.java`, `FuzzyValue.java`,
  `MembershipFunction.java`, `AbstractMembershipFunction.java`
- Move: 23 test files from `mvel3-core/src/test/java/org/mvel3/imperfect/`
  to `mvel3-imperfect/src/test/java/org/mvel3/imperfect/`
- Move: TCK test files that import imperfect types
  (`ImperfectReasoningTest.java`, `BayesOperatorTest.java`, etc.)

**Interfaces:**
- Consumes: `mvel3-core` APIs (operator framework, shadow, transpiler)
- Produces: `mvel3-imperfect` module with all imperfect types

- [ ] **Step 1: Identify files to keep in core**

The following stay in `mvel3-core` because the interpreter/transpiler
references them directly:
- `FuzzySetProvider.java` (interface)
- `FuzzyOps.java` (dispatch, called from Mvel3InterpreterVisitor)
- `FuzzyValue.java` (used by FuzzyOps)
- `MembershipFunction.java` (interface, used by FuzzyOps)
- `AbstractMembershipFunction.java` (base class)

All other 38 files in `org.mvel3.imperfect` move to `mvel3-imperfect`.

- [ ] **Step 2: Move source files using ide_move_file**

Use `ide_move_file` for each file to preserve import updates across the
project. Move all 38 source files from
`mvel3-core/src/main/java/org/mvel3/imperfect/` to
`mvel3-imperfect/src/main/java/org/mvel3/imperfect/`.

The package name stays the same (`org.mvel3.imperfect`) — only the
module changes.

- [ ] **Step 3: Move test files**

Move all 23 imperfect test files and TCK test files
(`ImperfectReasoningTest`, `BayesOperatorTest`, etc.) from `mvel3-core`
test sources to `mvel3-imperfect` test sources.

- [ ] **Step 4: Add mvel3-core test-jar dependency**

If TCK tests depend on test utilities in `mvel3-core`, add a test-jar
dependency. Otherwise, verify that all test dependencies are satisfied.

- [ ] **Step 5: Compile both modules**

Run: `mvn compile -pl mvel3-core,mvel3-imperfect`
Expected: BUILD SUCCESS for both

- [ ] **Step 6: Run all tests**

Run: `mvn test`
Expected: all tests PASS across both modules

- [ ] **Step 7: Commit**

```bash
git add -A
git commit -m "refactor: move imperfect types to mvel3-imperfect module Refs #668"
```

---

## Batch 3: BJT extraction — core engine

After this batch: BJT core (data model, graph, bitmask, JT construction,
inference engine, builder) compiles in `mvel3-imperfect` with ported
tests passing.

### Task 4: Copy and rename BJT source files

**Files:**
- Create: ~107 files under `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/`
  (sub-packages: `graph/`, `graph/impl/`, `bitmask/`, `perception/`)
- Create: ~67 test files under `mvel3-imperfect/src/test/java/org/mvel3/imperfect/bayes/`

**Interfaces:**
- Consumes: CaseHub source at `~/claude/casehub/neocortex/inference-bayes/src/`
- Produces: All BJT source files with MVEL3 package names

- [ ] **Step 1: Create target package directories**

```bash
mkdir -p mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/graph/impl
mkdir -p mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/bitmask
mkdir -p mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/perception
mkdir -p mvel3-imperfect/src/test/java/org/mvel3/imperfect/bayes
```

- [ ] **Step 2: Write a Python script to copy and rename packages**

Write `/tmp/copy_bjt.py` that:
1. Copies all `.java` files from
   `~/claude/casehub/neocortex/inference-bayes/src/main/java/` to
   `mvel3-imperfect/src/main/java/`
2. Renames package `io.quarkmind.inference.bayes` →
   `org.mvel3.imperfect.bayes`
3. Renames package `io.quarkmind.inference.bayes.graph` →
   `org.mvel3.imperfect.bayes.graph`
4. Renames package `io.quarkmind.inference.bayes.graph.impl` →
   `org.mvel3.imperfect.bayes.graph.impl`
5. Renames package `io.quarkmind.inference.bayes.bitmask` →
   `org.mvel3.imperfect.bayes.bitmask`
6. Renames package `io.quarkmind.perception` →
   `org.mvel3.imperfect.bayes.perception`
7. Updates all import statements to match new packages
8. Preserves Apache license headers

Same for test files from `src/test/`.

- [ ] **Step 3: Run the copy script**

Run: `python3 -I /tmp/copy_bjt.py`

- [ ] **Step 4: Fix setLikelyhood → setLikelihood misspelling**

Write `/tmp/fix_spelling.py` to find-and-replace across all copied files:
- `setLikelyhood` → `setLikelihood`
- `unsetLikelyhood` → `unsetLikelihood`
- `getLikelyhood` → `getLikelihood`
- `BayesLikelyhood` → `BayesLikelihood`
- `likelyhood` → `likelihood` (in variable names)

- [ ] **Step 5: Drop Jackson annotations from CptSpec**

Open `CptSpec.java` in `mvel3-imperfect`. Remove `@JsonTypeInfo`,
`@JsonSubTypes`, and all Jackson imports. The sealed interface and its
permitted subtypes remain unchanged.

- [ ] **Step 6: Deduplication pass — align with existing MVEL3 types**

The BJT source may contain types that overlap with what MVEL3 already
has. Systematically check:
- `Direction.java` exists in both root bayes package and `graph/` —
  consolidate to one. Use `ide_find_references` to check usages.
- `Variable.java` — check if it overlaps with any MVEL3 type
- `Evidence.java` — check if it should delegate to `MassFunction` or
  `Probability` for representation
- Any utility classes (logging, math, collections) that duplicate
  MVEL3's existing `org.mvel3.util` package

For each overlap: adopt the MVEL3 type and delete the duplicate. Never
introduce a parallel type hierarchy.

- [ ] **Step 7: Compile**

Run: `mvn compile -pl mvel3-imperfect`
Expected: BUILD SUCCESS. Fix any compilation errors from missed renames.

- [ ] **Step 8: Run ALL BJT tests — every test file must be migrated**

ALL 67 test files from CaseHub's inference-bayes must be ported. No test
left behind. Run:
`mvn test -pl mvel3-imperfect -Dtest="org.mvel3.imperfect.bayes.**"`
Expected: all tests PASS. Fix any test failures from import/rename issues.

Verify count: the number of test classes in MVEL3's
`src/test/java/org/mvel3/imperfect/bayes/` must match the number of test
files in CaseHub's `inference-bayes/src/test/java/`. If any test was
skipped during copy, add it now.

- [ ] **Step 9: Run full test suite**

Run: `mvn test`
Expected: all tests PASS across all modules

- [ ] **Step 10: Commit**

```bash
git add mvel3-imperfect/
git commit -m "feat: extract BJT inference engine from CaseHub Refs #668"
```

### Task 5: Extract SPI interfaces and add Probability wrappers

**Files:**
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/InferenceEngine.java`
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/ParameterLearnerSpi.java`
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/StructureLearnerSpi.java`
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/CausalReasoner.java`
- Modify: `BayesInstance.java` — implement `InferenceEngine`, add
  `posterior()`, `posteriors()`, `hypothesis()` methods
- Modify: `ParameterLearner.java` — rename to `DefaultParameterLearner`,
  implement `ParameterLearnerSpi`
- Modify: `StructureLearner.java` — rename to `DefaultStructureLearner`,
  implement `StructureLearnerSpi`
- Modify: `CausalEngine.java` — implement `CausalReasoner`

**Interfaces:**
- Consumes: `BayesInstance`, `ParameterLearner`, `StructureLearner`, `CausalEngine`
- Produces: SPI interfaces; `BayesInstance.posterior()` returning `Probability`

- [ ] **Step 1: Write test for Probability-returning posterior**

```java
@Test
void posterior_returnsProbability() {
    BayesInstance<?> instance = BayesNetworkBuilder.newBuilder()
        .variable("Rain", "true", "false").prior(0.2, 0.8)
        .build();
    instance.globalUpdate();

    Probability p = instance.posterior("Rain", 0);
    assertThat(p.value()).isCloseTo(0.2, within(0.001));
}
```

Run: expected FAIL (method doesn't exist yet).

- [ ] **Step 2: Create InferenceEngine interface**

Match signatures from the spec's SPI section. `BayesInstance` implements it.

- [ ] **Step 3: Add Probability wrapper methods to BayesInstance**

```java
public Probability posterior(String variable, int stateIndex) {
    double[] dist = getDistribution(variable);
    return new Probability(dist[stateIndex]);
}

public Map<String, Probability> posteriors(String variable) {
    // return map of state name → Probability
}

public String hypothesis(String variable) {
    // return name of state with highest posterior
}
```

- [ ] **Step 4: Run test — expected PASS**

- [ ] **Step 5: Extract remaining SPI interfaces**

Create `ParameterLearnerSpi`, `StructureLearnerSpi`, `CausalReasoner`
with signatures matching the actual implementations (see spec §SPI
Architecture). Use `ide_refactor_rename` to rename existing concrete
classes to `Default*` where they conflict with the SPI name.

- [ ] **Step 6: Run full test suite**

Run: `mvn test`
Expected: all tests PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-imperfect/
git commit -m "feat: extract SPI interfaces and add Probability wrappers Refs #668"
```

---

## Batch 4: Naive Bayes classifier + MassFunction bridge

After this batch: NB classifier in `mvel3-imperfect`, MassFunction →
BJT evidence bridge working.

### Task 6: Extract Naive Bayes classifier

**Files:**
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/naive/NaiveBayesClassifier.java`
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/naive/FeatureLikelihood.java`
- Create: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/naive/SignalMapping.java`
- Create: `mvel3-imperfect/src/test/java/org/mvel3/imperfect/bayes/naive/NaiveBayesClassifierTest.java`

**Interfaces:**
- Consumes: `NaiveBayesGanglion` from `~/claude/casehub/ras/runtime/src/main/java/`
  (read-only — extract the math, leave the wiring)
- Produces: `NaiveBayesClassifier.classify(Map<String, String>)` returning
  `Map<String, Probability>`

- [ ] **Step 1: Write failing test**

```java
@Test
void classify_medicalSymptoms() {
    var features = Map.of(
        "fever", new FeatureLikelihood(
            List.of("high", "normal"),
            List.of("flu", "cold", "healthy"),
            new double[][] {{0.8, 0.3, 0.01}, {0.2, 0.7, 0.99}}));

    var classifier = new NaiveBayesClassifier(
        new String[]{"flu", "cold", "healthy"},
        new double[]{0.1, 0.2, 0.7},
        features);

    var result = classifier.classify(Map.of("fever", "high"));

    assertThat(result.get("flu").value()).isGreaterThan(result.get("healthy").value());
    assertThat(result.values().stream().mapToDouble(Probability::value).sum())
        .isCloseTo(1.0, within(0.001));
}
```

Run: expected FAIL.

- [ ] **Step 2: Implement NaiveBayesClassifier**

Extract the classifier math from `NaiveBayesGanglion.normalizeLogPosteriors()`
and the log-likelihood accumulation loop. The core is:
1. Initialize log-posteriors from log-priors
2. For each feature, add log-likelihood for the observed value
3. Log-sum-exp normalization
4. Return `Map<String, Probability>`

- [ ] **Step 3: Implement FeatureLikelihood**

Port from CaseHub — likelihood table with Laplace smoothing validation.

- [ ] **Step 4: Implement SignalMapping**

Port from CaseHub — threshold mapping (outcome → signal strength).

- [ ] **Step 5: Run tests — expected PASS**

- [ ] **Step 6: Write additional tests**

- Uniform priors with uniform likelihoods → equal posteriors
- Missing feature → ignored (marginal likelihood)
- Single feature, two outcomes → matches hand-computed Bayes

- [ ] **Step 7: Commit**

```bash
git add mvel3-imperfect/
git commit -m "feat: extract Naive Bayes classifier from CaseHub Refs #668"
```

### Task 7: Add MassFunction → BJT evidence bridge

**Files:**
- Modify: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/MassFunction.java`
  — add `toPignisticDistribution(T[] values)` method
- Modify: `mvel3-imperfect/src/main/java/org/mvel3/imperfect/bayes/BayesInstance.java`
  — add `setEvidence(String, MassFunction)` convenience method
- Create: `mvel3-imperfect/src/test/java/org/mvel3/imperfect/bayes/MassFunctionBridgeTest.java`

**Interfaces:**
- Consumes: `MassFunction`, `BayesInstance`
- Produces: `MassFunction.toPignisticDistribution()`,
  `BayesInstance.setEvidence(String, MassFunction)`

- [ ] **Step 1: Write failing test for pignistic transform**

```java
@Test
void toPignisticDistribution_binaryFrame() {
    MassFunction<Disease> mf = MassFunction.evidence(Map.of(
        EnumSet.of(Disease.FLU), 0.6,
        EnumSet.of(Disease.COLD), 0.1));
    // remainder 0.3 goes to frame {FLU, COLD}

    double[] dist = mf.toPignisticDistribution(Disease.values());

    // pignistic: FLU = 0.6 + 0.3/2 = 0.75, COLD = 0.1 + 0.3/2 = 0.25
    assertThat(dist[0]).isCloseTo(0.75, within(0.001));
    assertThat(dist[1]).isCloseTo(0.25, within(0.001));
}
```

- [ ] **Step 2: Implement toPignisticDistribution**

For each enum value, compute the pignistic probability:
BetP(x) = Σ [m(A) * |{x} ∩ A| / |A|] for all focal elements A.

- [ ] **Step 3: Write test for BJT evidence bridge**

```java
@Test
void setEvidence_fromMassFunction() {
    BayesInstance<?> instance = BayesNetworkBuilder.newBuilder()
        .variable("Disease", "FLU", "COLD").prior(0.5, 0.5)
        .build();

    MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
        EnumSet.of(Disease.FLU), 0.8));

    instance.setEvidence("Disease", sensor, Disease.values());
    instance.globalUpdate();

    assertThat(instance.posterior("Disease", 0).value())
        .isGreaterThan(0.5); // FLU posterior should increase
}
```

- [ ] **Step 4: Implement setEvidence convenience method**

Convert MassFunction to pignistic distribution, then call
`setLikelihood()`.

- [ ] **Step 5: Run all tests — expected PASS**

- [ ] **Step 6: Commit**

```bash
git add mvel3-imperfect/
git commit -m "feat: add MassFunction → BJT evidence bridge Refs #668"
```

---

## Batch 5: CaseHub consumer update

After this batch: CaseHub's `inference-bayes` module imports from MVEL3.
CaseHub's `ras/runtime` uses MVEL3's NB classifier. All CaseHub tests pass.

### Task 8: Update CaseHub inference-bayes to consume MVEL3

**Files:**
- Modify: `~/claude/casehub/neocortex/inference-bayes/pom.xml` — add
  `mvel3-imperfect` dependency
- Delete: all source files in
  `~/claude/casehub/neocortex/inference-bayes/src/main/java/` (replaced
  by MVEL3 module)
- Modify: all test files — update imports from `io.quarkmind.inference.bayes`
  to `org.mvel3.imperfect.bayes`
- Modify: test files using `setLikelyhood` → `setLikelihood`

**Interfaces:**
- Consumes: `mvel3-imperfect` module (already installed in local Maven repo)
- Produces: CaseHub inference-bayes as a consumer of MVEL3's BJT

- [ ] **Step 1: Install mvel3-imperfect to local Maven repo**

Run: `mvn install -pl mvel3-imperfect -DskipTests` (from MVEL3 project)

- [ ] **Step 2: Add mvel3-imperfect dependency to CaseHub POM**

Add to `~/claude/casehub/neocortex/inference-bayes/pom.xml`:
```xml
<dependency>
    <groupId>org.mvel</groupId>
    <artifactId>mvel3-imperfect</artifactId>
    <version>3.0.0-SNAPSHOT</version>
</dependency>
```

- [ ] **Step 3: Write Python script to update CaseHub test imports**

Write `/tmp/update_casehub_imports.py` that:
1. Finds all `.java` files in inference-bayes `src/test/`
2. Replaces `io.quarkmind.inference.bayes` → `org.mvel3.imperfect.bayes`
3. Replaces `io.quarkmind.perception` → `org.mvel3.imperfect.bayes.perception`
4. Replaces `setLikelyhood` → `setLikelihood`
5. Replaces `BayesLikelyhood` → `BayesLikelihood`

- [ ] **Step 4: Remove all CaseHub inference-bayes source files**

Delete all files from `inference-bayes/src/main/java/` — they're now in
MVEL3. Keep the test files (they validate the extraction).

- [ ] **Step 5: Compile CaseHub inference-bayes**

Run: `mvn compile -pl inference-bayes` (from neocortex project)
Expected: BUILD SUCCESS (all types come from MVEL3 dependency)

- [ ] **Step 6: Run CaseHub inference-bayes tests**

Run: `mvn test -pl inference-bayes` (from neocortex project)
Expected: all tests PASS. Fix any failures from missed renames.

- [ ] **Step 7: Commit CaseHub changes**

```bash
git -C ~/claude/casehub/neocortex add inference-bayes/
git -C ~/claude/casehub/neocortex commit -m "refactor: consume BJT from mvel3-imperfect Refs mvel/mvel#668"
```

### Task 9: Update CaseHub RAS to consume MVEL3 NB classifier

**Files:**
- Modify: `~/claude/casehub/ras/runtime/pom.xml` — add `mvel3-imperfect`
  dependency
- Modify: `~/claude/casehub/ras/runtime/src/main/java/io/casehub/ras/runtime/NaiveBayesGanglion.java`
  — replace inline classifier math with `NaiveBayesClassifier` delegation
- Modify: RAS test files as needed

**Interfaces:**
- Consumes: `NaiveBayesClassifier` from `mvel3-imperfect`
- Produces: `NaiveBayesGanglion` delegating to MVEL3's classifier

- [ ] **Step 1: Add mvel3-imperfect dependency to RAS POM**

- [ ] **Step 2: Refactor NaiveBayesGanglion to delegate**

Replace the inline `normalizeLogPosteriors()` and likelihood math with
a call to `NaiveBayesClassifier.classify()`. Keep the RAS wiring
(CloudEvent, GanglionStateStore, metrics).

- [ ] **Step 3: Run RAS tests**

Run: `mvn test -pl runtime` (from RAS project)
Expected: all tests PASS

- [ ] **Step 4: Commit**

```bash
git -C ~/claude/casehub/ras add runtime/
git -C ~/claude/casehub/ras commit -m "refactor: delegate NB classifier to mvel3-imperfect Refs mvel/mvel#668"
```

---

## Batch 6: TCK tests and final validation

After this batch: end-to-end TCK tests verify BJT + shadows + operators
in MVEL3 expressions. Full build green across all three repos.

### Task 10: Write TCK tests for BJT integration

**Files:**
- Create: `mvel3-imperfect/src/test/java/org/mvel3/tck/BayesInferenceTest.java`

**Interfaces:**
- Consumes: `BayesNetworkBuilder`, `BayesInstance`, `Probability`,
  `MassFunction`, shadow architecture

- [ ] **Step 1: Write TCK test — build network and query posterior**

Medical diagnosis scenario: Disease → Symptom network. Set evidence,
query posterior as `Probability`. Verify in both compiled and interpreted
modes.

- [ ] **Step 2: Write TCK test — MassFunction evidence bridge**

Sensor fusion scenario: two MassFunction sources combined with `+`, fed
to BJT via bridge. Verify posterior in both modes.

- [ ] **Step 3: Write TCK test — causal intervention**

Do-calculus scenario: `CausalEngine.intervene()` on a network. Verify
interventional posterior differs from observational.

- [ ] **Step 4: Write TCK test — NB classification**

Medical triage scenario: NB classifier returns `Probability` per outcome.
Verify in both modes.

- [ ] **Step 5: Run full test suite across all three repos**

Run: `mvn test` (MVEL3)
Run: `mvn test -pl inference-bayes` (CaseHub neocortex)
Run: `mvn test -pl runtime` (CaseHub RAS)
Expected: all PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-imperfect/
git commit -m "test: add TCK tests for BJT inference and NB classification Refs #668"
```

## References

- `docs/specs/issue-668-bayesian-inference-algos/2026-12-18-bayesian-inference-algorithms-design.md` — design spec
- `docs/specs/issue-668-bayesian-inference-algos/decisions.md` — design decisions D1–D12
- `mvel3-core/src/main/java/org/mvel3/shadow/ShadowSchema.java` — coupling point
- `mvel3-core/src/main/java/org/mvel3/shadow/Imperfect.java` — annotation to modify
- `mvel3-core/src/main/java/org/mvel3/imperfect/` — 43 files to move
- `~/claude/casehub/neocortex/inference-bayes/src/main/java/` — 107 BJT source files
- `~/claude/casehub/neocortex/inference-bayes/src/test/java/` — 67 BJT test files
- `~/claude/casehub/ras/runtime/src/main/java/io/casehub/ras/runtime/NaiveBayesGanglion.java` — NB source
- [Issue #668](https://github.com/mvel/mvel/issues/668) — focal issue
- [Issue #655](https://github.com/mvel/mvel/issues/655) — MassFunction design
- [Issue #656](https://github.com/mvel/mvel/issues/656) — bayes operator
