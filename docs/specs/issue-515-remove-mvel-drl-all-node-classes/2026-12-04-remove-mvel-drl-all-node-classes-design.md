# Design: Remove MVEL/DRL Nodes from ALL_NODE_CLASSES

**Issue:** mvel/mvel#515
**Status:** Design
**Date:** 2026-12-04
**Depends on:** #511 (generator extension mode — done), #513 (base generator bugs — done)

## Problem

MVEL and DRL nodes are in BOTH `ALL_NODE_CLASSES` (base generator processing) AND `MVEL_NODE_CLASSES`/`DRL_NODE_CLASSES` (extension generator processing). This means:

- Base visitors (CloneVisitor, EqualsVisitor, etc.) still contain MVEL/DRL visit methods
- Extension visitors (MvelCloneVisitor, DrlCloneVisitor, etc.) also contain them
- Base `Expression.java`/`Statement.java` still have MVEL `isX()/asX()` methods
- Base `JavaParserMetaModel` still registers MVEL/DRL nodes
- The fork diff for base JavaParser files remains large

Additionally, two nodes were added manually but never entered the generator pipeline:
- `InfixOperatorExpr` — added to GenericVisitor/VoidVisitor in #510 but missing from `ALL_NODE_CLASSES` and `MVEL_NODE_CLASSES`
- `CompactWithExpression` — exists as a node class with a MetaModel but missing from `MVEL_NODE_CLASSES`

## Goal

Remove all MVEL+DRL nodes from `ALL_NODE_CLASSES`. After this change:

- `JavaParserMetaModel` registers only standard Java nodes
- Base visitors have zero MVEL/DRL methods
- Base `Expression.java`, `Statement.java` have zero MVEL/DRL `isX()/asX()`
- `MvelMetaModel` (standalone static registry, same pattern as JavaParserMetaModel) registers MVEL nodes (new)
- `DrlMetaModel` (standalone static registry) registers DRL nodes (new)
- `MvelExpressions`/`DrlExpressions` utility classes replace instance `isX()/asX()` (new)
- Extension visitors continue to work, resolved from extension metamodels
- `InfixOperatorExpr` and `CompactWithExpression` join the full generator pipeline

## Changes Span Two Repos

1. **javaparser-mvel** — generator infrastructure + all generated output
2. **mvel** — consumer migration (one test call site)

## MetaModelGenerator Changes

### Remove MVEL/DRL from ALL_NODE_CLASSES

Delete lines 199-231 from `MetaModelGenerator.java` — the 30 `org.mvel3` entries.

### Add Missing Nodes to MVEL_NODE_CLASSES

Add `InfixOperatorExpr` and `CompactWithExpression` to `MVEL_NODE_CLASSES`. Both were omitted from the generator pipeline.

### Generate Extension MetaModels

Add `generateExtensionMetaModel(ExtensionConfig config)` method:

- Generates `MvelMetaModel.java` as a standalone static registry class (same pattern as `JavaParserMetaModel`, which is `final` with `private` constructor and cannot be extended) with its own:
  - `nodeMetaModels` list
  - `initializeNodeMetaModels()` — registers MVEL per-node MetaModel instances
  - `initializePropertyMetaModels()` — MVEL node property metadata
  - `initializeConstructorParameters()` — MVEL node constructor params
  - `getNodeMetaModels()` — returns MVEL nodes only
- Generates `DrlMetaModel.java` — same standalone pattern for DRL nodes
- Uses `NodeMetaModelGenerator` unchanged — per-node `*MetaModel.java` files are standalone classes that don't reference their parent metamodel directly

`main()` calls `generate()` (base only), then `generateExtensionMetaModel()` for each layer:
```
generateExtensionMetaModel(new ExtensionConfig("Mvel", MVEL_NODE_CLASSES, METAMODEL_PACKAGE));
generateExtensionMetaModel(new ExtensionConfig("Drl", DRL_NODE_CLASSES, METAMODEL_PACKAGE));
```

### Output Location

