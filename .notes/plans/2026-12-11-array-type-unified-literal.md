# Array Type `[T]` and Unified Creation Literal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-622-array-type-unified-literal/2026-12-11-array-type-unified-literal-design.md`
**Focal issue:** #622 — Array type syntax [T] and unified creation literal [a, b, c]
**Issue group:** #622

**Goal:** Add `[T]` array type syntax, `var[]` array inference, and target-type-driven conversion of `[a, b, c]` literals to arrays or typed collections based on declaration context.

**Architecture:** Grammar changes add `mvelArrayType` to `typeType` and `var[]` to `localVariableDeclaration`. The visitor converts `[T]` to standard `ArrayType` nodes. The rewriter intercepts `ListCreationLiteralExpression` before it's converted to `ArrayList`, checking the declared target type to produce arrays or typed collections instead.

**Tech Stack:** ANTLR4 (grammar), JavaParser-mvel fork (AST), JUnit 5 + AssertJ (tests)

## Global Constraints

- JDK 17+ required
- javaparser-mvel fork must be installed locally (`mvn clean install` in that repo)
- ANTLR4 grammar changes require `mvn generate-sources` before visitor/test work
- All multi-dim forms (`[int[]]`, `[[int]]`, `[int][]`) must produce identical `ArrayType(ArrayType(int))`
- `var[]` is configurable — the grammar always parses it, the visitor/rewriter can reject it via feature flag
- `[a, b, c]` in expression position (method args, return) always defaults to List

---

## Batch 1: Grammar and Visitor — `[T]` and `var[]` parse correctly

### Task 1: Grammar — add `mvelArrayType` rule and `var[]` alternative

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`
- Test: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java`

**Interfaces:**
- Produces: `mvelArrayType` parse rule context available to visitor; `VAR '[' ']'` alternative in `localVariableDeclaration`

- [ ] **Step 1: Write failing parser tests**

Add tests to `Antlr4MvelParserJavaParserASTTest`:

```java
@Test
void testMvelArrayTypeSingleDim() {
    // [String] x = ["a", "b"];
    assertJavaParserAST("[String] x = [\"a\", \"b\"];",
        "VariableDeclarationExpr[type=ArrayType[String], name=x]");
}

@Test
void testMvelArrayTypePrimitive() {
    // [int] x = [1, 2, 3];
    assertJavaParserAST("[int] x = [1, 2, 3];",
        "VariableDeclarationExpr[type=ArrayType[int], name=x]");
}

@Test
void testMvelArrayTypeMultiDimExplicit() {
    // [int[]] matrix;
    assertJavaParserAST("[int[]] matrix;",
        "VariableDeclarationExpr[type=ArrayType[ArrayType[int]], name=matrix]");
}

@Test
void testMvelArrayTypeMultiDimNested() {
    // [[int]] matrix;
    assertJavaParserAST("[[int]] matrix;",
        "VariableDeclarationExpr[type=ArrayType[ArrayType[int]], name=matrix]");
}

@Test
void testMvelArrayTypeMultiDimMixed() {
    // [int][] matrix;
    assertJavaParserAST("[int][] matrix;",
        "VariableDeclarationExpr[type=ArrayType[ArrayType[int]], name=matrix]");
}

@Test
void testVarArrayDeclaration() {
    // var[] x = [1, 2, 3];
    assertJavaParserAST("var[] x = [1, 2, 3];",
        "VariableDeclarationExpr[type=ArrayType[var], name=x]");
}

@Test
void testListLiteralStillWorks() {
    // [1, 2, 3]; should still parse as list literal expression
    assertJavaParserAST("[1, 2, 3];",
        "ListCreationLiteralExpression");
}
```

Note: The exact assertion format depends on the existing test helper pattern in this file — read how `assertJavaParserAST` or similar helpers are structured and match that pattern. The key assertion is the AST node type, not the exact string format.

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=Antlr4MvelParserJavaParserASTTest#testMvelArrayTypeSingleDim`
Expected: Parse error — `mvelArrayType` rule doesn't exist yet.

- [ ] **Step 3: Add `mvelArrayType` rule to grammar**

In `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`:

After the `tupleType` rule (line 217), add:

```antlr
mvelArrayType
    : '[' typeType ']'
    ;
```

Modify the `typeType` rule (line 212) to include `mvelArrayType`:

