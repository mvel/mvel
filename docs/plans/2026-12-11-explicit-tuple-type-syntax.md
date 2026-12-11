# Explicit Tuple Type Syntax Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural editing.
> Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #626 — explicit tuple type syntax in type position
**Issue group:** #626

**Goal:** Support `(String, Integer)` as a type annotation that lowers to
`Tuple2<String, Integer>` in all type positions (variable declarations,
method parameters, return types, generics, casts, instanceof).

**Architecture:** Extend the ANTLR4 grammar with a `tupleType` rule inside
`typeType`, create a `TupleType` AST node following the established
`TupleExpr` pattern (parse → visit → rewrite pipeline), convert in
`TypeConverter`, and lower in `MVELToJavaRewriter`.

**Tech Stack:** ANTLR4, JavaParser (mvel fork), JUnit 5, AssertJ

## Global Constraints

- Arity range: 2–8 (matching existing `Tuple2`..`Tuple8` runtime records)
- TupleType AST node package: `org.mvel3.parser.ast.type`
- Meta-model package: `com.github.javaparser.metamodel`
- JDK 17+, Maven 3.8.7+
- IntelliJ MCP required for code navigation during execution

---

## Batch 1: AST + Grammar + Parsing Pipeline

### Task 1: TupleType AST node + meta-model + print visitor

**Files:**
- Create: `mvel3-ast/src/main/java/org/mvel3/parser/ast/type/TupleType.java`
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TupleTypeMetaModel.java`
- Modify: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java`

**Interfaces:**
- Produces: `TupleType` class — `getElementTypes(): NodeList<Type>`, `setElementTypes(NodeList<Type>): TupleType`
- Produces: `MvelMetaModel.tupleTypeMetaModel` static field
- Produces: `MVELPrintVisitor` renders `TupleType` as `(Type1, Type2, ...)`

- [ ] **Step 1: Create TupleType.java**

Create `mvel3-ast/src/main/java/org/mvel3/parser/ast/type/TupleType.java`:

```java
package org.mvel3.parser.ast.type;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.AllFieldsConstructor;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import com.github.javaparser.metamodel.JavaParserMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import java.util.Optional;
import java.util.function.Consumer;

public class TupleType extends Type {

    private NodeList<Type> elementTypes;

    @AllFieldsConstructor
    public TupleType(NodeList<Type> elementTypes) {
        this(null, elementTypes);
    }

    public TupleType(TokenRange tokenRange, NodeList<Type> elementTypes) {
        super(tokenRange);
        setElementTypes(elementTypes);
    }

    @Override
    public <R, A> R accept(GenericVisitor<R, A> v, A arg) {
        return v.visitExtensionNode(this, arg);
    }

    @Override
    public <A> void accept(VoidVisitor<A> v, A arg) {
        v.visitExtensionNode(this, arg);
    }

    @Generated("com.github.javaparser.generator.core.node.PropertyGenerator")
    public NodeList<Type> getElementTypes() {
        return elementTypes;
    }

    @Generated("com.github.javaparser.generator.core.node.PropertyGenerator")
    public TupleType setElementTypes(final NodeList<Type> elementTypes) {
        assertNotNull(elementTypes);
        if (elementTypes == this.elementTypes) {
            return this;
        }
        notifyPropertyChange(MvelMetaModel.tupleTypeMetaModel.elementTypesPropertyMetaModel,
                this.elementTypes, elementTypes);
        if (this.elementTypes != null) {
            this.elementTypes.setParentNode(null);
        }
        this.elementTypes = elementTypes;
        setAsParentNodeOf(elementTypes);
        return this;
    }

    @Override
    @Generated("com.github.javaparser.generator.core.node.ReplaceMethodGenerator")
    public boolean replace(Node node, Node replacementNode) {
        if (node == null) {
            return false;
        }
        for (int i = 0; i < elementTypes.size(); i++) {
            if (elementTypes.get(i) == node) {
                elementTypes.set(i, (Type) replacementNode);
                return true;
            }
        }
        return super.replace(node, replacementNode);
    }

    @Override
    @Generated("com.github.javaparser.generator.core.node.CloneGenerator")
    public TupleType clone() {
        return (TupleType) accept(new CloneVisitor(), null);
    }

    @Override
    @Generated("com.github.javaparser.generator.core.node.GetMetaModelGenerator")
    public MvelMetaModel.TupleTypeMetaModelAccessor getMetaModel() {
        return null;
    }

    @Override
    public String asString() {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < elementTypes.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(elementTypes.get(i).asString());
        }
        sb.append(")");
        return sb.toString();
    }

    @Override
    public TupleType setAnnotations(NodeList annotations) {
        return (TupleType) super.setAnnotations(annotations);
    }

    @Override
    public void ifTupleType(Consumer<TupleType> action) {
        action.accept(this);
    }

    @Override
    public Optional<TupleType> toTupleType() {
        return Optional.of(this);
    }
}
```

