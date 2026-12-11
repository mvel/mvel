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

**Disambiguation with list literals:** ANTLR4 ALL(*) looks past `]`. If followed by an identifier → type position (declaration). If followed by `;` or operator → expression position (list literal). When the content is syntactically valid as both a type and an expression (e.g., `[String]`), disambiguation relies on the token after `]`. When the content is unambiguously a type (e.g., `[int]`) or unambiguously an expression (e.g., `[x + 1]`), the parser eliminates the inapplicable path from the content alone. ANTLR4 may report ambiguity warnings for inputs like `[X]` where `X` is both a valid type and identifier — these are expected and harmless (ANTLR4 picks the first alternative, `localVariableDeclaration`).

**Multi-dim:** `mvelArrayType` accepts `typeType`, so all multi-dimensional forms are supported through composition:
- `[int[]]` → `[` + `int[]` (typeType) + `]` = `int[][]` — explicit inner Java array type
- `[[int]]` → outer `[` + inner `[int]` (mvelArrayType → `int[]`) + `]` = `int[][]` — nested MVEL syntax
- `[int][]` → `[int]` (mvelArrayType → `int[]`) + trailing `[]` dimension = `int[][]` — mixed MVEL/Java syntax

All three produce identical AST (`ArrayType(ArrayType(int))`). Issue #631 can be closed — multi-dimensional support falls out naturally from the grammar's recursive `typeType` structure. Tests should cover all three forms.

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

**`enhancedForControl` scope:** The `var[]` syntax applies only to `localVariableDeclaration`. The `enhancedForControl` production (JavaParser.g4:594) uses a separate `(typeType | VAR)` rule and is not affected — `var[]` in a for-each loop is not supported and doesn't need to be.

## 2. Visitor Changes

### 2.1 `visitMvelArrayType` and `TypeConverter.convertTypeType`

In `Mvel3ToJavaParserVisitor`:
- Visit the inner `typeType` to get the element `Type`
- Wrap in `ArrayType(elementType, ArrayType.Origin.TYPE)`
- Result is identical to what `String[]` produces — no downstream impact

Since `visitTypeType` delegates to `TypeConverter.convertTypeType(ctx, this)` (TypeConverter.java:260), that method must also be extended:
- Add `else if (ctx.mvelArrayType() != null)` branch to the type dispatch chain (alongside `classOrInterfaceType`, `primitiveType`, `tupleType`)
- Recursively call `convertTypeType` on the inner `mvelArrayType().typeType()` to get the element type
- Wrap in `ArrayType(elementType, ArrayType.Origin.TYPE)`
- In the annotation walker loop (line 292–305), add `MvelArrayTypeContext` to the foundType check alongside `ClassOrInterfaceTypeContext`, `PrimitiveTypeContext`, and `TupleTypeContext`

### 2.2 `visitLocalVariableDeclaration` — `var[]` handling

When the parser matches `VAR '[' ']' identifier '=' expression`:
- Produce a `VariableDeclarationExpr` with `ArrayType(VarType())` as the type
- The rewriter recognizes this marker type for common denominator inference

## 3. Rewriter Changes

All changes in `MVELToJavaRewriter`.

### 3.1 `VariableDeclarationExpr` — target-type-driven conversion

**Rewriting order constraint:** The existing code calls `rewriteNode(initializer)` (line 766) before coercion logic. This dispatches to the `ListCreationLiteralExpression` case (line 332), which unconditionally replaces the literal with `new ArrayList<>(Arrays.asList(...))`. To prevent this, the target-type check must happen **before** `rewriteNode(initializer)` — guarding the call rather than acting after it.

In the existing `case "VariableDeclarationExpr"` block, **before** `rewriteNode(initializer)`:

1. Get declared type and initializer
2. If `List` or `var` — call `rewriteNode(initializer)` as before (existing ArrayList behavior). This check comes first to avoid matching `List` as a "collection interface" in step 3.
3. If declared type is an array type and initializer is (or contains, via ternary/parens per §3.6) a `ListCreationLiteralExpression`:
   - **Do not** call `rewriteNode(initializer)` on the container. Convert it directly to `ArrayCreationExpr` with the declared element type, using **per-element dispatch**:
     - For each element in the literal: if the element is itself a `ListCreationLiteralExpression` (multi-dim case), recursively apply this same conversion — do NOT call `rewriteNode` on it. If the element is any other expression, call `rewriteNode` on it normally.
     - This matches the existing `rewriteArrayInitializer` pattern (MVELToJavaRewriter.java:836-855), which checks `if (expr.isArrayInitializerExpr())` per element and recurses, only calling coercion for non-array elements.
   - For empty literals (`[]`): produce `new T[] {}` (or `new T[0]`) where `T` is the declared element type. For `var[]`, the element type defaults to `Object` per §3.4.
   - Apply element coercion via existing `rewriteArrayInitializer`
4. If declared type is a collection interface/class (other than `List`):
   - Same guard: convert the `ListCreationLiteralExpression` directly to the appropriate construction (see §3.5), with per-element dispatch as above
5. Otherwise — call `rewriteNode(initializer)` as before

### 3.2 `AssignExpr` — assignment to typed variables

**`declaredVars` migration:** Change `declaredVars` from `Set<String>` to `Map<String, Type>` to track both name existence and declared type. Migration at each call site:
- Line 761 (`VariableDeclarationExpr`): `declaredVars.put(declr.getNameAsString(), declr.getType())`
- Lines 809, 814 (lambda params): `put(paramName, null)` for add, iterate+remove for `removeAll`
- Lines 1167, 1314, 1326 (`processAssignExpr` auto-declarations): `put(varName, new VarType())`
- Lines 631, 1166, 1298 (`contains` checks): change to `containsKey`
- Line 131 (`getDeclaredVars`): return `declaredVars.keySet()` to preserve the single external caller (MVELTranspiler.java:209) which only needs the name set
- Line 152 (constructor): `declaredVars = new LinkedHashMap<>()`

When processing `AssignExpr`:
1. If the target is a `NameExpr` (variable reference), look up its declared type via `declaredVars.get(varName)`.
2. If the resolved type is an array/collection type and the value is (or contains) a `ListCreationLiteralExpression`:
   - Apply the same guard-before-`rewriteNode` pattern as §3.1 — check the target type first, perform direct conversion if array/collection, otherwise fall through to `rewriteNode(assignExpr.getValue())` as before
3. Apply the same target-type-driven conversion as §3.1

### 3.3 `InlineCastExpr` — inline cast override

**Rewriting order constraint:** Same pattern as §3.1 — `processInlineCastExpr` calls `rewriteNode(node.getExpression())` (line 1026) before examining the cast type, which would destroy the `ListCreationLiteralExpression`. The guard must intercept before that call.

In `processInlineCastExpr`, **before** `rewriteNode(node.getExpression())`:
1. Check if the inner expression is a `ListCreationLiteralExpression`
2. If so, use the cast type as the target type for collection/array mapping (§3.5)
3. Convert the literal directly — rewrite individual elements but not the container
4. Return the converted expression, skipping the standard inline cast path

This partially resolves the existing `@TODO support other ResolvedTypes (mdp)` at line 1028 — array types and collection types as inline cast targets are now handled. The remaining TODO scope narrows to other non-reference resolved types.

### 3.4 `var[]` — common denominator inference

