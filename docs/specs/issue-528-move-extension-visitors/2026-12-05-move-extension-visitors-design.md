# Move Extension Visitors from Fork to MVEL3

**Issue:** mvel/mvel#528
**Epic:** mvel/mvel#526 (Minimise javaparser-mvel fork diff)
**Date:** 2026-12-05

## Context

Epic #526 step 2. With #527 (visitExtensionNode cascade) landed, the
extension visitor classes in the javaparser-mvel fork can move to MVEL3.
This removes 20 MVEL-specific files from the fork, reducing its diff
against upstream JavaParser.

The ANTLR parser reuses existing JavaParser AST nodes for Java constructs
and MVEL extension nodes for MVEL constructs. No new Java AST node layer
is generated, so all extension visitors are MVEL visitors — no
Java/MVEL sub-layering is needed within this move.

## Scope

Move 20 visitor files from the fork to MVEL3. Drop 1 dead file.

### Files to move

Source: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/`
Target: `src/main/java/org/mvel3/parser/ast/visitor/`

**Interfaces (4):**
- MvelGenericVisitor, MvelVoidVisitor
- DrlGenericVisitor, DrlVoidVisitor

**Adapters (4):**
- MvelGenericVisitorAdapter, MvelVoidVisitorAdapter
- DrlGenericVisitorAdapter, DrlVoidVisitorAdapter

**Defaults (4):**
- MvelGenericVisitorWithDefaults, MvelVoidVisitorWithDefaults
- DrlGenericVisitorWithDefaults, DrlVoidVisitorWithDefaults

**Functional visitors (8):**
- MvelCloneVisitor, MvelEqualsVisitor, MvelHashCodeVisitor, MvelModifierVisitor
- DrlCloneVisitor, DrlEqualsVisitor, DrlHashCodeVisitor, DrlModifierVisitor

### Files to delete (not moved)

- VoidVisitorBridge — empty scaffold, unused

### Files NOT in scope

- Node classes in `org.mvel3.parser.ast.expr` (29 files) — stay in fork, later epic step
- MvelTypeExtractor — already in MVEL3, no changes needed

## Package Organisation

Same package: `org.mvel3.parser.ast.visitor`. After the move, this
package exists only in MVEL3 (not in the fork). No split package.

The node classes remain in `org.mvel3.parser.ast.expr` in the fork —
a different package in a different JAR, which is standard.

No import changes are needed: the visitors import from
`com.github.javaparser.ast.visitor.*` (base visitors) and
`org.mvel3.parser.ast.expr.*` (extension nodes), both provided by the
fork's Maven artifact which MVEL3 already depends on.

## Existing Hierarchy (preserved)

```
GenericVisitor (base JavaParser)
  └── MvelGenericVisitor (24 MVEL extension node visit methods)
        └── DrlGenericVisitor (5 DRL Rule* node visit methods)
```

Same structure for VoidVisitor side. This layering is unchanged.

## Steps

1. Create `src/main/java/org/mvel3/parser/ast/visitor/` in MVEL3
2. Copy 20 files from fork — no modifications
3. Delete 21 files from fork (20 moved + VoidVisitorBridge)
4. Rebuild fork: `mvn clean install` in javaparser-mvel
5. Rebuild MVEL3: `mvn clean test`
6. Verify all tests pass

## Testing

No new tests needed. The existing MVEL3 test suite exercises the
compilation pipeline which uses MvelTypeExtractor (a visitor). The
moved visitors are used by existing code paths — if any import or
classpath issue exists, compilation will fail immediately.

## References

- mvel/mvel#527 — visitExtensionNode cascade (prerequisite, landed)
- mvel/mvel#526 — Epic: Minimise javaparser-mvel fork diff
- MvelTypeExtractor.java — existing MVEL3 visitor using visitExtensionNode
- Mvel3ToJavaParserVisitor.java — confirms ANTLR reuses existing AST nodes
