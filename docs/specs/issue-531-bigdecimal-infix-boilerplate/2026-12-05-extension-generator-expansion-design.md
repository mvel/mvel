# Extension Generator Expansion — Design Spec

**Branch:** issue-531-bigdecimal-infix-boilerplate
**Issues:** #531 (expand generators), #532 (move generators to MVEL3), subsumes #522 (PropertyGenerator)
**Date:** 2026-12-05

## Problem

Extension node boilerplate (accept, getters/setters, remove, replace) is hand-written
in the fork's node classes. The generator pipeline only produces clone() and getMetaModel()
for extension nodes. Hand-written boilerplate drifts from generator output patterns, creates
maintenance burden, and blocks confident node moves.

## Design Principle

Minimise fork diff. All MVEL-specific logic lives in MVEL3. The fork provides only generic
infrastructure (upstream-contributable). Extension generators are developer tools in MVEL3
that produce source code committed to the fork.

## Architecture

### Dependency chain

```
MVEL3 extension generators
  → javaparser-core (already a dependency)
     provides: AST manipulation, SourceRoot, metamodel classes
  → MVEL3's own ExtensionGenerator base class (~30 lines)
     provides: addOrReplaceWhenSameSignature(), annotateGenerated()
  → NO dependency on javaparser-core-generators
```

### ExtensionGenerator base class (new, in MVEL3)

Extracts two utility methods from the fork's `Generator` class:

- `addOrReplaceWhenSameSignature(ClassOrInterfaceDeclaration, BodyDeclaration)` —
  finds existing method by signature, replaces it; or adds if absent
- `annotateGenerated(BodyDeclaration)` — adds `@Generated("...")` annotation

Plus: `SourceRoot sourceRoot` field, constructor taking `SourceRoot`.

All extension generators extend this base.

### Generator pattern

Every extension generator follows the existing ExtensionNodeMethodsGenerator pattern:

```java
class ExtensionFooGenerator extends ExtensionGenerator {
    ExtensionFooGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> nodeMetaModels) { ... }

    void generate() {
        for (BaseNodeMetaModel metamodel : nodeMetaModels) {
            // resolve source file via sourceRoot
            // generate methods using metamodel.getDeclaredPropertyMetaModels()
            // addOrReplaceWhenSameSignature()
        }
    }
}
```

### ExtensionGeneratorRunner (new, in MVEL3)

Replaces `CoreGenerator.runExtensionGenerators()`. Takes a source root path argument,
resolves MVEL/DRL node metamodels, instantiates and runs all extension generators.

```java
public class ExtensionGeneratorRunner {
    public static void main(String[] args) {
        Path sourceRoot = Path.of(args[0]);  // fork's source root
        SourceRoot sr = new SourceRoot(sourceRoot);
        List<BaseNodeMetaModel> mvelNodes = resolveMvelNodes();
        List<BaseNodeMetaModel> drlNodes = resolveDrlNodes();

        // existing generators (moved from fork)
        new ExtensionNodeMethodsGenerator(sr, mvelNodes, "MvelMetaModel").generate();
        new ExtensionNodeMethodsGenerator(sr, drlNodes, "DrlMetaModel").generate();
        new ExtensionDefaultMethodGenerator(sr, mvelNodes, drlNodes).generate();
        new ExtensionVisitorClassGenerator(sr, mvelNodes, drlNodes).generate();
        new ExtensionTypeCastingGenerator(sr, mvelNodes, drlNodes).generate();

        // new generators (#531)
        new ExtensionAcceptGenerator(sr, mvelNodes).generate();
        new ExtensionAcceptGenerator(sr, drlNodes).generate();
        new ExtensionPropertyGenerator(sr, mvelNodes).generate();
        new ExtensionPropertyGenerator(sr, drlNodes).generate();
        new ExtensionRemoveMethodGenerator(sr, mvelNodes).generate();
        new ExtensionRemoveMethodGenerator(sr, drlNodes).generate();
        new ExtensionReplaceMethodGenerator(sr, mvelNodes).generate();
        new ExtensionReplaceMethodGenerator(sr, drlNodes).generate();

        sr.saveAll();
    }
}
```

## Phase 1: Move existing extension generators (#532)

### What moves from fork to MVEL3

| Class | What it generates |
|-------|-------------------|
| ExtensionNodeMethodsGenerator | clone(), getMetaModel() |
| ExtensionDefaultMethodGenerator | Default method stubs on visitor interfaces |
| ExtensionVisitorClassGenerator | Extension visitor classes |
| ExtensionTypeCastingGenerator | isX/asX/toX/ifX utility methods |

### What's created in MVEL3

| Class | Purpose |
|-------|---------|
| ExtensionGenerator | Base class with utility methods (~30 lines) |
| ExtensionGeneratorRunner | Entry point, replaces CoreGenerator.runExtensionGenerators() |

### Fork changes