When the rewriter encounters `ArrayType(VarType())`:
1. Extract elements from ALL reachable `ListCreationLiteralExpression` nodes in the initializer. For ternary initializers (e.g., `var[] x = cond ? [1, 2] : [3.0, 4.0]`), collect elements from every branch's list literal. The common denominator is computed across the full union of elements from all branches, and the resulting type is applied to all branches.
2. Resolve each element's type. If `calculateResolvedType()` throws for an element (e.g., unresolved method call, FQCN reference), default that element's type to `Object` — this matches the existing rewriter pattern of graceful degradation (try-catch at MVELToJavaRewriter.java:800, 826) and defers the real error to javac.
3. Compute common denominator:
   - **All-primitive numeric** (byte, short, char, int, long, float, double): widen per JLS §5.1.2. The widening graph is a DAG, not a linear chain:
     ```
     byte → short ↘
                    int → long → float → double
             char ↗
     ```
     `char` widens to `int` but NOT to `short`; `short` does NOT widen to `char`. For two primitives A and B: if A widens to B, result is B (and vice versa). If neither widens to the other (`char` vs `byte`, `char` vs `short`), result is `int` — the first common ancestor.
   - **`boolean`:** does not participate in numeric widening. If mixed with any other type, box all primitives and fall through to reference LUB.
   - **Mixed primitive/reference** (e.g., `[1, "hello"]`): box all primitives (`int` → `Integer`, etc.), then find reference LUB. Result is `Object[]` with autoboxed elements.
   - **Null elements** (e.g., `[null, 1]`): `null` forces boxing. Box all primitives, then find reference LUB. `[null, 1]` → `Integer[]`; `[null, "hello"]` → `String[]`.
   - **All reference types:** least upper bound per JLS §4.10.4.
   - **Empty literal (`[]`):** element type defaults to `Object`, producing `Object[]`.
4. Replace `ArrayType(VarType())` with `ArrayType(inferredType)`
5. Convert literal to `ArrayCreationExpr`

### 3.5 Collection type mapping

| Target type | Generated code |
|---|---|
| `T[]` / `[T]` / `var[]` | `new T[] {elements}` |
| `List<T>` / `var` | `new ArrayList<>(Arrays.asList(elements))` (unchanged) |
| `Set<T>` | `new LinkedHashSet<>(Arrays.asList(elements))` |
| `SortedSet<T>` / `NavigableSet<T>` | `new TreeSet<>(Arrays.asList(elements))` |
| `Queue<T>` / `Deque<T>` | `new ArrayDeque<>(Arrays.asList(elements))` |
| `Collection<T>` / `Iterable<T>` | `new ArrayList<>(Arrays.asList(elements))` |
| Concrete types (with Collection ctor) | `new ConcreteType<>(Arrays.asList(elements))` |

`LinkedHashSet` preserves insertion order, unlike `HashSet`.

**Non-constructible types:** Concrete types without a `Collection`-accepting constructor (e.g., `EnumSet<E>`, unmodifiable wrapper types from `Collections.unmodifiable*()`) produce a compile error: "Cannot create [Type] from list literal — no compatible constructor." These types require explicit factory method calls.

### 3.6 Walking into nested expressions

When the initializer is not directly a `ListCreationLiteralExpression`, the guard walks into:
- **Ternary branches** (`ConditionalExpr`): per-branch dispatch — for each branch, if it is a `ListCreationLiteralExpression`, apply direct conversion; if not, call `rewriteNode` on that branch normally. Always call `rewriteNode` on the condition expression. Handle nested ternaries recursively (they are just another expression that might contain a list literal in one of its branches).
- **Parenthesized expressions** (`EnclosedExpr`): unwrap and recurse.

For `String[] x = condition ? ["a"] : getArray()`:
1. `rewriteNode(condition)` — standard rewriting
2. True branch (`["a"]`): `ListCreationLiteralExpression` → direct conversion to `new String[]{"a"}`
3. False branch (`getArray()`): not a list literal → `rewriteNode(getArray())` for standard processing

The guard does NOT walk into:
- Method call arguments (default to List per design)
- Return statements (default to List per design)
- Deeper nesting (method calls wrapping literals)

## 4. Files Changed

### Grammar
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — add `mvelArrayType` rule, modify `typeType`, modify `localVariableDeclaration`

### Visitor
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — add `visitMvelArrayType`, modify `visitLocalVariableDeclaration`
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/TypeConverter.java` — add `mvelArrayType` branch to `convertTypeType`, add `MvelArrayTypeContext` to annotation walker
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/VariableConverter.java` — add `var[]` branch to `convertLocalVariableDeclaration`

### Rewriter
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — modify `VariableDeclarationExpr` case, add `AssignExpr` array handling, add inline cast detection, add `var[]` inference, add collection type mapping

### Tests
- `mvel3-core/src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserJavaParserASTTest.java` — parser/AST tests for `[T]` and `var[]`
- `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` — transpilation tests
- `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` — end-to-end compile-and-execute tests