Extension metamodel classes generate into `com.github.javaparser.metamodel` (same package as base) so they can access package-private per-node MetaModel constructors. This matches the existing pattern — per-node MetaModel files already live in this package.

## CoreGenerator Changes

### resolveMetaModels()

Changes from:
```java
JavaParserMetaModel.getNodeMetaModels().stream()
    .filter(m -> names.contains(m.getTypeName()))
    .toList();
```
to accepting a metamodel to resolve from:
```java
private static List<BaseNodeMetaModel> resolveMetaModels(
        JavaParserMetaModel metaModel, Set<String> names) {
    return metaModel.getNodeMetaModels().stream()
        .filter(m -> names.contains(m.getTypeName()))
        .toList();
}
```

### runExtensionGenerators()

Instantiates `MvelMetaModel` and `DrlMetaModel` and resolves nodes from them:
```java
MvelMetaModel mvelMM = new MvelMetaModel();
DrlMetaModel drlMM = new DrlMetaModel();
List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(mvelMM, MVEL_NODE_NAMES);
List<BaseNodeMetaModel> drlNodes = resolveMetaModels(drlMM, DRL_NODE_NAMES);
```

`MVEL_NODE_NAMES` updated to include `InfixOperatorExpr`.

### Base run() unchanged

The base `run()` iterates `JavaParserMetaModel.getNodeMetaModels()`, which now contains only Java nodes. Base generators produce base-only output automatically.

## TypeCasting — ExtensionTypeCastingGenerator

New generator class in `com.github.javaparser.generator.core.node`.

### Input
- Extension metamodel instance (MvelMetaModel or DrlMetaModel)
- Output source root and package
- Prefix ("Mvel" or "Drl")

### Output: MvelExpressions.java

Generated into `org.mvel3.parser.ast.visitor`:
```java
public final class MvelExpressions {
    private MvelExpressions() {}

    public static boolean isInlineCastExpr(Expression e) {
        return e instanceof InlineCastExpr;
    }
    public static InlineCastExpr asInlineCastExpr(Expression e) {
        if (!(e instanceof InlineCastExpr)) {
            throw new IllegalStateException(...);
        }
        return (InlineCastExpr) e;
    }
    public static Optional<InlineCastExpr> toInlineCastExpr(Expression e) {
        return e instanceof InlineCastExpr ? Optional.of((InlineCastExpr) e) : Optional.empty();
    }
    public static void ifInlineCastExpr(Expression e, Consumer<InlineCastExpr> action) {
        if (e instanceof InlineCastExpr) action.accept((InlineCastExpr) e);
    }
    // ... for each concrete MVEL expression/statement node
}
```

### Output: DrlExpressions.java

Same pattern for DRL nodes.

### Wiring

Called from `CoreGenerator.runExtensionGenerators()` alongside the existing extension visitor generators.

### Node-to-base mapping

The generator needs to know which base class each node extends from (Expression, Statement, BodyDeclaration, etc.) to determine the parameter type. This information is available from the metamodel's type hierarchy — `nodeMetaModel.isInstanceOfMetaModel(expressionMetaModel)`.

## MVEL Node List (Complete)

After this change, `MVEL_NODE_CLASSES` contains:

| Node | Base type |
|------|-----------|
| InlineCastExpr | Expression |
| FullyQualifiedInlineCastExpr | Expression |
| BigDecimalLiteralExpr | Expression |
| BigIntegerLiteralExpr | Expression |
| DrlNameExpr | Expression |
| DrlxExpression | Expression |
| HalfBinaryExpr | Expression |
| PointFreeExpr | Expression |
| HalfPointFreeExpr | Expression |
| InfixOperatorExpr | Expression |
| ListCreationLiteralExpression | Expression |
| ListCreationLiteralExpressionElement | Expression |
| MapCreationLiteralExpression | Expression |
| MapCreationLiteralExpressionKeyValuePair | Expression |
| NullSafeFieldAccessExpr | Expression |
| NullSafeMethodCallExpr | Expression |
| TemporalChunkExpr | Expression |
| TemporalLiteralChunkExpr | Expression |
| TemporalLiteralExpr | Expression |
| TemporalLiteralInfiniteChunkExpr | Expression |
| AbstractContextStatement | Statement |
| ModifyStatement | Statement |
| WithStatement | Statement |
| CompactWithExpression | Expression |
| OOPathChunk | Expression |
| OOPathExpr | Expression |