Note: The exact generated method patterns (getMetaModel return type,
ifTupleType, toTupleType) should follow the TupleExpr pattern. Check
TupleExpr.java for the exact return type of `getMetaModel()` — it may
return `TupleTypeMetaModel` directly rather than an accessor. The
`ifTupleType`/`toTupleType` methods may not be needed if the base `Type`
class doesn't define them — check whether `TupleExpr` has analogous
`ifTupleExpr`/`toTupleExpr` methods and mirror that pattern.

- [ ] **Step 2: Create TupleTypeMetaModel.java**

Create `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TupleTypeMetaModel.java`:

```java
package com.github.javaparser.metamodel;

import java.util.Optional;

public class TupleTypeMetaModel extends TypeMetaModel {

    TupleTypeMetaModel(Optional<BaseNodeMetaModel> superBaseNodeMetaModel) {
        super(superBaseNodeMetaModel,
              org.mvel3.parser.ast.type.TupleType.class,
              "TupleType",
              "org.mvel3.parser.ast.type",
              false, false);
    }

    public PropertyMetaModel elementTypesPropertyMetaModel;
}
```

- [ ] **Step 3: Register in MvelMetaModel.java**

Modify `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java`.
Add registrations in four places, following the TupleExpr pattern:

**3a. `initializeNodeMetaModels()` — add after tupleExprMetaModel line (~line 76):**
```java
nodeMetaModels.add(tupleTypeMetaModel);
```

**3b. `initializePropertyMetaModels()` — add after tupleExpr block (~line 176):**
```java
tupleTypeMetaModel.elementTypesPropertyMetaModel = new PropertyMetaModel(
        tupleTypeMetaModel, "elementTypes", com.github.javaparser.ast.type.Type.class,
        Optional.of(typeMetaModel), false, false, true, false);
tupleTypeMetaModel.getDeclaredPropertyMetaModels().add(
        tupleTypeMetaModel.elementTypesPropertyMetaModel);
```

**3c. `initializeConstructorParameters()` — add after tupleExpr line (~line 280):**
```java
tupleTypeMetaModel.getConstructorParameters().add(
        tupleTypeMetaModel.elementTypesPropertyMetaModel);
```

**3d. Static field — add after tupleExprMetaModel declaration (~line 366):**
```java
public static final TupleTypeMetaModel tupleTypeMetaModel =
        new TupleTypeMetaModel(Optional.of(typeMetaModel));
```

- [ ] **Step 4: Add MVELPrintVisitor handling**

Modify `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java`.

**4a. In `visitExtensionNode()` (~line 188), add after the TupleExpr check:**
```java
if (n instanceof TupleType) {
    visit((TupleType) n, arg);
    return;
}
```

**4b. Add visit method (after the visit(TupleExpr) method ~line 383):**
```java
private void visit(TupleType n, Void arg) {
    printer.print("(");
    for (int i = 0; i < n.getElementTypes().size(); i++) {
        if (i > 0) {
            printer.print(", ");
        }
        n.getElementTypes().get(i).accept(this, arg);
    }
    printer.print(")");
}
```

Add import: `import org.mvel3.parser.ast.type.TupleType;`

- [ ] **Step 5: Build to verify compilation**

Run: `mvn clean compile -pl mvel3-ast,mvel3-core -am`
Expected: BUILD SUCCESS

- [ ] **Step 6: Commit**

```bash
git add mvel3-ast/src/main/java/org/mvel3/parser/ast/type/TupleType.java
git add mvel3-ast/src/main/java/com/github/javaparser/metamodel/TupleTypeMetaModel.java
git add mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java
git add mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java
git commit -m "wip: TupleType AST node + meta-model + print visitor Refs #626"
```

