## D1: `[T]` array type syntax — grammar placement

**Choice:** Add `mvelArrayType` as a new alternative in the `typeType` rule
**Alternatives:**
- Handle `[T]` only in `localVariableDeclaration` — safe but incomplete; doesn't work in casts, method signatures, generics
- Lexer-level / predicate approach — complex, fragile, non-standard ANTLR4 usage
**Rationale:** `[T]` is a type. Types belong in `typeType`. ANTLR4's ALL(*) parser disambiguates from list literals via lookahead past `]` — if followed by an identifier it's a declaration, if followed by `;` or operator it's a list literal. No predicates or lexer modes needed.
**Trade-offs:** Relies on ANTLR4 ALL(*) lookahead; may generate ambiguity warnings in complex cases (but always resolves correctly)
**Sources:** Mvel3Parser.g4:212-214, JavaParser.g4:798-800
**Exploration:** deep-analysis
**Status:** captured

## D2: `var[]` — grammar placement

**Choice:** New alternative in `localVariableDeclaration`: `VAR '[' ']' identifier '=' expression`
**Alternatives:**
- Add `var[]` to `typeType` — wrong because `var` is not a type, it's an inference placeholder
**Rationale:** `var` has special inference semantics scoped to declarations. `var[]` in a cast or method signature makes no sense. Keeping it in `localVariableDeclaration` matches how `var` is already handled.
**Trade-offs:** `var[]` only works in local variable declarations, not fields or parameters — consistent with Java's `var` restriction
**Sources:** Mvel3Parser.g4:220-227
**Exploration:** quick
**Status:** captured

## D3: Default type for `[a, b, c]` and common denominator inference

**Choice:** `var x = [a, b]` defaults to List. `var[] x = [a, b]` infers common denominator element type for array. `var[] x = []` → `Object[]`.
**Alternatives:**
- `var[] x = []` as compile error — inconsistent with `var x = []` → `List<Object>`
**Rationale:** Common denominator of zero types is `Object` (top type). `List.of()` → `List<Object>`, `Collections.emptyList()` → `List<Object>` — same principle applies. `var x = [1, 2.5]` → `List<Object>` today; `var[] x = [1, 2.5]` → `double[]` (common denominator of int and double is double).
**Trade-offs:** `Object[]` from empty literal is rarely useful but correct and consistent
**Sources:** MVELToJavaRewriter.java:332-388
**Exploration:** deep-analysis
**Status:** captured

## D4: Target-type-driven rewriting strategy

**Choice:** Approach A — intercept in `VariableDeclarationExpr` and `AssignExpr` handling, check target type before generic list rewriting runs. Walk into ternary branches and nested expressions to find `ListCreationLiteralExpression` nodes.
**Alternatives:**
- Walk up AST from `ListCreationLiteralExpression` to find target type — fragile, doesn't work when literal is nested (e.g., wrapped in inline cast)
- New AST node `UnifiedCreationLiteralExpression` — unnecessary complexity, existing node works fine
**Rationale:** The declaration handler already processes `VariableDeclarationExpr` with access to both type and initializer. Adding target-type checking there is minimal change. The generic list rewriter doesn't change. Extending to `AssignExpr` handles the `x = ["a", "b"]` case where `x` is already declared with an array type. Walking into ternary branches handles `String[] x = cond ? ["a"] : ["b"]`.
**Trade-offs:** Only works at declaration and assignment sites with known target types, not in method arguments or return statements — but that matches the design decision that `[a,b,c]` defaults to List in non-declaration contexts
**Sources:** MVELToJavaRewriter.java:757-803
**Exploration:** quick
**Status:** revised (post-review: added AssignExpr support and ternary branch walking per R1-13, R1-15)

## D5: Collection type mapping for unified literal

**Choice:** Target-type-driven: array types → `ArrayCreationExpr`, concrete collection types → `new ConcreteType<>(Arrays.asList(...))`, interface types → default impl mapping, `List`/`var` → current ArrayList behavior. Inline cast (`#Set<String>`) overrides.
**Alternatives:**
- Restrict to List and array only — simpler but artificially limited when the infrastructure supports more
**Rationale:** Since `[a,b,c]` already produces an `ArrayList(Arrays.asList(...))`, wrapping in a different collection type is mechanical. Interface-to-impl mapping: `Set` → `LinkedHashSet` (preserves insertion order), `Queue` → `ArrayDeque`, `Deque` → `ArrayDeque`, `Collection` → `ArrayList`.
**Trade-offs:** More collection types to test; interface-to-impl mapping is a convention that users might disagree with
**Sources:** MVELToJavaRewriter.java:332-388, issue #622
**Exploration:** quick
**Status:** captured

## D6: Multi-dimensional `[T]` syntax

**Choice:** Allow `[int[]]` → `int[][]` (natural composition of `[T]` with Java's `T[]`). Defer exotic syntaxes (`[[int]]`, `[int][]`) to #631.
**Alternatives:**
- Reject all multi-dim with `[T]` including `[int[]]` — artificial friction since the grammar handles it naturally
- `[[int]]` for `int[][]` — visually ambiguous with nested list literals
- `[int][]` for `int[][]` — mixed syntax
**Rationale:** `mvelArrayType: '[' typeType ']'` naturally handles `[int[]]` because `int[]` is a valid `typeType`. The semantics are unambiguous — `[int[]]` is `int[][]`. Rejecting it would require explicit visitor code to block something that works for free. The exotic syntaxes (`[[int]]`, `[int][]`) have genuine ambiguity concerns and remain deferred.
**Trade-offs:** None — this is a free consequence of the grammar design
**Sources:** GitHub issue #631
**Exploration:** quick
**Status:** revised (post-review: allow `[int[]]` per R1-22, narrow deferral to exotic syntaxes only)

## D7: Inline cast override mechanism for collection literals

**Choice:** When the rewriter encounters `InlineCastExpr` wrapping a `ListCreationLiteralExpression`, use the cast type as the target type for collection mapping. The list literal is converted to the target collection type directly — not first to ArrayList then cast.
**Alternatives:**
- Emit a Java cast `(Set<String>) new ArrayList(...)` — fails because ArrayList is not a Set
**Rationale:** `[a, b]#Set<String>` means "create a Set from these elements." The rewriter must detect this pattern and apply the same target-type-driven conversion as declarations, using the inline cast type as the target. This extends D4's rewriting to work in expression position when explicitly typed via inline cast.
**Trade-offs:** Adds another code path in the rewriter for inline cast detection
**Sources:** Mvel3Parser.g4:81, MVELToJavaRewriter.java
**Exploration:** quick (post-review addition per R1-20)
**Status:** captured
