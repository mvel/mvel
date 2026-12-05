# HANDOFF — mvel

## Last Session

Restructured MVEL3 from single-module to three-module Maven project (mvel3-ast, mvel3-generators, mvel3-core). Added MetaModelRegistry to the fork for extension metamodel decoupling. Copied 33 extension node classes and 35 MetaModel classes from fork to mvel3-ast. Fork copies remain — printer needs decoupling first (filed as #533).

## Immediate Next Step

Batch 3: move the 5 existing generators + tests from mvel3-core to mvel3-generators module, then port ExtensionVisitorClassGenerator and ExtensionTypeCastingGenerator from fork. Watch the `provided` scope on mvel3-generators — `exec:java` excludes provided from classpath.

## Cross-Module

Fork (javaparser-mvel, branch `spike/511-extension-mode`): MetaModelRegistry committed. Extension nodes + MetaModel still duplicated — blocked by #533 (printer decoupling).

## References

- `.plan` — queue with batch/task progress
- `JOURNAL.md` — session decisions and discoveries
- `docs/specs/issue-532-move-extension-generators/` — design spec + implementation plan
- `docs/blog/2026-12-05-mdp06-multi-module-restructure.md` — diary entry
- Fork commit: `ab8df1789` (MetaModelRegistry)

## Epic #526 — Full Layering Steps

| Step | Issue | Status |
|------|-------|--------|
| 1. visitExtensionNode | #527 | DONE |
| 2. Move extension visitors to MVEL3 | #528 | DONE |
| 3. MetaModel extension factory | #529 | DONE — MetaModelRegistry in fork |
| 4. Move MvelMetaModel/DrlMetaModel to MVEL3 | #530 | PARTIAL — copied to mvel3-ast, fork copies remain (#533) |
| 5. Move generators to MVEL3 | #532 | IN PROGRESS — Batch 3 remaining |
| 6. Clean reset | #525 | After all steps complete |

## Open Issues

- **#525** — Clean reset of javaparser-mvel fork branch (after all steps)
- **#526** — Epic: Minimise javaparser-mvel fork diff
- **#529** — MetaModel extension factory (registry done, issue can be closed)
- **#530** — Move MvelMetaModel/DrlMetaModel (copied, fork deletion blocked by #533)
- **#532** — Move remaining extension generators (Batch 3: 3 tasks)
- **#533** — Decouple fork printer from extension nodes (new, filed this session)

## Previous Sessions

### Session 9 (this session)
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
