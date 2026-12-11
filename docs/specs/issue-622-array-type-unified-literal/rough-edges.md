# Unified Creation Literal — Rough Edges

The `[a, b, c]` literal is context-sensitive: the same syntax produces different Java code depending on the target type. This document covers the non-obvious behaviors.

## The literal is a shapeshifter

```mvel
var x = [1, 2, 3];            // ArrayList
[int] x = [1, 2, 3];          // int[]
Set<Integer> x = [1, 2, 3];   // LinkedHashSet
```

Same literal, three different runtime types. The declaration tells the transpiler what to generate.

## Postfix shadowing

`[` after an expression is always array/list/map access, never a creation literal:

```mvel
var x = list[0];     // access — not a list literal
var x = [list[0]];   // literal containing an access
```

The grammar binds `[` to a preceding expression (left-recursive) before considering it as the start of a creation literal (non-left-recursive). This is structural, not ambiguous.

## Expression position defaults to List

Outside a declaration or assignment with a known target type, `[a, b, c]` is always a List:

```mvel
someMethod([1, 2, 3]);         // passes ArrayList, even if method expects int[]
return [1, 2, 3];              // returns ArrayList
var result = flag ? [1] : [2]; // ArrayList (var target, no array hint)
```

To get a different type in expression position, use inline cast:

```mvel
someMethod([1, 2, 3]#int[]);           // passes int[]
var x = [1, 2, 3]#Set<Integer>;        // LinkedHashSet
```

## Assignment context works — but only with a known type

```mvel
[String] x;
x = ["a", "b"];    // works — x's declared type is String[], literal becomes array
```

But the type must be resolvable from the variable declaration. The rewriter looks up the variable's declared type at the assignment site.

## Empty literal behavior varies

```mvel
var x = [];                // Collections.emptyList()
[String] x = [];           // new String[0]  (or new String[]{})
var[] x = [];              // Object[] — common denominator of zero types is Object
Set<String> x = [];        // empty LinkedHashSet
```

## `var[]` infers via common denominator

The element type is the least upper bound of all element types:

```mvel
var[] x = [1, 2, 3];      // int[]
var[] x = [1, 2.5, 3];    // double[] — int widens to double
var[] x = ["a", 1];       // Object[] — no common type below Object
var[] x = [];              // Object[] — empty set → top type
```

Primitive widening follows JLS §5.1.2: `byte` → `short` → `int` → `long` → `float` → `double`.

## Collection type mapping

When the target type is a collection interface, the transpiler picks a default implementation:

| Target type | Implementation | Notes |
|---|---|---|
| `List<T>` | `ArrayList` | Current behavior, unchanged |
| `Set<T>` | `LinkedHashSet` | Preserves insertion order |
| `Queue<T>` | `ArrayDeque` | |
| `Deque<T>` | `ArrayDeque` | |
| `Collection<T>` | `ArrayList` | |

Concrete types (`TreeSet<T>`, `LinkedList<T>`) use their own constructor via `new ConcreteType<>(Arrays.asList(...))`.

## `[T]` is sugar — Java's `T[]` still works

Both syntaxes produce identical `ArrayType` nodes. Mix as needed:

```mvel
[String] x = ["a"];    // MVEL style
String[] x = ["a"];    // Java style — identical result
```

## Multi-dimensional: `[int[]]` works, `[[int]]` doesn't

`[int[]]` is natural composition — `int[]` is the element type, wrapped in `[T]`:

```mvel
[int[]] matrix = [[1, 2], [3, 4]];   // int[][]
```

The exotic syntaxes `[[int]]` and `[int][]` are not supported (tracked in #631).

## Ternary branches are converted

When the target type is an array, the rewriter walks into ternary branches:

```mvel
[String] x = flag ? ["a"] : ["b"];   // both branches become String[]
```

But deeper nesting (ternary inside ternary, method call wrapping a literal) may not be reached. Keep literal usage direct.
