# Design: Decouple fork printer from extension nodes (#533)

## Problem

The fork's `DefaultPrettyPrinterVisitor` (DPPV) and `ConcreteSyntaxModel` (CSM)
directly reference 29 extension node types from `org.mvel3.parser.ast.expr`. This
compile-time coupling prevents deleting extension node source files from the fork
even after they've been moved to MVEL3's `mvel3-ast` module (#530).

Additionally, `MVELPrintVisitor` in `mvel3-core` extends the fork's DPPV and
overrides every extension visit method. It predates the generated visitor
architecture and contains legacy workarounds that duplicate or shadow the fork's
implementations.

## Approach

Delete all extension node knowledge from the fork's printer infrastructure.
MVEL3's generated visitor hierarchy already handles dispatch via
`visitExtensionNode`. Audit and clean MVELPrintVisitor to remove legacy code.

## Fork changes

### DefaultPrettyPrinterVisitor

**Delete:**
- All 29 extension `visit()` methods (lines 2210-2506) — each one is either
  duplicated or intentionally overridden by MVELPrintVisitor
- The `visitContextStatement` private helper method (lines 2508-2525) — only
  used by `visit(ModifyStatement)` and `visit(WithStatement)`, both deleted
- The `visitExtensionNode` instanceof cascade (lines 2528-2641)
- All 31 `import org.mvel3.*` statements (lines 146-176)

**Result:** DPPV falls back to the `VoidVisitor` interface default for
`visitExtensionNode`, which throws `UnsupportedOperationException`. This is
correct — any code that needs to print extension nodes must use a visitor that
overrides `visitExtensionNode` (like MVELPrintVisitor via the generated visitor
chain).

### ConcreteSyntaxModel

**Delete:**
- All 29 `none()` stub entries for `org.mvel3` types (lines 207-235)

**Modify:**
- `forClass()` (line 257): add a fallback for extension nodes. When a node class
  is not in the map, check if it is an extension node (registered in
  `MetaModelRegistry`) and return `none()` instead of throwing. This prevents
  runtime crashes when the CSM infrastructure (CsmSingleReference, CsmList)
  walks into extension nodes during tree traversal.

Since extension nodes are only in `MetaModelRegistry` (not in
`JavaParserMetaModel.getNodeMetaModels()`), the validation at line 236 already
excludes them. The `none()` stubs exist purely to prevent `forClass()` crashes.

The fix: in `forClass()`, when a class is not in the map, check
`MetaModelRegistry.getInstance().getAllNodeMetaModels()` to see if it is a
registered extension node. If so, return `none()`. If not, throw as before.
This keeps the error for genuinely unknown nodes while tolerating extensions.

## MVEL3 changes

### MVELPrintVisitor audit

MVELPrintVisitor currently overrides every extension visit method from DPPV.
After DPPV's methods are deleted, MVELPrintVisitor's overrides now override the
generated visitor methods instead (from `DrlVoidVisitor` → `MvelVoidVisitor` chain).

Audit each method:

| Method | Fork DPPV | MVELPrintVisitor | Action |
|--------|-----------|------------------|--------|
| `visit(InlineCastExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(BigDecimalLiteralExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(BigIntegerLiteralExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(DrlNameExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(DrlxExpression)` | Real logic | Identical override | Keep in MVEL |
| `visit(FullyQualifiedInlineCastExpr)` | Real logic | Empty (commented out) | Review — may be intentional |
| `visit(HalfBinaryExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(HalfPointFreeExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(PointFreeExpr)` | Empty stub | Real logic | Keep in MVEL |
| `visit(ListCreationLiteralExpressionElement)` | Empty stub | Real logic | Keep in MVEL |
| `visit(ListCreationLiteralExpression)` | Empty stub | Real logic | Keep in MVEL |
| `visit(MapCreationLiteralExpressionKeyValuePair)` | Empty stub | Real logic | Keep in MVEL |
| `visit(MapCreationLiteralExpression)` | Empty stub | Real logic | Keep in MVEL |
| `visit(NullSafeFieldAccessExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(NullSafeMethodCallExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(TemporalLiteralChunkExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(TemporalLiteralExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(TemporalLiteralInfiniteChunkExpr)` | Real logic | Identical override | Keep in MVEL |
| `visit(ModifyStatement)` | Real logic | Identical override | Keep in MVEL |
| `visit(WithStatement)` | Real logic | Identical override | Keep in MVEL |
| `visit(CompactWithExpression)` | Real logic | Different impl | Keep MVEL version |
| `visit(OOPathChunk)` | Real logic | Empty override | Review — may be intentional |
| `visit(OOPathExpr)` | Real logic | Different impl | Keep MVEL version |
| `visit(RuleBody)` | Real logic | Empty override | Review — DRL-specific, likely intentional |
| `visit(RuleConsequence)` | Real logic | Empty override | Review — DRL-specific, likely intentional |
| `visit(RuleDeclaration)` | Real logic | Different impl | Keep MVEL version |
| `visit(RuleJoinedPatterns)` | Real logic | Empty override | Review — DRL-specific, likely intentional |
| `visit(RulePattern)` | Real logic | Empty override | Review — DRL-specific, likely intentional |
| `visit(InfixOperatorExpr)` | Not present | Real logic | Keep in MVEL |

The empty overrides for DRL-specific nodes (RuleBody, RuleConsequence,
RuleJoinedPatterns, RulePattern, OOPathChunk) are likely intentional —
MVELPrintVisitor is used by the MVEL transpiler, not the DRL compiler.
These nodes appear in the AST when parsing DRL but the MVEL transpiler
doesn't need to pretty-print them.

### visitContextStatement

The `visitContextStatement` helper exists in both DPPV (private) and
MVELPrintVisitor (public, different implementation). After DPPV's version
is deleted, MVELPrintVisitor's version remains and is used by its
`visit(ModifyStatement)` and `visit(WithStatement)`.

## Verification

1. Fork builds without `org.mvel3` on the classpath (the goal)
2. MVEL3 `mvn clean test` — 2298 tests pass
3. `PrintUtil.printNode()` produces correct output for all extension node types
   used in existing test cases

## References

- #527 — visitExtensionNode cascade (established the pattern)
- #528 — Move extension visitors to MVEL3
- #530 — Move MetaModel classes to MVEL3
- #532 — Move extension generators to MVEL3
- DefaultPrettyPrinterVisitor.java (fork) — lines 2210-2641
- ConcreteSyntaxModel.java (fork) — lines 207-241
- MVELPrintVisitor.java (mvel3-core) — full file
- ExtensionVisitorClassGenerator.java (mvel3-generators)
- MetaModelRegistry.java (fork) — extension node registration
- VoidVisitor.java:342 (fork) — visitExtensionNode default