---

### Task 2: Grammar rule + TypeConverter + visitor wiring

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`
- Test: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/TupleParserTest.java`

**Interfaces:**
- Consumes: `TupleType` class from Task 1
- Produces: ANTLR `tupleType` rule generating `TupleTypeContext`
- Produces: `TypeConverter.convertTupleType(TupleTypeContext, Mvel3ToJavaParserVisitor): Type`

- [ ] **Step 1: Write failing parser test**

Add to `mvel3-core/src/test/java/org/mvel3/parser/antlr4/TupleParserTest.java`:

```java
@Test
void parseTupleTypeInVariableDeclaration() {
    Node result = parseStatement("(String, Integer) pair;");
    VariableDeclarationExpr varDecl = findFirst(result, VariableDeclarationExpr.class);
    assertThat(varDecl).isNotNull();
    assertThat(varDecl.getVariable(0).getType()).isInstanceOf(TupleType.class);
    TupleType tupleType = (TupleType) varDecl.getVariable(0).getType();
    assertThat(tupleType.getElementTypes()).hasSize(2);
}
```

Add import: `import org.mvel3.parser.ast.type.TupleType;`

Note: Check the existing TupleParserTest for the exact parse/assertion
API — it may use `Antlr4MvelParser.parseBlock()` or a helper. Follow
the existing pattern for how statements are parsed and AST nodes are
found. The test above shows the logical assertion; adapt the parse call
and node lookup to match the existing test infrastructure.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=TupleParserTest#parseTupleTypeInVariableDeclaration`
Expected: FAIL — `(String, Integer)` doesn't parse as a type yet.

- [ ] **Step 3: Add tupleType rule and override typeType in Mvel3Parser.g4**

Modify `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`.

Add the `typeType` override and new `tupleType` rule. Place after the
existing `localVariableDeclaration` override (~line 212):

```antlr
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType) (annotation* '[' ']')*
    ;

tupleType
    : '(' typeType ',' typeType (',' typeType)* ')'
    ;
```

This overrides JavaParser.g4's `typeType` (lines 798–800) adding
`tupleType` as a third alternative. The `tupleType` rule requires at
least 2 elements (arity ≥ 2). Nested tuples work recursively since
`tupleType` uses `typeType`.

- [ ] **Step 4: Add TypeConverter.convertTupleType()**

Modify `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java`.

**4a. Add branch in `convertTypeType()` (~line 266–270).** Insert after
the `classOrInterfaceType` check and before `primitiveType`:

```java
} else if (ctx.tupleType() != null) {
    type = convertTupleType(ctx.tupleType(), visitor);
```

**4b. Add `convertTupleType` method:**

```java
public static Type convertTupleType(Mvel3Parser.TupleTypeContext ctx,
                                     Mvel3ToJavaParserVisitor visitor) {
    NodeList<Type> elementTypes = new NodeList<>();
    for (Mvel3Parser.TypeTypeContext typeCtx : ctx.typeType()) {
        elementTypes.add((Type) visitor.visit(typeCtx));
    }
    TupleType result = new TupleType(
            TokenRangeConverter.createTokenRange(ctx), elementTypes);
    visitor.associateAntlrTokenWithJPNode(ctx, result);
    return result;
}
```

Add import: `import org.mvel3.parser.ast.type.TupleType;`

- [ ] **Step 5: Add visitTupleType() in visitor**

Modify `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`.

Add after `visitTypeType` (~line 381):

```java
@Override
public Node visitTupleType(Mvel3Parser.TupleTypeContext ctx) {
    return TypeConverter.convertTupleType(ctx, this);
}
```

- [ ] **Step 6: Run parser test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=TupleParserTest#parseTupleTypeInVariableDeclaration`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4
git add mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java
git add mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java
git add mvel3-core/src/test/java/org/mvel3/parser/antlr4/TupleParserTest.java
git commit -m "wip: grammar rule + TypeConverter + visitor for tuple types Refs #626"
```

---

## Batch 2: Rewriter + Full Tests

### Task 3: Transpiler tests + rewriter (TDD cycle)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java`