`DRL_NODE_CLASSES` (unchanged):

| Node | Base type |
|------|-----------|
| RuleItem | Expression |
| RulePattern | Expression |
| RuleJoinedPatterns | Expression |
| RuleConsequence | Expression |
| RuleBody | Expression |
| RuleDeclaration | Expression |

## Generated Output — Expected Diff

### Base files that become clean (zero MVEL diff)

- `CloneVisitor.java` — MVEL visit methods removed
- `EqualsVisitor.java` — MVEL visit methods removed
- `HashCodeVisitor.java` — MVEL visit methods removed
- `ModifierVisitor.java` — MVEL visit methods removed
- All visitor adapter classes — MVEL visit methods removed
- `JavaParserMetaModel.java` — MVEL node registrations removed
- `Expression.java` — MVEL `isX()/asX()/toX()/ifX()` methods removed
- `Statement.java` — MVEL `isX()/asX()` methods removed (if any)
- Per-MVEL-node MetaModel files — unchanged (standalone classes)

### Base files that retain minimal MVEL diff

- `GenericVisitor.java` — MVEL/DRL `default` methods (imports + one-line throwing defaults). Generated by `ExtensionDefaultMethodGenerator` from #511.
- `VoidVisitor.java` — same

### New generated files

- `MvelMetaModel.java` — MVEL node registration
- `DrlMetaModel.java` — DRL node registration
- `MvelExpressions.java` — static isX/asX utility
- `DrlExpressions.java` — static isX/asX utility
- `InfixOperatorExprMetaModel.java` — per-node metamodel (newly generated)

### MVEL node classes — accept() unchanged

`AcceptGenerator` is unaffected. `accept(GenericVisitor v)` compiles because GenericVisitor has the default method for each MVEL node.

## MVEL3 Consumer Migration

One call site: `TypeResolveTest.java:163` uses `.asInlineCastExpr()`.

Changes to: `MvelExpressions.asInlineCastExpr(expr)`.

No production code uses MVEL type casting instance methods.

## Build Flow

Unchanged from current:
1. `run_core_metamodel_generator.sh` → generates base + extension metamodels
2. `mvn compile`
3. `run_core_generators.sh` → generates base visitors (clean) + extension visitors + extension type casting

## Verification

After regeneration:
1. `mvn clean install` in javaparser-mvel succeeds
2. Base visitor files contain zero `org.mvel3` imports (except GenericVisitor/VoidVisitor defaults)
3. `JavaParserMetaModel.java` contains zero `org.mvel3` references
4. `Expression.java` contains zero MVEL `isX()/asX()` methods
5. Extension visitors still compile and contain correct visit methods
6. `mvn clean test` in mvel passes after consumer migration

## References

- #511 design spec: `docs/specs/issue-511-generator-extension-mode/2026-12-04-generator-extension-mode-design.md`
- #511 decisions D3: TypeCasting approach (MvelExpressions utility class)
- MetaModelGenerator: `javaparser-core-metamodel-generator/.../MetaModelGenerator.java`
- CoreGenerator: `javaparser-core-generators/.../CoreGenerator.java`
- ExtensionConfig: `javaparser-core-metamodel-generator/.../ExtensionConfig.java`
- ExtensionVisitorClassGenerator: `javaparser-core-generators/.../ExtensionVisitorClassGenerator.java`
- ExtensionDefaultMethodGenerator: `javaparser-core-generators/.../ExtensionDefaultMethodGenerator.java`
- TypeCastingGenerator: `javaparser-core-generators/.../TypeCastingGenerator.java`
- TypeResolveTest.java:163 — sole MVEL3 caller of instance isX/asX
