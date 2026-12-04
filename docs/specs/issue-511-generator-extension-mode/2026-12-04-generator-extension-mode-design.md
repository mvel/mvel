# Design: Generator Extension Mode for MVEL Visitors/Metamodel

**Issue:** mvel/mvel#511
**Status:** Design
**Date:** 2026-12-04
**Depends on:** #507 investigation (ANTLR4/JavaParser AST strategy)

## Problem

The javaparser-mvel fork's code generation pipeline is monolithic. When MVEL AST nodes are registered in `ALL_NODE_CLASSES` (MetaModelGenerator.java lines 199-230, ~30 nodes), the generators inject MVEL-specific methods into **19 base JavaParser files** (~9000 lines of diff):

| Coupling point | Base files modified |
|---|---|
| Visitor interfaces | GenericVisitor, VoidVisitor (visit method signatures) |
| Visitor implementations | CloneVisitor, EqualsVisitor, HashCodeVisitor, ModifierVisitor, all adapters (~13 files, full clone/equals/hash logic) |
| Type casting | Expression.java, Statement.java — generated isX()/asX()/toX()/ifX() methods |
| MetaModel | JavaParserMetaModel.java — node registration and property metadata |

Every upstream JavaParser release requires rebasing across all modified files.

## Goal

**Zero base-file modifications for visitor implementations, type casting, and metamodel.** The fork diff shrinks to:
- GenericVisitor/VoidVisitor: MVEL visit methods as default methods (imports + one-line throwing defaults)
- Generator infrastructure: teaching MetaModelGenerator and CoreGenerator to produce extension classes

MVEL-specific visitors, metamodel, and type casting helpers become **new files** in the `org.mvel3` package, not modifications to `com.github.javaparser` files.

## Architecture: Three-Layer Extension Model

```
Layer 0: Canonical JavaParser (unmodified dependency)
  ├─ GenericVisitor<R,A>        (Java node visit methods — abstract)
  ├─ VoidVisitor<A>             (Java node visit methods — abstract)
  ├─ CloneVisitor               (Java node clone logic)
  ├─ EqualsVisitor              (Java node equals logic)
  ├─ JavaParserMetaModel        (Java node metamodel)
  └─ Expression.java            (Java type casting: isX/asX)

Layer 1: MVEL extension (generated, extends Layer 0)
  ├─ GenericVisitor             (MVEL visit methods added as defaults)
  ├─ VoidVisitor                (MVEL visit methods added as defaults)
  ├─ MvelGenericVisitor extends GenericVisitor  (MVEL visit methods — abstract)
  ├─ MvelVoidVisitor extends VoidVisitor        (MVEL visit methods — abstract)
  ├─ MvelCloneVisitor extends CloneVisitor      (MVEL node clone logic)
  ├─ MvelEqualsVisitor extends EqualsVisitor    (MVEL node equals logic)
  ├─ MvelHashCodeVisitor extends HashCodeVisitor
  ├─ MvelModifierVisitor extends ModifierVisitor
  ├─ Mvel*Adapter classes       (all adapter extensions)
  ├─ MvelMetaModel extends JavaParserMetaModel  (MVEL node registration)
  ├─ MvelExpressions            (static isX/asX utility class)
  └─ MVEL AST node classes      (InlineCastExpr, NullSafeFieldAccessExpr, ...)

Layer 2: DRL extension (generated, extends Layer 1)
  ├─ GenericVisitor             (DRL visit methods added as defaults)
  ├─ VoidVisitor                (DRL visit methods added as defaults)
  ├─ DrlGenericVisitor extends MvelGenericVisitor
  ├─ DrlVoidVisitor extends MvelVoidVisitor
  ├─ DrlCloneVisitor extends MvelCloneVisitor
  ├─ DrlMetaModel extends MvelMetaModel
  ├─ DrlExpressions             (static isX/asX for DRL nodes)
  └─ DRL AST node classes       (RuleDeclaration, RuleBody, OOPathExpr, ...)
```

Each layer is a monolithic compiled block — all nodes, visitors, metamodel, and accept() methods for that layer are generated together. Layers depend on each other through Java's standard inheritance. Visitors extend, they do not wrap.

## accept() Dispatch — Spike Validated

