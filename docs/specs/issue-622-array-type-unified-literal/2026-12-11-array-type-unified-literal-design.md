# Array Type Syntax `[T]` and Unified Creation Literal `[a, b, c]`

**Issue:** mvel/mvel#622
**Date:** 2026-12-11
**Status:** Design approved

## Overview

Add cleaner array type syntax and a unified creation literal that adapts to target types. Two grammar changes (`[T]` in `typeType`, `var[]` in `localVariableDeclaration`) and target-type-driven rewriting in `MVELToJavaRewriter`.

## Syntax Summary

```mvel
// Array type syntax — [T] is sugar for T[]
[String] x = ["a", "b"];      // String[]
[int] x = [1, 2, 3];          // int[]
String[] x = ["a", "b"];      // String[] — Java syntax unchanged

// var[] — infer element type, produce array
var[] x = ["a", "b"];         // String[] (inferred)
var[] x = [1, 2.5];           // double[] (common denominator)
var[] x = [];                 // Object[] (top type)

// var — List (unchanged)
var x = ["a", "b"];           // List<String>

// Collection target types
Set<String> x = ["a", "b"];           // LinkedHashSet
TreeSet<String> x = ["a", "b"];       // TreeSet
List<String> x = ["a", "b"];          // ArrayList

// Map literal — unchanged
var x = ["name": "Alice"];    // Map

// Multi-dim via composition
[int[]] matrix = [[1, 2], [3, 4]];   // int[][]

// Inline cast for expression position
var x = ["a", "b"]#Set<String>;      // Set<String>
```

## 1. Grammar Changes

### 1.1 `mvelArrayType` in `typeType`

```antlr
// In Mvel3Parser.g4
typeType
    : annotation* (classOrInterfaceType | primitiveType | tupleType | mvelArrayType) (annotation* '[' ']')*
    ;

mvelArrayType
    : '[' typeType ']'
    ;
```

**Disambiguation with list literals:** ANTLR4 ALL(*) looks past `]`. If followed by an identifier → type position (declaration). If followed by `;` or operator → expression position (list literal). The content inside brackets does not affect disambiguation — only the token after `]` matters.

**Multi-dim:** `mvelArrayType` accepts `typeType`, so `[int[]]` parses as `[` + `int[]` (typeType) + `]` = `int[][]`. Exotic syntaxes (`[[int]]`, `[int][]`) are deferred (#631).

### 1.2 `var[]` in `localVariableDeclaration`

```antlr
// In Mvel3Parser.g4
localVariableDeclaration
    : variableModifier* (
        VAR '(' identifier (',' identifier)* ')' '=' expression
        | VAR '[' ']' identifier '=' expression    // NEW
        | VAR identifier '=' expression
        | typeType variableDeclarators
      )
    ;
```

`var` is not a type — it's an inference placeholder scoped to declarations. `var[]` signals "infer element type, produce array." Single declarator only (consistent with Java's `var`).

## 2. Visitor Changes

### 2.1 `visitMvelArrayType`

In `Mvel3ToJavaParserVisitor`:
- Visit the inner `typeType` to get the element `Type`
- Wrap in `ArrayType(elementType, ArrayType.Origin.TYPE)`
- Result is identical to what `String[]` produces — no downstream impact

### 2.2 `visitLocalVariableDeclaration` — `var[]` handling

When the parser matches `VAR '[' ']' identifier '=' expression`:
- Produce a `VariableDeclarationExpr` with `ArrayType(VarType())` as the type
- The rewriter recognizes this marker type for common denominator inference

## 3. Rewriter Changes

All changes in `MVELToJavaRewriter`.

### 3.1 `VariableDeclarationExpr` — target-type-driven conversion

In the existing `case "VariableDeclarationExpr"` block, before coercion logic:

1. Get declared type and initializer
2. If declared type is an array type and initializer contains `ListCreationLiteralExpression`:
   - Walk into the initializer (including ternary branches) to find literal nodes
   - Convert each `ListCreationLiteralExpression` to `ArrayCreationExpr` with the declared element type
   - For multi-dim arrays (e.g., `[int[]] x = [[1, 2], [3, 4]]`), recurse: inner `ListCreationLiteralExpression` nodes become nested `ArrayInitializerExpr` entries, matching how `new int[][]{{1, 2}, {3, 4}}` works in Java
   - Apply element coercion via existing `rewriteArrayInitializer`
3. If declared type is a collection interface/class:
   - Convert `ListCreationLiteralExpression` to the appropriate construction (see §3.5)