```antlr
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType | mvelArrayType) (annotation* '[' ']')*
    ;
```

Add `var[]` alternative to `localVariableDeclaration` (line 220). Insert it between the tuple destructuring and the plain `var` alternatives:

```antlr
localVariableDeclaration
    : variableModifier* (
        VAR '(' identifier (',' identifier)* ')' '=' expression
        | VAR '[' ']' identifier '=' expression
        | VAR identifier '=' expression
        | typeType variableDeclarators
      )
    ;
```

- [ ] **Step 4: Regenerate ANTLR sources**

Run: `mvn generate-sources -pl mvel3-core`
Expected: BUILD SUCCESS — ANTLR generates parser with new rules.

- [ ] **Step 5: Commit grammar changes**

```bash
git add mvel3-core/src/main/antlr4/
git commit -m "feat(grammar): add mvelArrayType rule and var[] alternative

Adds [T] array type syntax to typeType and var[] to localVariableDeclaration.
ANTLR4 ALL(*) disambiguates [T] from list literals via lookahead past ].

Refs #622"
```

### Task 2: Visitor — convert `[T]` to `ArrayType` and `var[]` to `ArrayType(VarType)`

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/VariableConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`
- Test: `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java`

**Interfaces:**
- Consumes: `mvelArrayType` and `var[] identifier = expression` parse rule contexts from Task 1
- Produces: `ArrayType` nodes in the JavaParser AST; `ArrayType(VarType())` marker for `var[]`

- [ ] **Step 1: Run the failing parser tests from Task 1**

Run: `mvn test -pl mvel3-core -Dtest=Antlr4MvelParserJavaParserASTTest#testMvelArrayTypeSingleDim`
Expected: Likely returns null or wrong node — grammar parses but visitor doesn't handle the new rule.

- [ ] **Step 2: Add `mvelArrayType` handling to `TypeConverter.convertTypeType`**

In `TypeConverter.java` (line 260-321), add an `else if` branch for `mvelArrayType` after the `tupleType` check (line 269):

```java
} else if (ctx.mvelArrayType() != null) {
    // [T] syntax — visit inner typeType recursively, wrap in ArrayType
    Type elementType = (Type) convertTypeType(ctx.mvelArrayType().typeType(), mvel3toJavaParserVisitor);
    baseType = new ArrayType(elementType, ArrayType.Origin.TYPE);
}
```

In the annotation walker loop (line 288-303), add `Mvel3Parser.MvelArrayTypeContext` to the foundType check (line 292-294):

```java
} else if (child instanceof Mvel3Parser.ClassOrInterfaceTypeContext
        || child instanceof Mvel3Parser.PrimitiveTypeContext
        || child instanceof Mvel3Parser.TupleTypeContext
        || child instanceof Mvel3Parser.MvelArrayTypeContext) {
```

- [ ] **Step 3: Add `var[]` handling to `VariableConverter.convertLocalVariableDeclaration`**

In `VariableConverter.java`, inside the `if (ctx.VAR() != null)` block (line 36), add a check for `var[]` before the existing `var` handling. After the tuple destructuring check (line 39-41) and before the plain var handling (line 43):

```java
// Check for var[] syntax: VAR '[' ']' identifier '=' expression
if (ctx.LBRACK() != null && ctx.RBRACK() != null && identifiers.size() == 1) {
    // var[] x = expression — marker type ArrayType(VarType) for rewriter
    Type varType = new VarType();
    Type arrayVarType = new ArrayType(varType, ArrayType.Origin.TYPE);
    arrayVarType.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
    String varName = identifiers.get(0).getText();

    VariableDeclarator varDeclarator = new VariableDeclarator(arrayVarType, varName);
    varDeclarator.setTokenRange(TokenRangeConverter.createTokenRange(ctx));

    if (ctx.expression() != null) {
        Expression initializer = (Expression) mvel3toJavaParserVisitor.visit(ctx.expression());
        varDeclarator.setInitializer(initializer);
    }

    NodeList<VariableDeclarator> declarators = new NodeList<>();
    declarators.add(varDeclarator);
    VariableDeclarationExpr varDecl = new VariableDeclarationExpr(varModifiers.modifiers(), varModifiers.annotations(), declarators);
    varDecl.setTokenRange(TokenRangeConverter.createTokenRange(ctx));
    return varDecl;
}
```

