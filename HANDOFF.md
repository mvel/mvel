# HANDOFF — mvel

## Last Session

Completed Batch 3 of #532: moved all 7 generators + 5 tests from mvel3-core to mvel3-generators (100% rename detection). Ported ExtensionVisitorClassGenerator (10 visitor classes per layer) and ExtensionTypeCastingGenerator from fork. Added visitExtensionNode dispatch to generated concrete visitors. Wired exec-maven-plugin for build-time generation (generate-sources phase). Deleted 22 hand-written visitor/type-casting files (5,823 lines removed). Also closed #529 (MetaModelRegistry done) and #530 (MetaModel classes in mvel3-ast). 2298 tests pass.

## Immediate Next Step

Run `work end` to land #532, #529, and #530 (3 done items waiting). Then start #533 — decouple fork's DefaultPrettyPrinterVisitor and ConcreteSyntaxModel from extension node types. This is fork work (javaparser-mvel), not MVEL3.

## Cross-Module

Fork (javaparser-mvel, branch `spike/511-extension-mode`): MetaModelRegistry committed. Extension nodes + MetaModel still duplicated — blocked by #533 (printer decoupling).

## References

- `.plan` — queue with batch/task progress
- `JOURNAL.md` — session decisions and discoveries
- `docs/specs/issue-532-move-extension-generators/` — design spec + implementation plan
- `docs/blog/2026-12-05-mdp06-multi-module-restructure.md` — diary entry (revised this session)
- Fork commit: `ab8df1789` (MetaModelRegistry)

## Epic #526 — Full Layering Steps

| Step | Issue | Status |
|------|-------|--------|
| 1. visitExtensionNode | #527 | DONE |
| 2. Move extension visitors to MVEL3 | #528 | DONE |
| 3. MetaModel extension factory | #529 | DONE — MetaModelRegistry in fork |
| 4. Move MvelMetaModel/DrlMetaModel to MVEL3 | #530 | DONE — copied to mvel3-ast, fork copies remain (#533) |
| 5. Move generators to MVEL3 | #532 | DONE — all 3 batches complete, build-time generation wired |
| 6. Clean reset | #525 | After #533 (printer decoupling) |

## Open Issues

- **#525** — Clean reset of javaparser-mvel fork branch (after #533)
- **#526** — Epic: Minimise javaparser-mvel fork diff
- **#533** — Decouple fork printer from extension nodes (next up)

## Previous Sessions

### Session 10 (this session)
Batch 3 of #532. Moved generators to mvel3-generators module. Ported ExtensionVisitorClassGenerator and ExtensionTypeCastingGenerator from fork. Added visitExtensionNode dispatch generation. Wired exec-maven-plugin for build-time generation. Deleted 22 hand-written files (5,823 lines). Closed #529, #530. `classpathScope=compile` solved the provided-scope issue.

### Session 9
#529/#530/#532 combined. MetaModelRegistry (ConcurrentHashMap-based, self-registering static initialisers). Three-module restructure: `mvel3-ast` (68 files — nodes + metamodel), `mvel3-generators` (empty skeleton), `mvel3-core` (all existing source). Discovery: fork's DefaultPrettyPrinterVisitor and ConcreteSyntaxModel directly reference extension nodes — filed #533. 2308 tests pass.

### Session 8
#531 extension generator pipeline. Moved ExtensionNodeMethodsGenerator from fork to MVEL3. Created ExtensionGenerator base class. Built 4 new generators. Ran against all 29 extension nodes. Subsumes #522.

### Session 7
#528 move extension visitors. 22 files moved from fork to MVEL3. Filed #529, #530, #531.

### Session 6
#527 visitExtensionNode cascade. 48 fork files + 1 MVEL3 file. Squashed, landed, published.

### Session 5
#517–#524, #527 started. Full extension layering.

### Session 4
#515 — Remove MVEL/DRL from ALL_NODE_CLASSES.

### Session 3
#511 — Generator extension mode. Tasks 1-10.

### Session 2
#511 — Brainstorming, design spec, implementation plan.

### Session 1
Investigation #507 — ANTLR4/JavaParser AST strategy.