4. If `List` or `var` — no change (existing ArrayList behavior)

### 3.2 `AssignExpr` — assignment to typed variables

When processing `AssignExpr`:
1. If the target is a `NameExpr` (variable reference), look up its declared type. The rewriter already tracks declared variables in `declaredVars` (line 761); extend this to also track their types in a `Map<String, Type>`, populated when processing `VariableDeclarationExpr`.
2. If the resolved type is an array/collection type and the value contains `ListCreationLiteralExpression`
3. Apply the same target-type-driven conversion as §3.1

### 3.3 `InlineCastExpr` — inline cast override

When the rewriter encounters `expression#Type#` where the expression is (or contains) a `ListCreationLiteralExpression`:
- Use the cast type as the target type for collection/array mapping
- Convert the literal directly — do not first rewrite to ArrayList then cast

### 3.4 `var[]` — common denominator inference

When the rewriter encounters `ArrayType(VarType())`:
1. Extract elements from the `ListCreationLiteralExpression` initializer
2. Resolve each element's type
3. Compute common denominator:
   - Primitive widening per JLS §5.1.2: `byte` → `short` → `int` → `long` → `float` → `double`
   - Reference types: least upper bound
   - Empty elements: `Object`
4. Replace `ArrayType(VarType())` with `ArrayType(inferredType)`
5. Convert literal to `ArrayCreationExpr`

### 3.5 Collection type mapping

| Target type | Generated code |
|---|---|
| `T[]` / `[T]` / `var[]` | `new T[] {elements}` |
| `List<T>` / `var` | `new ArrayList<>(Arrays.asList(elements))` (unchanged) |
| `Set<T>` | `new LinkedHashSet<>(Arrays.asList(elements))` |
| `Queue<T>` / `Deque<T>` | `new ArrayDeque<>(Arrays.asList(elements))` |
| `Collection<T>` | `new ArrayList<>(Arrays.asList(elements))` |
| Concrete types | `new ConcreteType<>(Arrays.asList(elements))` |

`LinkedHashSet` preserves insertion order, unlike `HashSet`.

### 3.6 Walking into nested expressions

The literal finder walks into:
- Ternary branches (`ConditionalExpr` → true branch and false branch)
- Parenthesized expressions

It does not walk into:
- Method call arguments (default to List per design)
- Return statements (default to List per design)
- Deeper nesting (method calls wrapping literals)

## 4. Files Changed

### Grammar
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — add `mvelArrayType` rule, modify `typeType`, modify `localVariableDeclaration`

### Visitor
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — add `visitMvelArrayType`, modify `visitLocalVariableDeclaration`
- New or modified converter for `mvelArrayType` → `ArrayType`

### Rewriter
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — modify `VariableDeclarationExpr` case, add `AssignExpr` array handling, add inline cast detection, add `var[]` inference, add collection type mapping

### Tests
- `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java` — parser/AST tests for `[T]` and `var[]`
- `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` — transpilation tests
- `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` — end-to-end compile-and-execute tests

## 5. Design Constraints

- **Pizza constraint:** Java syntax keeps Java semantics. `[T]` doesn't exist in Java, so no conflict.
- **Expression position:** `[a, b, c]` defaults to List. Inline cast (`#Type`) is the escape hatch.
- **`var[]` scope:** Declarations only — consistent with Java's `var`.
- **Common denominator algorithm:** New infrastructure for N-way type inference, following JLS primitive widening rules.

## 6. Known Limitations

- `[a, b, c]` in method arguments always produces List, even if the method expects an array — use inline cast or Java's `new T[]{...}` syntax
- Deep nesting (ternary inside ternary, method wrapping literal) may not be reached by the literal finder
- Annotation on the array dimension (`T @NonNull []`) has no equivalent in `[T]` syntax — use Java's `T[]` with annotation

## References

- Mvel3Parser.g4:42-68, 211-227 — existing list/map literal and typeType rules
- JavaParser.g4:753-770, 798-800 — array creator rest and typeType base rules
- MVELToJavaRewriter.java:332-388 — existing list literal rewriting
- MVELToJavaRewriter.java:757-803 — existing VariableDeclarationExpr handling
- TypeConverter.java:260-321 — existing typeType conversion
- ListCreationLiteralConverter.java — existing list literal visitor
- GitHub issue #631 — deferred multi-dimensional exotic syntaxes
- GitHub issue #624 — deferred lazy iterables `{T}`
- C# 12 collection expressions — closest language-design analogue for target-typed collection literals