Import `ArrayType` at the top of the file:
```java
import com.github.javaparser.ast.type.ArrayType;
```

- [ ] **Step 4: Run parser tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=Antlr4MvelParserJavaParserASTTest`
Expected: All new tests PASS — `[T]` produces `ArrayType`, `var[]` produces `ArrayType(VarType)`, list literals still work.

- [ ] **Step 5: Run full test suite to check for regressions**

Run: `mvn test -pl mvel3-core`
Expected: All existing tests PASS — no regressions from grammar/visitor changes.

- [ ] **Step 6: Commit visitor changes**

```bash
git add mvel3-core/src/main/java/ mvel3-core/src/test/java/
git commit -m "feat(visitor): convert [T] to ArrayType and var[] to ArrayType(VarType)

TypeConverter handles mvelArrayType by recursively visiting inner typeType.
VariableConverter handles var[] by producing ArrayType(VarType()) marker.
Both produce standard ArrayType nodes — no downstream pipeline changes.

Refs #622"
```

---

## Batch 2: Rewriter — target-type-driven literal conversion for arrays

### Task 3: `declaredVars` migration and literal-to-array conversion in `VariableDeclarationExpr`

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `ArrayType` nodes from visitor (Task 2)
- Produces: `declaredVars` as `Map<String, Type>` for use by Task 4; literal-to-array conversion for declarations

- [ ] **Step 1: Write failing transpiler tests**

Add tests to `MVELTranspilerTest`:

```java
@Test
void testMvelArrayTypeLiteral() {
    test("[String] x = [\"a\", \"b\"];",
         "String[] x = new String[] {\"a\", \"b\"};");
}

@Test
void testJavaArrayTypeLiteral() {
    test("String[] x = [\"a\", \"b\"];",
         "String[] x = new String[] {\"a\", \"b\"};");
}

@Test
void testMvelArrayTypePrimitiveLiteral() {
    test("[int] x = [1, 2, 3];",
         "int[] x = new int[] {1, 2, 3};");
}

@Test
void testMvelArrayTypeEmpty() {
    test("[String] x = [];",
         "String[] x = new String[] {};");
}

@Test
void testMvelArrayTypeWithCoercion() {
    test("[int] x = [\"3\"];",
         "int[] x = new int[] {Integer.parseInt(\"3\")};");
}

@Test
void testVarListLiteralUnchanged() {
    // Existing behavior must not change
    test("var x = [\"a\", \"b\"];",
         "var x = new java.util.ArrayList(java.util.Arrays.asList(\"a\", \"b\"));");
}

