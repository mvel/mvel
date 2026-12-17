## D1: OOPath syntax — how to introduce path expressions

**Choice:** `./` (dot-slash) as a path navigation operator, lexed as a single `PATH_NAV` token
**Alternatives:**
- Leading `/` as prefix — unambiguous in ANTLR4 (no left operand), single character, XPath-familiar. But cannot root on an arbitrary expression — requires pre-assignment to a variable, which isn't always possible in single-expression contexts.
- Bare `expr/segment` — ambiguous with division. Not viable.
- `$/segment` — collides with existing `$` end-position semantics.
- Keyword prefix (`path ...`) — keyword reservation cost too high.
- Semantic `.` with `[?pred]` filter brackets — requires type-aware parsing to distinguish flatMap from member access. Not viable.
- Both `/` (prefix) and `./` (infix) — works but two entry points for the same feature adds grammar and visitor complexity.
**Rationale:** `./` is unambiguous because `.` in member access is always followed by an identifier, never `/`. Supports arbitrary expressions as root (`getCompany()./departments[...]`). No single ASCII punctuation character is available — all are taken by Java/MVEL operators. `./` can be lexed as a single token despite being two characters. MVEL expressions often run in single-expression contexts where multi-statement pre-assignment is not available, ruling out the leading-`/` alternative.
**Trade-offs:** Two characters instead of one. Users must learn the `./` digraph.
**Sources:** Mvel3Parser.g4 (expression rule, division at level 12), Mvel3Lexer.g4/JavaLexer.g4 (all single-char punctuation taken), OOPathExpr/OOPathChunk AST in mvel3-ast
**Exploration:** deep-analysis
**Status:** captured

## D2: Predicate scoping inside `[...]`

**Choice:** Implicit scope — predicates see the current element's properties directly
**Alternatives:**
- Explicit reference (`it.city`, `$.city`) — less magical, more verbose, breaks XPath familiarity
**Rationale:** Consistent with XPath and Drools OOPath. The predicate is conceptually a filter on "the current thing" — requiring an explicit reference adds noise without clarity. Element properties shadow context variables (closest scope wins), matching lexical scoping conventions.
**Trade-offs:** Name shadowing — if a context variable and an element property share a name, the element property wins. Users must qualify the context variable if they need it inside a predicate.
**Sources:** XPath predicate scoping, Drools OOPath predicate semantics
**Exploration:** quick
**Status:** captured

## D3: Collection traversal — type-aware, not runtime-polymorphic

**Choice:** Resolve iteration strategy once per segment from the property's declared type, in both interpreter and transpiler modes. The transpiler generates type-specific code (e.g., `list.stream()`, `Arrays.stream(arr)`, `set.stream()`). The interpreter resolves the property type via reflection on first pass and caches the strategy per segment — no `instanceof` on the hot path.
**Alternatives:**
- Runtime `instanceof` dispatch per evaluation — simple to implement but wasteful; type is known and stable
- Assume `List` everywhere — ignores arrays, Sets, other Iterables
**Rationale:** MVEL3 knows types in both modes — the transpiler via the type solver, the interpreter via reflection. Using that knowledge avoids per-invocation dispatch overhead and generates cleaner transpiled code. Handles List, Set, Collection, Iterable, arrays, and single values.
**Trade-offs:** More upfront work to resolve and cache strategies. If a property's type changes at runtime (e.g., generics erasure, dynamic proxies), the cached strategy could be wrong — but this is an edge case that affects all of MVEL3's property resolution, not just OOPath.
**Sources:** EvalContext.java (PropertyResolver chain), MVELToJavaRewriter (type solver usage), Mvel3InterpreterVisitor (getProperty/resolveProperty)
**Exploration:** quick
**Status:** captured

## D4: Return type — target-type inferred with lazy iteration

**Choice:** The last segment's declared type is the element type `T`. If any segment along the path encounters a collection/array, the result is a collection of `T` — the specific collection type adapts to usage context (assignment to `List<T>` collects to list, `Set<T>` to set, `T[]` to array; `for-each` produces `Iterable<T>`/`Stream<T>` with no collect; method argument infers from parameter type; no context defaults to `List<T>`). If no segment encounters a collection, the result is `T` directly — a scalar, and must match the target type.
**Alternatives:**
- Always `List` — simpler but forces materialization even when unnecessary (e.g., in loops), and requires manual conversion for Set/array targets
- Preserve last segment's collection type — unpredictable from the expression alone
**Rationale:** Target-type inference is already how MVEL3 handles type coercion. Lazy iteration for `for-each` avoids materializing large collections when only iteration is needed. The transpiler knows the usage context and generates the appropriate terminal operation.
**Trade-offs:** More complex code generation — the transpiler must inspect the parent AST node to determine usage context. Interpreter mode must also check whether the caller needs a materialized collection or an iterator.
**Sources:** MVELToJavaRewriter (existing target-type coercion), CoerceRewriter
**Exploration:** quick
**Status:** captured