### Interpreter (deferred — #632)
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — NOT changed by this spec. The interpreter shares the ANTLR grammar but has no `visitMvelArrayType` and no `var[]` handling. In interpreted mode, `[T]` type annotations are silently ignored (the value remains a List) and `var[]` behaves identically to `var`. Deferred to #632, following the precedent of #535 (close INTERPRETED mode gaps).

## 5. Design Constraints

- **Pizza constraint:** Java syntax keeps Java semantics. `[T]` doesn't exist in Java, so no conflict.
- **`[T]` scope — full `typeType` coverage:** Since `mvelArrayType` is added to `typeType`, `[T]` is valid everywhere `typeType` appears — not just local variable declarations. No additional rewriter work is needed for these contexts because the grammar/visitor normalizes `[T]` to `ArrayType(T)`, identical to `T[]`. Key contexts beyond declarations:

  | Context | Example | Grammar rule |
  |---|---|---|
  | Cast | `([int]) expr` | Mvel3Parser.g4:112 |
  | instanceof | `expr instanceof [String]` | Mvel3Parser.g4:132 |
  | Pattern variable | `if (obj instanceof [String] arr)` | JavaParser.g4:684 |
  | Enhanced for-each | `for ([String] s : arrays)` | JavaParser.g4:595 |
  | Formal parameter | `([String] arr) -> arr.length` | JavaParser.g4:306 |
  | Method reference | `[String]::new` | Mvel3Parser.g4:97 |

  Tests should cover these contexts. Note: `[T]::new` works unambiguously (the `typeType '::' NEW` path matches), but `[T]::method` has an inherent ambiguity with `expression '::' identifier` where `[T]` could be parsed as a list literal — use `T[]::method` for non-constructor method references.
- **Expression position:** `[a, b, c]` defaults to List. Inline cast (`#Type`) is the escape hatch.
- **`var[]` scope:** Declarations only — consistent with Java's `var`.
- **Common denominator algorithm:** New infrastructure for N-way type inference, following JLS primitive widening rules.
- **Feature configuration:** `var[]` is a configurable feature that can be disabled. When disabled, the grammar still parses it but the visitor/rewriter rejects it with a clear error pointing to the explicit alternative (`String[]`, `int[]`, etc.). This follows the principle that syntactic sugar with inherent tension (ambiguity with existing constructs, cognitive overhead, or stylistic contention) should have an opt-out. The explicit alternative always works. Same pattern applies to postfix units (#577) — `10kg` can always be written as `10#kg`. Configuration lives in `MVELBuilder` / `MVELCompiler` as feature flags.

## 6. Known Limitations

- `[a, b, c]` in method arguments always produces List, even if the method expects an array — use inline cast or Java's `new T[]{...}` syntax
- Deep nesting: ternary branches (including nested ternaries) and parenthesized expressions are walked; method calls wrapping literals are not reached by the literal finder
- Annotation on the array dimension (`T @NonNull []`) has no equivalent in `[T]` syntax — use Java's `T[]` with annotation
- Multi-declarator statements (`[T] a = [...], b = [...]`) only target-type the first declarator's initializer — the existing rewriter processes only `getVariable(0)` (MVELToJavaRewriter.java:759). This is a pre-existing limitation; use single-declarator style for array/collection target typing

## References

- Mvel3Parser.g4:42-68, 211-227 — existing list/map literal and typeType rules
- JavaParser.g4:753-770, 798-800 — array creator rest and typeType base rules
- MVELToJavaRewriter.java:332-388 — existing list literal rewriting
- MVELToJavaRewriter.java:757-803 — existing VariableDeclarationExpr handling
- TypeConverter.java:260-321 — existing typeType conversion
- ListCreationLiteralConverter.java — existing list literal visitor
- GitHub issue #631 — multi-dimensional syntaxes (now supported, can be closed)
- GitHub issue #632 — deferred interpreter support for `[T]` and `var[]`
- GitHub issue #624 — deferred lazy iterables `{T}`
- C# 12 collection expressions — closest language-design analogue for target-typed collection literals
