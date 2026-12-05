# HANDOFF — mvel

## Active Work

**Epic #526** — Minimise javaparser-mvel fork diff. Queue drained — next step needs a new issue.

**Next step:** Step 2 — Move extension visitors from fork to MVEL3 (needs issue filed).

## Epic #526 — Full Layering Steps

| Step | Issue | Status |
|------|-------|--------|
| 1. visitExtensionNode | #527 | DONE — landed on main |
| 2. Move extension visitors to MVEL3 | needs issue | NEXT — unblocked by #527 |
| 3. MetaModel extension factory | needs issue | Design needed |
| 4. Move MvelMetaModel/DrlMetaModel to MVEL3 | needs issue | Blocked on step 3 |
| 5. Move generators to MVEL3 | needs issue | Build config change |
| 6. Clean reset | #525 | After all steps complete |

## Fork Diff Status

Base JavaParser files currently changed:

| File | Change |
|------|--------|
| GenericVisitor | 1 generic `visitExtensionNode` default |
| VoidVisitor | 1 generic `visitExtensionNode` default |
| GenericVisitorWithDefaults | 1 `visitExtensionNode` override |
| VoidVisitorWithDefaults | 1 `visitExtensionNode` override |
| PrettyPrintVisitor | no-op `visitExtensionNode` |
| DefaultPrettyPrinterVisitor | `visitExtensionNode` instanceof dispatch (28 nodes) |
| CloneVisitor | factory pattern |
| EqualsVisitor | factory pattern |
| HashCodeVisitor | factory pattern |
| TypeExtractor | factory + protected fields |
| JavaParserFacade | 1-line create() |
| Expression.java | MVEL type-casting removed |
| Statement.java | MVEL type-casting removed |
| BodyDeclaration.java | MVEL type-casting removed |
| 116 node files | clone() factory |
| 135 metamodel files | regenerated |

**Extension layer** (in fork's `org.mvel3.parser.ast`):
- 29 node classes with `visitExtensionNode` accept() methods
- 12 visitor classes with `visitExtensionNode` instanceof dispatch
- MvelGenericVisitor/MvelVoidVisitor interfaces (unchanged)
- DrlGenericVisitor/DrlVoidVisitor interfaces (unchanged)

**Fork branch:** `spike/511-extension-mode` (unpublished — 2 commits ahead of remote)

## Completed Issues (sessions 5–6)

| Issue | What |
|-------|------|
| #517 | InfixOperatorExpr generated methods |
| #518 | SymbolResolver MVEL node crashes |
| #519 | ExtensionNodeMethodsGenerator |
| #520 | Cast-vs-infix grammar ambiguity |
| #521 | TypeExtractor InfixOperatorExpr override |
| #523 | TypeExtractor layering — factory pattern |
| #524 | MvelTypeExtractor resolution quality |
| #527 | visitExtensionNode cascade (48 fork files + 1 MVEL3 file) |

## Open Issues

- **#522** — Extension PropertyGenerator for notifyPropertyChange (27 nodes)
- **#525** — Clean reset of javaparser-mvel fork branch (after all steps)
- **#526** — Epic: Minimise javaparser-mvel fork diff

## Previous Sessions

### Session 6 (this one)
#527 visitExtensionNode cascade executed. 48 fork files + 1 MVEL3 file. Squashed, landed, published.

### Session 5
#517–#524, #527 started. Full extension layering: generators, grammar fix, TypeExtractor layering, resolution quality, visitExtensionNode design.

### Session 4
#515 — Remove MVEL/DRL from ALL_NODE_CLASSES, generator extension mode.

### Session 3
#511 — Generator extension mode. Tasks 1-10.

### Session 2
#511 — Brainstorming, design spec, implementation plan.

### Session 1
Investigation #507 — ANTLR4/JavaParser AST strategy.