@Test
void testListTypeLiteralUnchanged() {
    test("List<String> x = [\"a\", \"b\"];",
         "List<String> x = new java.util.ArrayList(java.util.Arrays.asList(\"a\", \"b\"));");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testMvelArrayTypeLiteral`
Expected: FAIL — the rewriter still converts `[a, b]` to `ArrayList` regardless of declared type.

- [ ] **Step 3: Migrate `declaredVars` from `Set<String>` to `Map<String, Type>`**

In `MVELToJavaRewriter.java`:

1. Change the field declaration (around line 152 in constructor or field area):
   - From: `Set<String> declaredVars` (or `HashSet`)
   - To: `Map<String, Type> declaredVars = new LinkedHashMap<>()`

2. Update all call sites:
   - `declaredVars.add(name)` → `declaredVars.put(name, type)` (line ~761)
   - `declaredVars.contains(name)` → `declaredVars.containsKey(name)` (lines ~631, 1166, 1298)
   - `getDeclaredVars()` return: change return type to `Set<String>` returning `declaredVars.keySet()`
   - Lambda param adds (lines ~809, 814): `declaredVars.put(paramName, null)`
   - Auto-declarations in `processAssignExpr` (lines ~1167, 1314, 1326): `declaredVars.put(varName, new VarType())`

Add imports:
```java
import java.util.LinkedHashMap;
import java.util.Map;
```

- [ ] **Step 4: Add target-type guard in `VariableDeclarationExpr` case**

In `MVELToJavaRewriter.java`, in the `case "VariableDeclarationExpr"` block (line ~757), replace the existing code flow. The key change is: **before** `rewriteNode(initializer)`, check if the declared type is an array and the initializer is a `ListCreationLiteralExpression`.

After getting the declarator and type (around line 759-762), and before calling `rewriteNode(initializer)` (line ~766):

```java
// Store type in declaredVars for AssignExpr lookup
declaredVars.put(declr.getNameAsString(), declr.getType());
rewriteNode(declr.getType());

if (declr.getInitializer().isPresent()) {
    Expression initializer = declr.getInitializer().get();
    Type type = declr.getType();

    // Target-type-driven literal conversion — must run BEFORE rewriteNode
    if (type.isArrayType() && !(type.asArrayType().getComponentType() instanceof VarType)) {
        Expression converted = convertLiteralToArray(initializer, type.asArrayType());
        if (converted != null) {
            declr.setInitializer(converted);
            break; // skip normal rewriting path
        }
    }

    // Default path — rewrite normally
    rewriteNode(initializer);
    // ... existing coercion logic follows
}
```

- [ ] **Step 5: Implement `convertLiteralToArray` helper method**

Add a new private method to `MVELToJavaRewriter`:

```java
private Expression convertLiteralToArray(Expression expr, ArrayType targetArrayType) {
    // Walk into ternary and parenthesized expressions
    Expression literal = unwrapToLiteral(expr);

    if (literal instanceof ListCreationLiteralExpression listExpr) {
        Type elementType = targetArrayType.getComponentType();
        ResolvedType resolvedElementType = elementType.resolve();

        NodeList<Expression> values = new NodeList<>();
        for (Expression element : listExpr.getExpressions()) {
            if (element instanceof ListCreationLiteralExpressionElement wrapper) {
                Expression value = wrapper.getValue();
                if (value instanceof ListCreationLiteralExpression innerList
                        && elementType.isArrayType()) {
                    // Multi-dim: recursively convert inner list
                    Expression innerConverted = convertLiteralToArray(value, elementType.asArrayType());
                    values.add(innerConverted != null ? innerConverted : value);
                } else {
                    rewriteNode(value);
                    value = wrapper.getValue(); // re-get in case rewriteNode replaced it
                    Expression coerced = coercer.coerce(
                        value.calculateResolvedType(), value, resolvedElementType);
                    values.add(coerced != null ? coerced : value);
                }
            }
        }

        ArrayInitializerExpr initExpr = new ArrayInitializerExpr(values);
        ArrayCreationExpr arrayCreation = new ArrayCreationExpr(
            elementType, new NodeList<>(new ArrayCreationLevel()), initExpr);
        expr.replace(arrayCreation);
        return arrayCreation;
    }

    // Handle ternary: convert each branch independently
    if (expr instanceof ConditionalExpr ternary) {
        rewriteNode(ternary.getCondition());
        Expression thenConverted = convertLiteralToArray(ternary.getThenExpr(), targetArrayType);
        if (thenConverted == null) rewriteNode(ternary.getThenExpr());
        Expression elseConverted = convertLiteralToArray(ternary.getElseExpr(), targetArrayType);
        if (elseConverted == null) rewriteNode(ternary.getElseExpr());
        return expr; // ternary itself stays, branches are converted in-place
    }

    // Handle parenthesized
    if (expr instanceof EnclosedExpr enclosed) {
        return convertLiteralToArray(enclosed.getInner(), targetArrayType);
    }

    return null; // not a list literal — caller falls through to normal rewriting
}
```

Add required imports:
```java
import com.github.javaparser.ast.ArrayCreationLevel;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
```

- [ ] **Step 6: Run transpiler tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testMvelArrayTypeLiteral,MVELTranspilerTest#testJavaArrayTypeLiteral,MVELTranspilerTest#testMvelArrayTypePrimitiveLiteral,MVELTranspilerTest#testMvelArrayTypeEmpty,MVELTranspilerTest#testMvelArrayTypeWithCoercion,MVELTranspilerTest#testVarListLiteralUnchanged,MVELTranspilerTest#testListTypeLiteralUnchanged`
Expected: All PASS.

- [ ] **Step 7: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All PASS — no regressions.

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/ mvel3-core/src/test/java/
git commit -m "feat(rewriter): target-type-driven literal-to-array conversion

When declared type is an array, [a, b, c] converts to ArrayCreationExpr
instead of ArrayList. Walks into ternary branches. declaredVars migrated
to Map<String, Type> for type lookup.

Refs #622"
```

---

## Batch 3: Rewriter — `var[]` inference and collection type mapping

### Task 4: `var[]` common denominator inference

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `ArrayType(VarType())` marker from visitor (Task 2), `declaredVars` map from Task 3
- Produces: Resolved `ArrayType(inferredElementType)` and converted `ArrayCreationExpr`

- [ ] **Step 1: Write failing transpiler tests for `var[]`**

```java
@Test
void testVarArrayStringInference() {
    test("var[] x = [\"a\", \"b\"];",
         "String[] x = new String[] {\"a\", \"b\"};");
}

@Test
void testVarArrayIntInference() {
    test("var[] x = [1, 2, 3];",
         "int[] x = new int[] {1, 2, 3};");
}

@Test
void testVarArrayWideningIntDouble() {
    test("var[] x = [1, 2.5];",
         "double[] x = new double[] {1, 2.5};");
}

@Test
void testVarArrayEmpty() {
    test("var[] x = [];",
         "Object[] x = new Object[] {};");
}

@Test
void testVarArrayMixedToObject() {
    test("var[] x = [\"a\", 1];",
         "Object[] x = new Object[] {\"a\", 1};");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testVarArrayStringInference`
Expected: FAIL — `ArrayType(VarType)` is not handled yet.

- [ ] **Step 3: Add `var[]` handling in the `VariableDeclarationExpr` guard**

In the target-type guard added in Task 3, add a branch for `ArrayType(VarType)`:

```java
// var[] — infer element type via common denominator
if (type.isArrayType() && type.asArrayType().getComponentType() instanceof VarType) {
    Type inferredElementType = inferCommonDenominator(initializer);
    ArrayType resolvedType = new ArrayType(inferredElementType, ArrayType.Origin.TYPE);
    declr.setType(resolvedType);
    Expression converted = convertLiteralToArray(initializer, resolvedType);
    if (converted != null) {
        declr.setInitializer(converted);
        break;
    }
}
```

- [ ] **Step 4: Implement `inferCommonDenominator` method**

```java
private Type inferCommonDenominator(Expression expr) {
    List<Expression> elements = collectLiteralElements(expr);
    if (elements.isEmpty()) {
        return new ClassOrInterfaceType(null, "Object");
    }

    // Collect resolved types, defaulting unresolvable to Object
    List<ResolvedType> types = new ArrayList<>();
    for (Expression element : elements) {
        try {
            types.add(element.calculateResolvedType());
        } catch (Exception e) {
            return new ClassOrInterfaceType(null, "Object");
        }
    }

    // Check if all are numeric primitives
    boolean allNumericPrimitive = types.stream().allMatch(t ->
        t.isPrimitive() && !t.asPrimitive().name().equals("BOOLEAN"));

    if (allNumericPrimitive) {
        return widenPrimitives(types);
    }

    // Mixed or reference — default to Object for now
    // Full LUB implementation can be refined later
    if (types.stream().allMatch(t -> t.isReferenceType()
            && t.asReferenceType().getQualifiedName().equals(types.get(0).asReferenceType().getQualifiedName()))) {
        // All same reference type
        return new ClassOrInterfaceType(null, types.get(0).asReferenceType().getQualifiedName());
    }
    return new ClassOrInterfaceType(null, "Object");
}

private List<Expression> collectLiteralElements(Expression expr) {
    List<Expression> elements = new ArrayList<>();
    if (expr instanceof ListCreationLiteralExpression listExpr) {
        for (Expression e : listExpr.getExpressions()) {
            if (e instanceof ListCreationLiteralExpressionElement wrapper) {
                elements.add(wrapper.getValue());
            }
        }
    } else if (expr instanceof ConditionalExpr ternary) {
        elements.addAll(collectLiteralElements(ternary.getThenExpr()));
        elements.addAll(collectLiteralElements(ternary.getElseExpr()));
    } else if (expr instanceof EnclosedExpr enclosed) {
        elements.addAll(collectLiteralElements(enclosed.getInner()));
    }
    return elements;
}

private Type widenPrimitives(List<ResolvedType> types) {
    // JLS §5.1.2 widening order (DAG, not linear):
    // byte → short → int → long → float → double
    // char → int → long → float → double
    int maxOrdinal = 0;
    boolean hasChar = false;
    boolean hasByteOrShort = false;
    // Map primitives to widening ordinals
    for (ResolvedType t : types) {
        String name = t.asPrimitive().name();
        int ordinal = switch (name) {
            case "BYTE" -> { hasByteOrShort = true; yield 1; }
            case "SHORT" -> { hasByteOrShort = true; yield 2; }
            case "CHAR" -> { hasChar = true; yield 2; } // char and short are same level but incompatible
            case "INT" -> 3;
            case "LONG" -> 4;
            case "FLOAT" -> 5;
            case "DOUBLE" -> 6;
            default -> 0;
        };
        maxOrdinal = Math.max(maxOrdinal, ordinal);
    }
    // char + byte/short → int (first common ancestor)
    if (hasChar && hasByteOrShort && maxOrdinal <= 2) {
        maxOrdinal = 3; // int
    }
    return switch (maxOrdinal) {
        case 1 -> PrimitiveType.byteType();
        case 2 -> hasChar ? PrimitiveType.charType() : PrimitiveType.shortType();
        case 3 -> PrimitiveType.intType();
        case 4 -> PrimitiveType.longType();
        case 5 -> PrimitiveType.floatType();
        case 6 -> PrimitiveType.doubleType();
        default -> PrimitiveType.intType();
    };
}
```

- [ ] **Step 5: Run `var[]` tests**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testVarArrayStringInference,MVELTranspilerTest#testVarArrayIntInference,MVELTranspilerTest#testVarArrayWideningIntDouble,MVELTranspilerTest#testVarArrayEmpty,MVELTranspilerTest#testVarArrayMixedToObject`
Expected: All PASS.

- [ ] **Step 6: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All PASS.

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/ mvel3-core/src/test/java/
git commit -m "feat(rewriter): var[] common denominator type inference

Infers element type from literal elements using JLS primitive widening.
byte+short→short, int+double→double, mixed ref→Object.
Empty literal defaults to Object[].

Refs #622"
```

### Task 5: Collection type mapping and `AssignExpr` support

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `declaredVars` map from Task 3, `convertLiteralToArray` from Task 3
- Produces: Collection-type-aware literal conversion; assignment-site literal conversion

- [ ] **Step 1: Write failing tests for collection mapping and assignment**

```java
@Test
void testSetLiteral() {
    test("Set<String> x = [\"a\", \"b\"];",
         "Set<String> x = new java.util.LinkedHashSet<>(java.util.Arrays.asList(\"a\", \"b\"));");
}

@Test
void testTreeSetLiteral() {
    test("TreeSet<String> x = [\"a\", \"b\"];",
         "TreeSet<String> x = new TreeSet<>(java.util.Arrays.asList(\"a\", \"b\"));");
}

@Test
void testAssignLiteralToArray() {
    test("[String] x; x = [\"a\", \"b\"];",
         "String[] x; x = new String[] {\"a\", \"b\"};");
}

@Test
void testTernaryArrayLiteral() {
    test("String[] x = true ? [\"a\"] : [\"b\"];",
         "String[] x = true ? new String[] {\"a\"} : new String[] {\"b\"};");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testSetLiteral`
Expected: FAIL — collection mapping not implemented.

- [ ] **Step 3: Add collection type mapping to `VariableDeclarationExpr` guard**

In the target-type guard (Task 3), add a branch for collection interfaces/classes. After the array type check:

```java
// Collection target types — convert literal to typed collection
if (type.isClassOrInterfaceType()) {
    String typeName = type.asClassOrInterfaceType().getNameAsString();
    Expression converted = convertLiteralToCollection(initializer, typeName);
    if (converted != null) {
        declr.setInitializer(converted);
        break;
    }
}
```

Implement `convertLiteralToCollection`:

```java
private Expression convertLiteralToCollection(Expression expr, String targetTypeName) {
    Expression literal = unwrapToLiteral(expr);
    if (!(literal instanceof ListCreationLiteralExpression listExpr)) return null;
    if ("List".equals(targetTypeName) || "ArrayList".equals(targetTypeName)) return null;

    String implType = switch (targetTypeName) {
        case "Set" -> "java.util.LinkedHashSet";
        case "SortedSet", "NavigableSet" -> "java.util.TreeSet";
        case "Queue", "Deque" -> "java.util.ArrayDeque";
        case "Collection", "Iterable" -> null; // keep as ArrayList
        default -> targetTypeName; // concrete type — use directly
    };
    if (implType == null) return null;

    // Rewrite elements normally
    for (Expression element : listExpr.getExpressions()) {
        rewriteNode(element);
    }

    // Build: new ImplType<>(Arrays.asList(elements))
    NodeList<Expression> actualValues = new NodeList<>();
    for (Expression element : listExpr.getExpressions()) {
        if (element instanceof ListCreationLiteralExpressionElement wrapper) {
            actualValues.add(wrapper.getValue());
        } else {
            actualValues.add(element);
        }
    }

    MethodCallExpr asList = new MethodCallExpr(
        new FieldAccessExpr(new FieldAccessExpr(new NameExpr("java"), "util"), "Arrays"),
        "asList", actualValues);
    ObjectCreationExpr creation = new ObjectCreationExpr(
        null, new ClassOrInterfaceType(null, implType), NodeList.nodeList(asList));
    literal.replace(creation);
    return creation;
}

private Expression unwrapToLiteral(Expression expr) {
    if (expr instanceof EnclosedExpr enclosed) return unwrapToLiteral(enclosed.getInner());
    return expr;
}
```

- [ ] **Step 4: Add `AssignExpr` handling**

In `MVELToJavaRewriter`, find where `AssignExpr` is processed (in `processAssignExpr` or the main switch). Add target-type checking before the value is rewritten:

```java
// In processAssignExpr, before rewriting the value:
if (assignExpr.getTarget() instanceof NameExpr nameExpr) {
    Type targetType = declaredVars.get(nameExpr.getNameAsString());
    if (targetType != null && targetType.isArrayType()) {
        Expression converted = convertLiteralToArray(assignExpr.getValue(), targetType.asArrayType());
        if (converted != null) {
            return; // literal converted in place, skip normal rewriting
        }
    }
    if (targetType != null && targetType.isClassOrInterfaceType()) {
        Expression converted = convertLiteralToCollection(
            assignExpr.getValue(), targetType.asClassOrInterfaceType().getNameAsString());
        if (converted != null) {
            return;
        }
    }
}
```

- [ ] **Step 5: Run all new tests**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testSetLiteral,MVELTranspilerTest#testTreeSetLiteral,MVELTranspilerTest#testAssignLiteralToArray,MVELTranspilerTest#testTernaryArrayLiteral`
Expected: All PASS.

- [ ] **Step 6: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All PASS.

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/ mvel3-core/src/test/java/
git commit -m "feat(rewriter): collection type mapping and AssignExpr support

Set<T> → LinkedHashSet, Queue<T> → ArrayDeque, concrete types use
their own constructor. AssignExpr looks up declared variable type
for target-type-driven conversion.

Refs #622"
```

---

## Batch 4: Inline cast override and end-to-end tests

### Task 6: Inline cast override for collection literals

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `convertLiteralToArray` and `convertLiteralToCollection` from Tasks 3/5
- Produces: Inline-cast-aware literal conversion in expression position

- [ ] **Step 1: Write failing tests**

```java
@Test
void testInlineCastToSet() {
    test("var x = [\"a\", \"b\"]#Set<String>;",
         "var x = new java.util.LinkedHashSet<>(java.util.Arrays.asList(\"a\", \"b\"));");
}

@Test
void testInlineCastToArray() {
    test("var x = [1, 2, 3]#int[];",
         "var x = new int[] {1, 2, 3};");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testInlineCastToSet`
Expected: FAIL.

- [ ] **Step 3: Add inline cast interception**

Find `processInlineCastExpr` in `MVELToJavaRewriter.java`. Before the existing `rewriteNode(node.getExpression())` call, add:

```java
// Check if inner expression is a list literal for target-type conversion
Expression inner = node.getExpression();
if (inner instanceof ListCreationLiteralExpression) {
    Type castType = node.getType();
    if (castType.isArrayType()) {
        Expression converted = convertLiteralToArray(inner, castType.asArrayType());
        if (converted != null) {
            node.replace(converted);
            return;
        }
    }
    if (castType.isClassOrInterfaceType()) {
        Expression converted = convertLiteralToCollection(
            inner, castType.asClassOrInterfaceType().getNameAsString());
        if (converted != null) {
            node.replace(converted);
            return;
        }
    }
}
```

- [ ] **Step 4: Run tests**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testInlineCastToSet,MVELTranspilerTest#testInlineCastToArray`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/ mvel3-core/src/test/java/
git commit -m "feat(rewriter): inline cast override for collection literals

[a, b]#Set<String> converts directly to LinkedHashSet instead of
casting ArrayList. [a, b]#int[] converts to ArrayCreationExpr.

Refs #622"
```

### Task 7: End-to-end compile-and-execute tests

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java`

**Interfaces:**
- Consumes: All grammar, visitor, and rewriter changes from Tasks 1-6

- [ ] **Step 1: Write end-to-end tests**

Add to `CollectionTest.java`. Use the existing `test()` helper that compiles and executes across MAP/LIST/POJO contexts:

```java
@Test
void testMvelArrayTypeCreation() {
    test("[String] x = [\"hello\", \"world\"]; return x;",
         new String[]{"hello", "world"});
}

@Test
void testMvelArrayTypePrimitiveCreation() {
    test("[int] x = [1, 2, 3]; return x;",
         new int[]{1, 2, 3});
}

@Test
void testJavaArrayTypeUnifiedLiteral() {
    test("String[] x = [\"a\", \"b\"]; return x;",
         new String[]{"a", "b"});
}

@Test
void testVarArrayInference() {
    test("var[] x = [\"a\", \"b\"]; return x;",
         new String[]{"a", "b"});
}

@Test
void testVarArrayPrimitiveWidening() {
    test("var[] x = [1, 2.5]; return x;",
         new double[]{1.0, 2.5});
}

@Test
void testVarListStillDefault() {
    test("var x = [1, 2, 3]; return x.size();",
         3);
}

@Test
void testSetLiteralCreation() {
    test("Set<String> x = [\"a\", \"b\", \"a\"]; return x.size();",
         2); // Set deduplicates
}

@Test
void testArrayAssignment() {
    test("[String] x; x = [\"a\"]; return x[0];",
         "a");
}
```

Note: Check the existing `test()` helper signature in `CollectionTest` — it may use `testExpressionMap`/`testExpressionList`/`testExpressionPojo` or similar. Match the pattern.

- [ ] **Step 2: Run end-to-end tests**

Run: `mvn test -pl mvel3-core -Dtest=CollectionTest`
Expected: All new tests PASS, all existing tests PASS.

- [ ] **Step 3: Run full project test suite**

Run: `mvn clean test`
Expected: All PASS across all modules.

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/
git commit -m "test: end-to-end compile-and-execute tests for [T] and unified literal

Covers [T] declaration, var[] inference, Java T[] with literal,
collection target types (Set dedup), assignment, and var default.

Refs #622"
```

---

## Self-Review Checklist

1. **Proportion:** #622 is a medium-scale issue (grammar + visitor + rewriter). 7 tasks across 4 batches is proportionate.
2. **Spec coverage:**
   - §1.1 `mvelArrayType` grammar → Task 1
   - §1.2 `var[]` grammar → Task 1
   - §2.1 visitor `[T]` → Task 2
   - §2.2 visitor `var[]` → Task 2
   - §3.1 `VariableDeclarationExpr` guard → Task 3
   - §3.2 `AssignExpr` → Task 5
   - §3.3 `InlineCastExpr` → Task 6
   - §3.4 `var[]` inference → Task 4
   - §3.5 collection mapping → Task 5
   - §3.6 ternary walking → Task 3 (`convertLiteralToArray`)
   - §4 files → all tasks
   - §5 feature configuration → deferred (noted in spec, not in scope for initial implementation)
3. **Placeholders:** None found.
4. **Type consistency:** `convertLiteralToArray`, `convertLiteralToCollection`, `inferCommonDenominator`, `collectLiteralElements`, `widenPrimitives`, `unwrapToLiteral` — all consistent across tasks.
5. **Tooling safety:** No bash file operations on source files. All code changes specified as direct edits.

## References

- `docs/specs/issue-622-array-type-unified-literal/2026-12-11-array-type-unified-literal-design.md` — design spec
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:211-227` — typeType and localVariableDeclaration rules
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java:260-321` — convertTypeType
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/VariableConverter.java:31-62` — convertLocalVariableDeclaration
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:332-388,757-803` — list literal rewriting, VariableDeclarationExpr
- GitHub #622 — focal issue
- GitHub #631 — multi-dim (can be closed)
- GitHub #632 — interpreter gaps (deferred)
