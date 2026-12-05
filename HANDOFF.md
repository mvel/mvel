# HANDOFF — mvel

## Active Work

**Epic #526** — Minimise javaparser-mvel fork diff. Active step: **#527 — visitExtensionNode refactor**.

**Branch:** `issue-527-visit-extension-node` (mvel) + `spike/511-extension-mode` (javaparser-mvel)

**State:** visitExtensionNode cascade COMPLETE. All 2298 MVEL3 tests pass. Fork compiles cleanly (0 errors).

### What was done (this session)

**javaparser-mvel fork** (`spike/511-extension-mode`, 2 commits, 48 files):
- GenericVisitor/VoidVisitor: removed 29 MVEL default methods, added 1 `visitExtensionNode` default
- GenericVisitorWithDefaults/VoidVisitorWithDefaults: removed 29 MVEL overrides, added 1 `visitExtensionNode` override
- DefaultVisitorAdapter: removed 28 MVEL overrides, added 1 `visitExtensionNode` override
- PrettyPrintVisitor: removed 28 empty MVEL stubs, added no-op `visitExtensionNode`
- DefaultPrettyPrinterVisitor: removed `@Override` from 28 MVEL methods, added instanceof dispatch `visitExtensionNode`
- 29 node accept() methods: `v.visit(this, arg)` → `v.visitExtensionNode(this, arg)`
- 12 extension visitors: added `visitExtensionNode` instanceof dispatch chain
  - MvelCloneVisitor, MvelEqualsVisitor, MvelHashCodeVisitor, MvelModifierVisitor (24 MVEL nodes each)
  - MvelGenericVisitorAdapter, MvelVoidVisitorAdapter (24 MVEL nodes each)
  - DrlCloneVisitor, DrlEqualsVisitor, DrlHashCodeVisitor, DrlModifierVisitor (5 DRL nodes each)
  - DrlGenericVisitorAdapter, DrlVoidVisitorAdapter (5 DRL nodes each)

**MVEL3 repo** (`issue-527-visit-extension-node`, 1 commit):
- MvelTypeExtractor: added `visitExtensionNode` dispatch for all 29 extension nodes

## What Was Done This Session

### Completed issues (#517–#524)

1. **#517** — InfixOperatorExpr generated methods (notifyPropertyChange, getMetaModel, clone)
2. **#518** — SymbolResolver MVEL node crashes (verified existing fix)
3. **#519** — ExtensionNodeMethodsGenerator — generates getMetaModel() and clone() for 30 extension nodes
4. **#520** — Cast-vs-infix grammar ambiguity — 4 test errors eliminated (2298→0)
5. **#521** — TypeExtractor InfixOperatorExpr override
6. **#523** — TypeExtractor layering — factory pattern, MvelTypeExtractor extracted
7. **#524** — MvelTypeExtractor resolution quality fixes + moved to MVEL3 repo

### Filed issues

- **#522** — Extension PropertyGenerator for notifyPropertyChange (27 nodes missing observer notifications)
- **#525** — Clean reset of javaparser-mvel fork branch
- **#526** — Epic: Minimise javaparser-mvel fork diff — full extension layering
- **#527** — visitExtensionNode: replace MVEL defaults with generic dispatch

## visitExtensionNode Design (#527)

Replace 29 MVEL-specific default methods on GenericVisitor/VoidVisitor with ONE generic dispatch method:

```java
// GenericVisitor — zero MVEL imports, zero MVEL references
default <N extends Node> R visitExtensionNode(N n, A arg) {
    throw new UnsupportedOperationException(n.getClass().getSimpleName());
}

// VoidVisitor — same pattern
default <N extends Node> void visitExtensionNode(N n, A arg) {
    throw new UnsupportedOperationException(n.getClass().getSimpleName());
}
```

### Cascade of changes needed

**1. GenericVisitor.java** — Remove 29 MVEL imports + 29 default methods. Add 1 `visitExtensionNode` default + `import Node`. **DONE BUT REVERTED** (needs cascade to compile).

**2. VoidVisitor.java** — Same as above. **DONE BUT REVERTED**.

**3. GenericVisitorWithDefaults.java** — Remove 29 MVEL override methods. Add 1 `visitExtensionNode` override that calls `defaultAction(n, arg)`. Remove all MVEL imports.

**4. VoidVisitorWithDefaults.java** — Same as above.

**5. All 29 non-abstract MVEL/DRL node `accept()` methods** — Change:
```java
// Before
return v.visit(this, arg);     // GenericVisitor
v.visit(this, arg);            // VoidVisitor

// After  
return v.visitExtensionNode(this, arg);
v.visitExtensionNode(this, arg);
```

Files: InlineCastExpr, BigDecimalLiteralExpr, BigIntegerLiteralExpr, DrlNameExpr, DrlxExpression, FullyQualifiedInlineCastExpr, HalfBinaryExpr, HalfPointFreeExpr, PointFreeExpr, ListCreationLiteralExpression, ListCreationLiteralExpressionElement, MapCreationLiteralExpression, MapCreationLiteralExpressionKeyValuePair, NullSafeFieldAccessExpr, NullSafeMethodCallExpr, TemporalLiteralChunkExpr, TemporalLiteralExpr, TemporalLiteralInfiniteChunkExpr, ModifyStatement, WithStatement, CompactWithExpression, OOPathChunk, OOPathExpr, RuleBody, RuleConsequence, RuleDeclaration, RuleJoinedPatterns, RulePattern, InfixOperatorExpr.