## D5: AST nodes — modify existing OOPathExpr/OOPathChunk

**Choice:** Modify existing `OOPathExpr` in javaparser-mvel: add a `root` field (`Expression`), change `OOPathChunk.condition` from `NodeList<DrlxExpression>` to `NodeList<Expression>`. Keep `passive`/`singleValue` flags (harmless, Drools may still use them).
**Alternatives:**
- Create new MVEL3-specific AST nodes — avoids touching Drools code but duplicates structure unnecessarily
**Rationale:** The existing nodes model the right structure (chunks with field + conditions). They just need a root and standard expression predicates. Modifying in place keeps one AST representation for OOPath across MVEL3 and Drools.
**Trade-offs:** Changes to javaparser-mvel fork affect Drools consumers. Drools code that constructs `OOPathChunk` with `DrlxExpression` conditions will need updating. The `DrlxExpression` type supports bind variables (`$x : expr`) which Drools uses — Drools-side code may need to wrap binds differently.
**Sources:** OOPathExpr.java, OOPathChunk.java, DrlxExpression.java in mvel3-ast
**Exploration:** quick
**Status:** captured

## D6: Null handling — always null-safe

**Choice:** OOPath is inherently null-safe. Null at any segment stops iteration for that branch — no NPE, no empty collection returned from that path. A null root produces an empty result. A null property mid-traversal means that element contributes nothing to the result.
**Alternatives:**
- Opt-in null safety (e.g., `?./` for null-safe, `./` for NPE-on-null) — adds syntax for a mode nobody wants in graph traversal
**Rationale:** OOPath traverses object graphs where nulls are normal (missing addresses, unset managers). Throwing NPE would make OOPath unusable for its primary use case. If you want NPE on null, use regular `.` navigation. Consistent with XPath semantics.
**Trade-offs:** None significant. Users who want NPE on null use regular member access, not OOPath.
**Sources:** Issue #545 acceptance criteria ("null-safe"), XPath empty node-set semantics
**Exploration:** quick
**Status:** captured

## D7: Runtime pipeline — OOPathStep normalization pattern (from permuplate)

**Choice:** Adopt the permuplate `OOPathStep` pipeline pattern. Each path segment becomes a type-erased step with two functions: `traversal` (parent → `Iterable<?>` of children) and `filter` (child → boolean). All collection types are normalized into `Iterable<?>` at step construction:
- Collection/Iterable → use directly
- Array → `Arrays.asList(arr)`
- Single object → null-safe `List.of(v)` or empty list if null

The pipeline executes recursively: for each step, traverse to get children, filter, recurse to next step. At the leaf, collect results.

For the **transpiler**, generate Java code that constructs `OOPathStep` instances and runs `executePipeline`. The type-specific wrapping (array→list, single→singleton) is generated at compile time based on the property's declared type.

For the **interpreter**, the same `OOPathStep` structure works. Property type is resolved via reflection on first pass, the appropriate wrapping strategy is cached, and the pipeline runs with the same recursive traversal.
**Alternatives:**
- Inline stream chains (`flatMap().filter().flatMap()...`) — generates more code, loses the uniform step abstraction, harder to debug
- Fully type-erased runtime with instanceof dispatch per evaluation — wastes cycles on the hot path
**Rationale:** The permuplate DSL proves this pattern works at scale (path2..path6, all tested). Clean separation between traversal and filtering. Type erasure at the step level with typed capture at construction time. The normalization to `Iterable<?>` eliminates per-step dispatch overhead. Recursive `executePipeline` naturally handles arbitrary depth.
**Trade-offs:** Requires a runtime `OOPathStep` class and `executePipeline` method in MVEL3. The step list is allocated once per compiled expression, not per evaluation.
**Sources:** permuplate `OOPathStep.java`, `PathContext.java`, `RuleDefinition.executePipeline()`, `RuleOOPathBuilder.java` (path/pathArray/pathSingle normalization)
**Exploration:** deep-analysis
**Status:** captured
**Status:** captured