The fundamental constraint: `Node.accept(GenericVisitor<R,A> v)` calls `v.visit(this, arg)`. For this to compile, `GenericVisitor` must have a visit method for each node type.

**Solution:** MVEL visit methods on GenericVisitor/VoidVisitor become `default` methods that throw `UnsupportedOperationException`. This was validated by a spike (branch `spike/511-extension-mode` in javaparser-mvel, commit `03c281ec3`):

1. All ~28 MVEL visit methods converted from abstract to default (throwing)
2. CloneVisitor's `visit(InlineCastExpr)` removed (inherits throwing default)
3. Full project compiled successfully — javaparser-core, symbol-solver, all modules

**Runtime behavior:**
- A base `GenericVisitor` encountering an MVEL node hits the default and throws — correct, because a pure Java visitor should not encounter MVEL nodes
- A `MvelCloneVisitor extends CloneVisitor` overrides the defaults with real clone logic — Java virtual dispatch routes correctly
- accept() needs no casting — standard double dispatch through the interface contract

**Fork diff impact:**
- GenericVisitor.java: ~28 import lines + ~28 one-line default methods (small, mechanical)
- VoidVisitor.java: same
- CloneVisitor.java: **zero diff** (MVEL implementations removed, defaults inherited)
- EqualsVisitor.java: **zero diff**
- All other implementations: **zero diff**
- Expression.java: **zero diff** (isX/asX moved to MvelExpressions utility)
- JavaParserMetaModel.java: **zero diff** (MVEL nodes moved to MvelMetaModel)

## Token Layering

MVEL3 uses ANTLR4, not JavaCC. The `JavaToken.Kind` enum is generated from JavaCC constants and is irrelevant to the MVEL parser path. ANTLR4's grammar import chain handles token layering naturally — each layer's lexer grammar extends the previous one, and ANTLR manages token type numbering automatically.

The current `TokenRangeConverter` creates JavaTokens with `kind=0` (a placeholder) because the ANTLR4 path does not participate in the JavaCC token kind system. This is acceptable for now — no MVEL3 code path dispatches on JavaToken kind.

## ANTLR Grammar Layering

ANTLR4 supports transitive grammar imports (confirmed by documentation research):
- `DrlParser.g4` importing `MvelParser.g4` importing `JavaParser.g4` works
- Depth-first traversal: DRL rules override MVEL rules, which override Java rules
- Grammar options (`tokenVocab`, `superClass`) do not propagate — each layer must redeclare them

This means the three-layer grammar chain is fully supported at the ANTLR level, matching the three-layer visitor/metamodel chain.

## Generator Changes

### MetaModelGenerator

**Current:** Single `ALL_NODE_CLASSES` list. Generates one `JavaParserMetaModel` class.

**Extension mode:** Accept a configuration specifying:
- `extensionPrefix`: "Mvel" or "Drl"
- `extensionNodeClasses`: list of node classes for this layer
- `parentMetaModel`: "JavaParserMetaModel" or "MvelMetaModel"
- `outputPackage`: "org.mvel3.parser.ast.visitor" (or similar)

Generates `MvelMetaModel extends JavaParserMetaModel` with only MVEL node registrations. Base `JavaParserMetaModel` is unmodified.

### CoreGenerator (Visitor Generators)

**Current:** Each `VisitorGenerator` subclass targets a hardcoded class name and package. Iterates all nodes from `JavaParserMetaModel.getNodeMetaModels()`.

**Extension mode:** Each visitor generator accepts:
- `extensionPrefix`: "Mvel"
- `parentVisitorClass`: "CloneVisitor" → generates "MvelCloneVisitor extends CloneVisitor"
- `extensionNodes`: only MVEL nodes (not all nodes)
- `outputSourceRoot`: target source root for generated files

For the base visitor interfaces (GenericVisitor, VoidVisitor), the generator adds default methods for extension nodes instead of abstract methods.

For implementation visitors (CloneVisitor, EqualsVisitor, etc.), the generator creates a NEW class that extends the base and overrides only the extension node visit methods.

### TypeCastingGenerator

**Current:** Generates isX()/asX()/toX()/ifX() into base classes (Expression.java, Statement.java).