**6. Extension visitors** — MvelCloneVisitor, MvelEqualsVisitor, MvelHashCodeVisitor, MvelModifierVisitor + Drl variants need `visitExtensionNode` override with instanceof dispatch chain:
```java
@Override
public <N extends Node> Visitable visitExtensionNode(N n, Object arg) {
    if (n instanceof InlineCastExpr) return visit((InlineCastExpr) n, arg);
    if (n instanceof DrlNameExpr) return visit((DrlNameExpr) n, arg);
    // ... all 29 nodes
    return super.visitExtensionNode(n, arg);
}
```
The existing `visit(InlineCastExpr)` etc. methods stay — they contain the actual cloning/equality/hashing logic. Only the dispatch entry point changes.

**7. DefaultVisitorAdapter** (symbol solver) — Remove 29 MVEL override methods. Add 1 `visitExtensionNode` override.

**8. MvelTypeExtractor** (MVEL3 repo) — The visit methods stay as they are (they're called by the visitExtensionNode dispatch chain, not directly by accept). But it needs a `visitExtensionNode` override for type resolution dispatch.

### Error count

88 "does not override" errors when GenericVisitor/VoidVisitor are changed. These are:
- 29 in GenericVisitorWithDefaults
- 29 in VoidVisitorWithDefaults
- ~30 in DefaultVisitorAdapter and other adapters

Plus accept() errors in the 29 node classes (not counted above because they error differently).

### Execution strategy

Do it in one pass — change all files together, compile, fix. The changes are mechanical:
1. GenericVisitor + VoidVisitor (already written, just re-apply)
2. WithDefaults adapters (remove 29 methods, add 1)
3. DefaultVisitorAdapter (remove 29 methods, add 1)
4. Node accept() methods (s/v.visit/v.visitExtensionNode/ — 29 files, 2 methods each)
5. Extension visitors (add visitExtensionNode dispatch, keep existing visit methods)
6. Compile, fix any misses
7. Rebuild + install fork
8. Run MVEL3 tests

## Fork Diff Status After This Session

Base JavaParser files currently changed:

| File | Change | After #527 |
|------|--------|-----------|
| GenericVisitor | 29 MVEL defaults | 1 generic `visitExtensionNode` |
| VoidVisitor | 29 MVEL defaults | 1 generic `visitExtensionNode` |
| GenericVisitorWithDefaults | 29 MVEL overrides | 1 override |
| VoidVisitorWithDefaults | 29 MVEL overrides | 1 override |
| CloneVisitor | factory pattern | unchanged |
| EqualsVisitor | factory pattern | unchanged |
| HashCodeVisitor | factory pattern | unchanged |
| TypeExtractor | factory + protected fields | unchanged |
| JavaParserFacade | 1-line create() | unchanged |
| Expression.java | MVEL type-casting removed | unchanged |
| Statement.java | MVEL type-casting removed | unchanged |
| BodyDeclaration.java | MVEL type-casting removed | unchanged |
| 116 node files | clone() factory | unchanged |
| 135 metamodel files | regenerated | unchanged |

## Epic #526 — Full Layering Steps

| Step | Issue | Status |
|------|-------|--------|
| 1. visitExtensionNode | #527 | DONE — 48 fork files + 1 MVEL3 file, all tests pass |
| 2. Move extension visitors to MVEL3 | needs issue | Blocked on #527 |
| 3. MetaModel extension factory | needs issue | Design needed |
| 4. Move MvelMetaModel/DrlMetaModel to MVEL3 | needs issue | Blocked on step 3 |
| 5. Move generators to MVEL3 | needs issue | Build config change |
| 6. Clean reset | #525 | After all steps complete |

## Key Files

**javaparser-mvel fork** (`spike/511-extension-mode`):
- `javaparser-core/src/.../visitor/GenericVisitor.java` — visitor interface
- `javaparser-core/src/.../visitor/VoidVisitor.java` — visitor interface
- `javaparser-core/src/.../visitor/GenericVisitorWithDefaults.java` — adapter
- `javaparser-core/src/.../visitor/VoidVisitorWithDefaults.java` — adapter
- `javaparser-core/src/main/java/org/mvel3/parser/ast/expr/*.java` — 29 node classes with accept()
- `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/Mvel*.java` — extension visitors
- `javaparser-symbol-solver-core/.../DefaultVisitorAdapter.java` — solver adapter

**MVEL3 repo** (`issue-527-visit-extension-node`):
- `src/main/java/org/mvel3/MvelTypeExtractor.java` — type resolution
- `src/main/java/org/mvel3/MVELCompiler.java` — factory registrations

## Previous Sessions

### Session 5 (this one)
#517–#524, #527 started. Full extension layering: generators, grammar fix, TypeExtractor layering, resolution quality, visitExtensionNode design.

### Session 4
#515 — Remove MVEL/DRL from ALL_NODE_CLASSES, generator extension mode.

### Session 3
#511 — Generator extension mode. Tasks 1-10.

### Session 2
#511 — Brainstorming, design spec, implementation plan.

### Session 1
Investigation #507 — ANTLR4/JavaParser AST strategy.