**Interfaces:**
- Consumes: `TupleType` node produced by TypeConverter (Task 2)
- Produces: `rewriteTupleType()` — lowers `TupleType` to `ClassOrInterfaceType("TupleN<A,B,...>")`

- [ ] **Step 1: Write failing transpiler test**

Add to `mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java`:

```java
@Test
void tupleTypeInVariableDeclaration() {
    tupleTest("(String, Integer) pair = (\"Alice\", 42); pair;",
              "Tuple2<String, Integer> pair = Tuple2.of(\"Alice\", 42);\nreturn pair;");
}
```

The `tupleTest` helper already pre-adds Tuple imports. If `tupleTest`
doesn't set up the context for type usage, use the full `test()` form:

```java
@Test
void tupleTypeInVariableDeclaration() {
    test("(String, Integer) pair = (\"Alice\", 42); pair;",
         "Tuple2<String, Integer> pair = Tuple2.of(\"Alice\", 42);\nreturn pair;");
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=TupleTranspilerTest#tupleTypeInVariableDeclaration`
Expected: FAIL — TupleType is not lowered by the rewriter yet.

- [ ] **Step 3: Add rewriteTupleType() to MVELToJavaRewriter**

Modify `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`.

**3a. Add dispatch case in the main switch (~line 658), after `case "TupleExpr"`:**

```java
case "TupleType":
    rewriteTupleType((TupleType) node);
    break;
```

Add import: `import org.mvel3.parser.ast.type.TupleType;`

**3b. Add `rewriteTupleType` method (after `rewriteTupleExpr` ~line 2243):**

```java
private void rewriteTupleType(TupleType tupleType) {
    tupleType.getElementTypes().forEach(this::rewriteNode);
    int arity = tupleType.getElementTypes().size();
    if (arity < 2 || arity > 8) {
        throw new IllegalArgumentException(
                "Tuple type arity must be between 2 and 8, got " + arity);
    }
    String className = "Tuple" + arity;
    if (context.getUnit() != null) {
        context.getUnit().addImport("org.mvel3.units." + className);
    }
    NodeList<Type> typeArgs = new NodeList<>(tupleType.getElementTypes());
    ClassOrInterfaceType replacement = new ClassOrInterfaceType(null, className);
    replacement.setTypeArguments(typeArgs);
    tupleType.replace(replacement);
}
```

Note: If the rewriter's traversal doesn't visit Type nodes by default
(only Expression nodes), check how the traversal is structured. The
`rewriteNode` method should encounter TupleType nodes inside variable
declarations, method signatures, etc. If not, check how `CoerceRewriter`
handles type traversal and ensure TupleType nodes are visited.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=TupleTranspilerTest#tupleTypeInVariableDeclaration`
Expected: PASS

- [ ] **Step 5: Verify auto-import**

Add test to `TupleTranspilerTest.java`:

```java
@Test
void tupleTypeAutoImport() {
    test(ctx -> {}, "(String, Integer) pair = (\"Alice\", 42); pair;",
         "Tuple2<String, Integer> pair = Tuple2.of(\"Alice\", 42);\nreturn pair;",
         result -> {
             assertThat(result.getUnit().getImports())
                 .anyMatch(i -> i.getNameAsString().equals("org.mvel3.units.Tuple2"));
         });
}
```

Run: `mvn test -pl mvel3-core -Dtest=TupleTranspilerTest#tupleTypeAutoImport`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git add mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java
git commit -m "wip: rewriteTupleType + transpiler tests Refs #626"
```

---

### Task 4: Edge case tests + integration tests

**Files:**
- Test: `mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java`
- Test: `mvel3-core/src/test/java/org/mvel3/TupleIntegrationTest.java`
- Test: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/TupleParserTest.java`

**Interfaces:**
- Consumes: Full tuple type pipeline from Tasks 1–3

- [ ] **Step 1: Write edge case transpiler tests**

Add to `mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java`:

