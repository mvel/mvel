# Decisions — #531 Extension Generator Expansion

## D1: Sequencing — move generators before expanding

**Choice:** Move existing extension generators from fork to MVEL3 first (#532, now unblocked), then expand them in MVEL3 (#531)
**Alternatives:**
- Expand in fork first, then move — adds MVEL-specific code to fork, contradicts "minimise fork diff" principle
- Expand and move simultaneously — higher risk, harder to review
**Rationale:** All new code lands in MVEL3. Fork gets zero new MVEL-specific logic. Existing extension generators are already architecturally independent (extend Generator directly, not NodeGenerator).
**Trade-offs:** Requires solving Generator base class dependency before expansion work begins
**Sources:** CoreGenerator.java (runExtensionGenerators), ExtensionNodeMethodsGenerator.java, HANDOFF.md
**Exploration:** deep-analysis
**Status:** captured

## D2: Architecture — extension generators as tools in MVEL3

**Choice:** Extension generators live in MVEL3, run as developer tools pointed at a source root (fork or MVEL3), output committed to git
**Alternatives:**
- Generators stay in fork — contradicts goal of minimising fork diff
- Generators produce runtime code (not source modification) — Java doesn't support partial classes
**Rationale:** Generators are build-time tools, not runtime components. Where the tool lives doesn't have to match where its output goes. MVEL3 already depends on javaparser-core which provides metamodel classes and AST manipulation.
**Trade-offs:** Cross-repo generation (MVEL3 tool modifying fork source files) is unusual but workable
**Sources:** Generator.java (base class), ExtensionNodeMethodsGenerator.java
**Exploration:** deep-analysis
**Status:** captured

## D3: #532 blockers are not real for generator move

**Choice:** Treat #532 as unblocked — #529 (MetaModel factory) and #530 (move metamodels) are runtime concerns, not build-time code generation concerns
**Alternatives:**
- Respect original ordering — wait for #529, #530 before moving generators
**Rationale:** Generators need metamodel classes (available via javaparser-core dependency) and node source files (accessed via SourceRoot). They don't use the runtime metamodel registry.
**Trade-offs:** None — the blocks were sequencing assumptions from the initial epic plan, not actual code dependencies
**Sources:** CoreGenerator.java, MvelMetaModel, dependency analysis
**Exploration:** deep-analysis
**Status:** captured

## D4: Generator base class dependency

**Choice:** TBD — extract/duplicate Generator utility methods vs add javaparser-core-generators as build-time dep
**Alternatives:**
- Add javaparser-core-generators as build-time dependency — cleanest, stays in sync, but pulls in all core generators
- Extract addOrReplaceWhenSameSignature + annotateGenerated (~30 lines) to MVEL3 utility class — independent, stable methods unlikely to change
- Move Generator utilities to javaparser-core (fork change) — MVEL3 already depends on this
**Rationale:** Pending user input
**Trade-offs:** Dependency heaviness vs code duplication vs fork change
**Sources:** Generator.java
**Exploration:** pending
**Status:** pending