- Remove `runExtensionGenerators()` from CoreGenerator (or empty it)
- Remove the 4 extension generator classes
- Remove MVEL_NODE_NAMES / DRL_NODE_NAMES from CoreGenerator
- Net: fork gets smaller

### MVEL3 package

`org.mvel3.generator` — new package for all extension generator code.

## Phase 2: New extension generators (#531)

### ExtensionAcceptGenerator

Generates `accept()` methods with `visitExtensionNode` dispatch:

```java
@Generated("com.github.javaparser.generator.core.node.AcceptGenerator")
public <R, A> R accept(GenericVisitor<R, A> v, A arg) {
    return v.visitExtensionNode(this, arg);
}

@Generated("com.github.javaparser.generator.core.node.AcceptGenerator")
public <A> void accept(VoidVisitor<A> v, A arg) {
    v.visitExtensionNode(this, arg);
}
```

This is the only generator that differs from its core counterpart. Core AcceptGenerator
emits `v.visit(this, arg)` — wrong for extension nodes.

### ExtensionPropertyGenerator

Generates getters and setters matching the core PropertyGenerator output pattern:

**Getter:** simple return or `Optional.ofNullable()`
**Setter pattern:**
1. `assertNotNull(value)` (for non-primitive, non-optional properties)
2. Same-value short-circuit check
3. `notifyPropertyChange(ObservableProperty.XXX, this.field, value)`
4. Null old parent: `if (this.field != null) this.field.setParentNode(null)`
5. Assign: `this.field = value`
6. Set parent: `setAsParentNodeOf(value)`
7. `return this`

**ObservableProperty handling:**
- Use existing constants where they match (LEFT, RIGHT, OPERATOR, ARGUMENTS — already in the base enum)
- For extension-only properties without a constant (IMPERFECT): skip notifyPropertyChange
  — matches current hand-written behavior, and the observer pattern is not used at runtime
- Primitive boolean setters (setImperfect): skip assertNotNull and parent management

**ObservableProperty.after() concern:** The base PropertyGenerator.after() wipes and rebuilds
the enum. Extension entries would be destroyed. Since we skip notifyPropertyChange for
extension-only properties anyway, this is not a problem for the proof-of-concept. If needed
later, an ExtensionObservablePropertyGenerator could re-add entries after the base generator runs.

### ExtensionRemoveMethodGenerator

Generates `remove()` override checking declared Node-typed properties:
- NodeList properties: iterate and remove matching node
- Optional non-required properties: generate `removeX()` helper
- Delegates to `super.remove(node)` as fallback

Logic matches core RemoveMethodGenerator — only iterates
`metamodel.getDeclaredPropertyMetaModels()`.

### ExtensionReplaceMethodGenerator

Generates `replace()` override:
- Single-node properties: identity check + setter call
- NodeList properties: iterate and replace matching node
- Delegates to `super.replace(node, replacementNode)` as fallback

Logic matches core ReplaceMethodGenerator.

## Validation: Proof-of-concept nodes

### BigDecimalLiteralExpr

- No own fields (extends LiteralStringValueExpr)
- Already generated: clone(), getMetaModel()
- New: accept() with visitExtensionNode
- Expected: no property/remove/replace methods (no declared properties)

### InfixOperatorExpr

- 5 fields: left (Expression), right (Expression), operator (InfixOperatorExpr.Operator),
  arguments (NodeList<Expression>), imperfect (boolean)
- Already generated: clone(), getMetaModel()
- New: accept(), 5 getters, 5 setters, remove(), replace()
- Validation: compare generated output with hand-written code, fix any drift

### Verification steps

1. Run generators against fork source tree
2. Diff generated output vs current hand-written code
3. If drift: determine which is correct (generator or hand-written), fix the generator
4. Replace hand-written with generated (methods get `@Generated` annotation)
5. Build fork: `mvn clean install`
6. Build MVEL3: `mvn clean test` — 2298 tests pass

## Testing

- Unit tests for each generator: generate into a test source root, verify output
- Integration test: run full ExtensionGeneratorRunner, build, verify MVEL3 tests pass
- Regression: generated output must match hand-written semantics exactly

## Open items

- MainConstructor generation for extension nodes (currently hand-written TokenRange
  constructors) — out of scope, could be added later
- Extending to all 29 extension nodes — this is the proof-of-concept; scaling is
  mechanical once validated

## References

- ExtensionNodeMethodsGenerator.java — existing pattern for extension generators
- CoreGenerator.java — runExtensionGenerators(), MVEL_NODE_NAMES
- Generator.java — utility methods to extract
- PropertyGenerator.java — setter pattern, ObservableProperty.after()
- RemoveMethodGenerator.java, ReplaceMethodGenerator.java — remove/replace patterns
- AcceptGenerator.java — accept() pattern (v.visit vs v.visitExtensionNode)
- InfixOperatorExpr.java — full hand-written boilerplate (validation target)
- BigDecimalLiteralExpr.java — minimal extension node (validation target)
- #526 epic — Minimise javaparser-mvel fork diff
- #522 — Extension PropertyGenerator (subsumed)