```java
@Test
void tuple3Type() {
    test("(String, Integer, Boolean) triple = (\"Alice\", 42, true); triple;",
         "Tuple3<String, Integer, Boolean> triple = Tuple3.of(\"Alice\", 42, true);\nreturn triple;");
}

@Test
void nestedTupleType() {
    test("((String, Integer), Boolean) nested = ((\"Alice\", 42), true); nested;",
         "Tuple2<Tuple2<String, Integer>, Boolean> nested = Tuple2.of(Tuple2.of(\"Alice\", 42), true);\nreturn nested;");
}

@Test
void tupleTypeInGenericParameter() {
    test(ctx -> {
        ctx.addImport("java.util.List");
        ctx.addImport("java.util.ArrayList");
    }, "List<(String, Integer)> list = new ArrayList<>(); list;",
       "List<Tuple2<String, Integer>> list = new ArrayList<>();\nreturn list;");
}

@Test
void tupleTypeArray() {
    test("(String, Integer)[] pairs; pairs;",
         "Tuple2<String, Integer>[] pairs;\nreturn pairs;");
}
```

- [ ] **Step 2: Run edge case tests**

Run: `mvn test -pl mvel3-core -Dtest=TupleTranspilerTest`
Expected: ALL PASS

If any fail, investigate and fix. Common issues:
- Nested tuple type: ensure `rewriteNode` on child types runs before
  building the replacement (the forEach in Step 3.3b handles this)
- Generic type argument: ensure TypeConverter handles tupleType inside
  typeArgument contexts (should work since typeArgument → typeType → tupleType)
- Array: ensure the typeType override preserves array dimension handling
  (the `(annotation* '[' ']')*` suffix in the overridden rule)

- [ ] **Step 3: Write integration tests**

Add to `mvel3-core/src/test/java/org/mvel3/TupleIntegrationTest.java`:

```java
@Test
void explicitTupleTypeVariable() {
    Object result = eval("(String, Integer) pair = (\"Alice\", 42); pair;");
    assertThat(result).isInstanceOf(Tuple2.class);
    Tuple2<?, ?> tuple = (Tuple2<?, ?>) result;
    assertThat(tuple.component1()).isEqualTo("Alice");
    assertThat(tuple.component2()).isEqualTo(42);
}

@Test
void explicitTuple3TypeVariable() {
    Object result = eval("(String, Integer, Boolean) triple = (\"Alice\", 42, true); triple;");
    assertThat(result).isInstanceOf(Tuple3.class);
    Tuple3<?, ?, ?> triple = (Tuple3<?, ?, ?>) result;
    assertThat(triple.component1()).isEqualTo("Alice");
    assertThat(triple.component2()).isEqualTo(42);
    assertThat(triple.component3()).isEqualTo(true);
}

@Test
void nestedTupleTypeVariable() {
    Object result = eval("((String, Integer), Boolean) nested = ((\"Alice\", 42), true); nested;");
    assertThat(result).isInstanceOf(Tuple2.class);
    Tuple2<?, ?> outer = (Tuple2<?, ?>) result;
    assertThat(outer.component1()).isInstanceOf(Tuple2.class);
    assertThat(outer.component2()).isEqualTo(true);
    Tuple2<?, ?> inner = (Tuple2<?, ?>) outer.component1();
    assertThat(inner.component1()).isEqualTo("Alice");
    assertThat(inner.component2()).isEqualTo(42);
}
```

Add imports for `Tuple2`, `Tuple3` from `org.mvel3.units`.

- [ ] **Step 4: Run all tests**

Run: `mvn clean test`
Expected: ALL PASS, 0 regressions.

Check total test count matches or exceeds the baseline (3037 from last
session). Watch for regressions in existing tuple tests
(`TupleTranspilerTest`, `TupleIntegrationTest`, `TupleParserTest`).

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java
git add mvel3-core/src/test/java/org/mvel3/TupleIntegrationTest.java
git add mvel3-core/src/test/java/org/mvel3/parser/antlr4/TupleParserTest.java
git commit -m "feat: explicit tuple type syntax in type position Refs #626"
```

---

## References

- [#626](https://github.com/mvel/mvel/issues/626) — focal issue
- [#609](https://github.com/mvel/mvel/issues/609) — parent: type-safe tuples
- `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TupleExpr.java` — AST pattern to follow
- `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TupleExprMetaModel.java` — meta-model pattern
- `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java:76,176,280,366` — registration sites
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/JavaParser.g4:798` — typeType rule being overridden
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:66` — TupleExpression pattern
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java:259` — convertTypeType dispatch
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/TupleExpressionConverter.java` — converter pattern
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:658,2224` — rewriter dispatch + rewriteTupleExpr
- `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java:188` — extension node handling