**Extension mode:** Generates a static utility class `MvelExpressions` with:
```java
public static boolean isInlineCastExpr(Expression expr) { return expr instanceof InlineCastExpr; }
public static InlineCastExpr asInlineCastExpr(Expression expr) { ... }
public static Optional<InlineCastExpr> toInlineCastExpr(Expression expr) { ... }
public static void ifInlineCastExpr(Expression expr, Consumer<InlineCastExpr> action) { ... }
```

### AcceptGenerator

**Current:** Generates `accept(GenericVisitor v) { return v.visit(this, arg); }` for all nodes.

**No change needed.** The accept() method signature stays the same. The default method on GenericVisitor provides the compile-time contract. Runtime dispatch handles the rest.

## Node Partitioning (Preliminary)

**MVEL layer nodes** (pure expression language, used by MVEL3 standalone):
InlineCastExpr, FullyQualifiedInlineCastExpr, BigDecimalLiteralExpr, BigIntegerLiteralExpr,
DrlNameExpr, DrlxExpression, NullSafeFieldAccessExpr, NullSafeMethodCallExpr,
HalfBinaryExpr, HalfPointFreeExpr, PointFreeExpr, InfixOperatorExpr,
ListCreationLiteralExpression, ListCreationLiteralExpressionElement,
MapCreationLiteralExpression, MapCreationLiteralExpressionKeyValuePair,
TemporalChunkExpr, TemporalLiteralChunkExpr, TemporalLiteralExpr, TemporalLiteralInfiniteChunkExpr,
AbstractContextStatement, ModifyStatement, WithStatement, CompactWithExpression,
OOPathChunk, OOPathExpr

**DRL layer nodes** (rule language, Drools-specific):
RuleItem, RulePattern, RuleJoinedPatterns, RuleConsequence, RuleBody, RuleDeclaration

Note: OOPathChunk/OOPathExpr are currently referenced in MVEL3's main source (MVELPrintVisitor, parser tests) so they belong in the MVEL layer for now. DrlNameExpr and DrlxExpression also belong in MVEL despite the "Drl" prefix — they are used by MVEL3 itself.

## Migration Path

1. **Generator infrastructure** — add extension mode to MetaModelGenerator and CoreGenerator in javaparser-mvel fork
2. **Split ALL_NODE_CLASSES** — move MVEL nodes to MVEL_NODE_CLASSES, DRL nodes to DRL_NODE_CLASSES
3. **Generate extension classes** — run generators in extension mode, producing MvelGenericVisitor, MvelCloneVisitor, MvelMetaModel, MvelExpressions, etc.
4. **Convert base visitor methods to defaults** — MVEL visit methods on GenericVisitor/VoidVisitor become defaults
5. **Remove MVEL implementations from base classes** — CloneVisitor, EqualsVisitor, etc. lose their MVEL visit methods (inherited defaults cover the contract)
6. **Remove MVEL type casting from base classes** — Expression.java, Statement.java lose isX/asX methods for MVEL nodes
7. **Update MVEL3 consumers** — VariableAnalyser, MVELPrintVisitor switch from DrlVoidVisitorAdapter to MvelVoidVisitorAdapter
8. **Rebuild and test** — verify full project compiles and all tests pass

## References

- Design doc: `docs/specs/issue-507-antlr4-javaparser-ast/2026-12-04-antlr4-javaparser-ast-investigation-design.md`
- Spike: `spike/511-extension-mode` branch in javaparser-mvel (commit `03c281ec3`)
- MetaModelGenerator: `javaparser-core-metamodel-generator/.../MetaModelGenerator.java`
- CoreGenerator: `javaparser-core-generators/.../CoreGenerator.java`
- VisitorGenerator base: `javaparser-core-generators/.../VisitorGenerator.java`
- AcceptGenerator: `javaparser-core-generators/.../node/AcceptGenerator.java`
- TypeCastingGenerator: `javaparser-core-generators/.../node/TypeCastingGenerator.java`
- Existing extension pattern: `DrlGenericVisitor`, `DrlVoidVisitor` in `org.mvel3.parser.ast.visitor`
- ANTLR4 import documentation: transitive imports confirmed, grammar options don't propagate
- mvel/mvel#507 — investigation that established the extension model approach
- mvel/mvel#510 — Fix InfixOperatorExpr generator registration
- mvel/mvel#512 — Remove dead JavaCC parser code
