## D1: Scope — which generators to move

**Choice:** Move ExtensionTypeCastingGenerator and ExtensionVisitorClassGenerator to MVEL3. Delete fork's ExtensionNodeMethodsGenerator (already in MVEL3). Exclude ExtensionDefaultMethodGenerator (stays in fork — it modifies fork source).
**Alternatives:**
- Move all four — but ExtensionDefaultMethodGenerator modifies fork source that MVEL3 can't edit at build time
**Rationale:** Three generators produce output that belongs in MVEL3. ExtensionDefaultMethodGenerator operates on the fork's visitor interfaces which are pre-built as a dependency.
**Trade-offs:** Fork retains one Extension generator, but it genuinely belongs there.
**Sources:** ExtensionDefaultMethodGenerator.java (fork), ExtensionGeneratorRunner.java (MVEL3)
**Exploration:** quick
**Status:** captured

## D2: Build-time generation, not committed

**Choice:** Generators run at Maven generate-sources phase, output to target/generated-sources/extension-generators/. build-helper-maven-plugin adds this to compile sources. Hand-written visitor files are deleted from src/main/java.
**Alternatives:**
- Generate and commit — adds generated code to version control, requires manual regeneration
- Move generator only, keep hand-written — leaves visitors out of sync when nodes change
**Rationale:** No generated code in VCS. Build is the single source of truth. Visitors always match current node definitions.
**Trade-offs:** Build depends on generator correctness — a generator bug breaks the build. IDE needs a Maven build before generated sources are visible.
**Sources:** MvelCloneVisitor.java, ExtensionVisitorClassGenerator.java, pom.xml (build-helper-maven-plugin)
**Exploration:** quick
**Status:** captured

## D3: Base class — adapt to ExtensionGenerator

**Choice:** Moved generators extend org.mvel3.generator.ExtensionGenerator. Add output SourceRoot/package support to ExtensionGenerator if needed.
**Alternatives:**
- Keep fork's dual-SourceRoot pattern verbatim — duplicates base class concerns
**Rationale:** One base class for all MVEL3 generators. ExtensionGenerator already has the utility methods (addOrReplaceWhenSameSignature, annotateGenerated).
**Trade-offs:** May need to add an outputSourceRoot concept to ExtensionGenerator, changing its API slightly.
**Depends on:** D1 (scope)
**Sources:** ExtensionGenerator.java (MVEL3), Generator.java (fork)
**Exploration:** quick
**Status:** captured

## D4: Dual source roots — input from src, output to target

**Choice:** ExtensionGeneratorRunner uses src/main/java as the input SourceRoot (for generators that modify existing files like ExtensionNodeMethodsGenerator) and target/generated-sources/extension-generators/ as the output SourceRoot (for generators that create new files like VisitorClass and TypeCasting).
**Alternatives:**
- Single source root for everything — but build-time generators should not write to src/main/java
**Rationale:** Generators that create new classes (visitors, type casting) write to target/. Generators that modify existing node classes (accept, property, remove, replace, node methods) still write back to src/main/java.
**Trade-offs:** Two source roots adds complexity to the runner. Need to decide per-generator which root to use.
**Depends on:** D2 (build-time generation), D3 (base class)
**Sources:** ExtensionGeneratorRunner.java
**Exploration:** quick
**Status:** captured

## D5: Both MVEL and DRL visitor layers

**Choice:** Wire both layers in the runner: MVEL visitors (parentPrefix="", prefix="Mvel") extending base JP visitors, and DRL visitors (parentPrefix="Mvel", prefix="Drl") extending MVEL visitors.
**Alternatives:**
- MVEL only — but DRL visitors already exist and need to stay in sync
**Rationale:** Both layers are already hand-written in MVEL3. Generating both keeps them in sync.
**Trade-offs:** More generated output to validate. DRL layer depends on MVEL layer generating first.
**Depends on:** D2 (replace hand-written)
**Sources:** ExtensionVisitorClassGenerator.java, DrlCloneVisitor.java, MvelCloneVisitor.java
**Exploration:** quick
**Status:** captured

## D6: Incremental generation via timestamp comparison

**Choice:** Pure timestamp-based up-to-date check. `.generator-state` stores generation timestamp and list of output files. If any input file (generator classes, fork JAR, extension node sources) is newer than the generation timestamp, regenerate. Comparing timestamps of 30-50 files is near-instant on a modern OS.
**Alternatives:**
- Hash-based — adds complexity, theoretically collisions possible, doesn't catch all change types
- Hash + timestamp — two mechanisms to maintain for marginal benefit
- Output-exists check — simplest but requires manual `mvn clean` on any input change
**Rationale:** Timestamps are the filesystem's ground truth. No hash computation, no collision risk, covers all change scenarios (node changes, generator logic changes, fork JAR rebuilds). Simple to implement and reason about.
**Trade-offs:** Relies on filesystem timestamp accuracy (reliable on modern OSes). Touch-based false positives are possible but harmless (just regenerates).
**Depends on:** D2 (build-time generation)
**Sources:** ExtensionGeneratorRunner.java
**Exploration:** quick
**Status:** captured
