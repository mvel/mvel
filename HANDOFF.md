# HANDOFF — mvel

## Active Work

**Epic #526** — Minimise javaparser-mvel fork diff. Step 2 done — next is step 3.

**Next step:** Step 3 — MetaModel extension factory (#529), then #531 (generate BigDecimalLiteralExpr/InfixOperatorExpr boilerplate).

## Epic #526 — Full Layering Steps

| Step | Issue | Status |
|------|-------|--------|
| 1. visitExtensionNode | #527 | DONE — landed on main |
| 2. Move extension visitors to MVEL3 | #528 | DONE — 22 files moved, landing this session |
| 3. MetaModel extension factory | #529 | NEXT — design needed |
| 4. Move MvelMetaModel/DrlMetaModel to MVEL3 | #530 | Blocked on #529 |
| 5. Move generators to MVEL3 | needs issue | Build config change |
| 6. Clean reset | #525 | After all steps complete |

**New:** #531 — Generate boilerplate for BigDecimalLiteralExpr and InfixOperatorExpr via generator pipeline. Proof-of-concept for making extension node generation work, prerequisite for confident node moves.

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
| RuleDeclaration.java | getDrlVoidVisitor() removed (circular dep) |
| 116 node files | clone() factory |
| 135 metamodel files | regenerated |

**Extension layer** (in fork's `org.mvel3.parser.ast`):
- 29 node classes with `visitExtensionNode` accept() methods (still in fork)
- Visitor package **empty** — all 22 visitors/utilities now in MVEL3

**Fork branch:** `spike/511-extension-mode` (unpublished — 3 commits ahead of remote)

## Completed Issues (sessions 5–7)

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
| #528 | Move extension visitors (22 files fork→MVEL3, +DrlExpressions discovered) |

## Open Issues

- **#522** — Extension PropertyGenerator for notifyPropertyChange (27 nodes)
- **#525** — Clean reset of javaparser-mvel fork branch (after all steps)
- **#526** — Epic: Minimise javaparser-mvel fork diff
- **#529** — MetaModel extension factory (epic step 3)
- **#530** — Move MvelMetaModel/DrlMetaModel (epic step 4, blocked by #529)
- **#531** — Generate boilerplate for BigDecimalLiteralExpr/InfixOperatorExpr

## Previous Sessions

### Session 7 (this one)
#528 move extension visitors. 22 files (20 visitors + MvelExpressions + DrlExpressions discovered) moved from fork to MVEL3. VoidVisitorBridge dropped. RuleDeclaration.getDrlVoidVisitor() removed to break circular dependency. Filed #529, #530, #531 for next epic steps.

### Session 6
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
