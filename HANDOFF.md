# HANDOFF — mvel

## Active Work

**Epic #526** — Minimise javaparser-mvel fork diff. Steps 1-2 done, #531 done.

**Next step:** Step 3 — MetaModel extension factory (#529).

## Epic #526 — Full Layering Steps

| Step | Issue | Status |
|------|-------|--------|
| 1. visitExtensionNode | #527 | DONE — landed on main |
| 2. Move extension visitors to MVEL3 | #528 | DONE — 22 files moved, landing this session |
| 3. MetaModel extension factory | #529 | NEXT — design needed |
| 4. Move MvelMetaModel/DrlMetaModel to MVEL3 | #530 | Blocked on #529 |
| 5. Move generators to MVEL3 | #532 | PARTIAL — ExtensionNodeMethodsGenerator moved; 3 remaining |
| 6. Clean reset | #525 | After all steps complete |

**#531 DONE** — Extension generator pipeline in MVEL3. 7 generator classes in `org.mvel3.generator`, all 29 extension nodes now have generated boilerplate. Subsumes #522.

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

**Fork branch:** `spike/511-extension-mode` (unpublished — 4 commits ahead of remote, includes generated boilerplate)

## Completed Issues (sessions 5–8)

| Issue | What |
|-------|------|
| #517 | InfixOperatorExpr generated methods |
| #518 | SymbolResolver MVEL node crashes |
| #519 | ExtensionNodeMethodsGenerator |
| #520 | Cast-vs-infix grammar ambiguity |
| #521 | TypeExtractor InfixOperatorExpr override |
| #522 | Extension PropertyGenerator (subsumed by #531) |
| #523 | TypeExtractor layering — factory pattern |
| #524 | MvelTypeExtractor resolution quality |
| #527 | visitExtensionNode cascade (48 fork files + 1 MVEL3 file) |
| #528 | Move extension visitors (22 files fork→MVEL3, +DrlExpressions discovered) |
| #531 | Extension generator pipeline — accept, property, remove, replace for all 29 nodes |

## Open Issues

- **#525** — Clean reset of javaparser-mvel fork branch (after all steps)
- **#526** — Epic: Minimise javaparser-mvel fork diff
- **#529** — MetaModel extension factory (epic step 3)
- **#530** — Move MvelMetaModel/DrlMetaModel (epic step 4, blocked by #529)
- **#532** — Move remaining extension generators (3 of 4 still in fork)

## Previous Sessions

### Session 8
#531 extension generator pipeline. Moved ExtensionNodeMethodsGenerator from fork to MVEL3. Created ExtensionGenerator base class (zero new dependencies — just javaparser-core). Built 4 new generators: ExtensionAcceptGenerator (visitExtensionNode), ExtensionPropertyGenerator (getters/setters with conditional ObservableProperty), ExtensionRemoveMethodGenerator, ExtensionReplaceMethodGenerator. Ran against all 29 extension nodes — 333 lines added, 252 removed in fork. 2308 MVEL3 tests pass. Subsumes #522. Key architectural decision: generators are tools in MVEL3, output committed to fork.

### Session 7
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
