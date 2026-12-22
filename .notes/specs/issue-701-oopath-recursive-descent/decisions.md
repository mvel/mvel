## D1-701: Implementation platform — actual visitor, not aspired OOPathStep (D7)

**Choice:** Design recursive descent against the **actual ANTLR visitor implementation** in `Mvel3InterpreterVisitor.visitOoPathNavigationExpression`, not against the aspirational D7 `OOPathStep` pipeline from issue-545.
**Alternatives:**
- Design against D7 (OOPathStep) and implement D7 first — cleaner long-term but adds two layers of complexity simultaneously
- Design against current impl and migrate later — ships sooner, creates migration debt
**Rationale:** D7 (OOPathStep pipeline pattern) from issue-545 decisions was an architectural aspiration that was NOT implemented. The actual `visitOoPathNavigationExpression` uses ANTLR visitor with `isCollectionOrArray()` runtime dispatch — it does not use an OOPathStep abstraction. Building recursive descent on an abstraction that doesn't exist forces a two-step migration (implement D7, then implement recursive descent on D7). The right sequencing: implement recursive descent at the visitor layer alongside the existing OOPath implementation, then refactor both to D7 in a separate issue (file issue-7XX). This keeps issue-701 focused on feature delivery.
**Trade-offs:** Issue-701 makes the D7 migration harder (more code to refactor). Mitigated by keeping the recursive descent logic isolated in a dedicated visitor method.
**Sources:** `Mvel3InterpreterVisitor.visitOoPathNavigationExpression` (line 1836), `OOPathChunk.java` (no OOPathStep abstraction in codebase)
**Exploration:** quick-pick
**Status:** captured (R1-02 response)

## D2-701: Recursive descent semantics — instanceof type filter, depth-first pre-order

**Choice:** `../(Employee)` means depth-first traversal of the entire object graph, returning the target property from every node where `Employee.class.isAssignableFrom(node.getClass())` is true (subtypes included). This is NOT jq structural enumeration (emit all values), NOT XPath name matching (string comparison on tag name). It is a Java-type-aware traversal that is closest to XPath's typed node test (`//Employee/name`) but using Java `instanceof` semantics.
**Alternatives:**
- Exact class match (`node.getClass() == Employee.class`) — excludes subtypes; too restrictive for typical OO use cases
- jq semantics (`../name` on all nodes) — returns `List<Object>`; loses type safety
- Gremlin semantics (follow typed edges) — not applicable; MVEL traverses Java properties, not graph edges
**Rationale:** `isAssignableFrom` is the Java standard for "is this an Employee" and handles inheritance naturally. A `SeniorEmployee extends Employee` should be matched by `../(Employee)`. Excluding subtypes would surprise Java developers. Depth-first pre-order matches XPath document order and jq traversal order, making the behavior predictable.
**Trade-offs:** `isAssignableFrom` is slower than exact class match. Mitigated by not being on a hot path (recursive descent is explicit, not every expression).
**Sources:** Issue #701 design questions §2 (pattern-based approach), issue-545 D3 (type-aware), Java `Class.isAssignableFrom()`
**Exploration:** quick-pick
**Status:** captured (R1-03 response)

## D3-701: D3 exception — recursive descent requires runtime type checks

**Choice:** Recursive descent is a **justified exception** to issue-545 D3 (resolve iteration strategy once per segment from declared type). The type filter `(Employee)` in recursive descent IS a runtime `instanceof` check, evaluated at every visited node. This is not a regression — it is architecturally necessary.
**Alternatives:**
- Compile-time determination of descent strategy — impossible; there is no declared type at unknown depth
- Forbid typed recursive descent — eliminates the type-safe use case that motivates the feature
**Rationale:** D3 applies to known-path OOPath where the declared type of each segment's property is statically knowable from the root object's class. Recursive descent traverses to arbitrary depth through unknown types — there IS no declared type to resolve at compile time. This distinction is fundamental: D3 is about deterministic per-segment strategy for KNOWN paths; recursive descent is explicitly for UNKNOWN paths. Attempting to apply D3 to recursive descent is a category error.
**Trade-offs:** None — the exception is mandatory. The runtime `instanceof` check in recursive descent does not affect the existing OOPath segments, which remain eligible for the D3 optimization when D7 is implemented.
**Sources:** Issue-545 D3, `Class.isAssignableFrom()`, XPath `instanceof` semantics for `//Employee`
**Exploration:** deep (justified exception to prior decision)
**Status:** captured (R1-04 response)

## D4-701: Syntax choice — `../(Employee).name` with optional cast

**Choice:** `../(Employee).name` is the primary typed form. `../name` (bare, without cast) is also permitted, returning `List<Object>`. The `(Employee)` part is a **type filter**, not a Java cast — it filters visited nodes to those passing `instanceof Employee`. This is documented explicitly as differing from Java cast semantics (no `ClassCastException` on non-matching types; non-matching nodes are silently skipped).
**Alternatives:**
- Require cast always — eliminates the jq "find all name fields anywhere" use case; unnecessarily restrictive
- Use `#Employee#.name` syntax (OOPathChunk.inlineCast) — `#Type#` is a cast assertion ("I know this IS an Employee"), semantically different from a type filter. The existing `inlineCast` field is for Drools-style inline casting on a known element, not for type-based filtering during descent.
- Use `../<Employee>.name` with angle brackets — avoids confusion with Java cast but angle brackets conflict with generics in expression context
- Use `../Employee:.name` with colon separator — unfamiliar, no precedent in comparable languages
**Rationale:** `(Employee)` is visually similar to Java cast, which is intentional — it makes the type constraint legible to Java developers. The difference (filter vs assertion) is documented. The alternative syntaxes have higher unfamiliarity costs. The existing `inlineCast` field (`#Type#`) serves a genuinely different purpose and must remain separate. `../name` without cast is permitted because the jq use case ("find all name fields in the tree") is legitimate even without type safety.
**Trade-offs:** Users may confuse `../(Employee)` with a Java cast. Mitigated by documentation and by the fact that MVEL expressions are not Java — MVEL users already know they're in a different context.
**Sources:** Issue #701 §3 (user-initiated cast), jq `.. | .name?`, OOPathChunk.inlineCast field (kept for Drools inline cast, not reused)
**Exploration:** quick-pick, with awareness of existing inlineCast field
**Status:** captured (R1-06 response)

## D5-701: Lexer token — `../` as `RECUR_DESC` token, following `RANGE_EXCL` precedent

**Choice:** Add `RECUR_DESC : '../'` as a lexer rule in `Mvel3Lexer.g4`, placed BEFORE `RANGE : '..'`. This follows the existing precedent of `RANGE_EXCL : '..<'` placed before `RANGE` to handle `../` vs `..` disambiguation via ANTLR4's longest-match rule.
**Alternatives:**
- Context-sensitive lexer — not needed; ANTLR4's maximum-munch handles this correctly
- Use whitespace-required `.. /` — awkward syntax, no analogue in other languages
- Use different token like `//` — conflicts with Java comment
**Rationale:** ANTLR4 uses maximum munch: for input `../`, the lexer matches `../` (3 chars) over `..` (2 chars). The existing `RANGE_EXCL : '..<'` before `RANGE : '..'` establishes exactly this pattern. For input `a../b`, the lexer correctly identifies `a` (identifier), then `../` (RECUR_DESC), then `b` (identifier). No whitespace requirement needed. The token is unambiguous.
**Trade-offs:** None. Straightforward lexer rule addition.
**Sources:** `Mvel3Lexer.g4` (RANGE_EXCL before RANGE precedent), ANTLR4 maximum munch rule
**Exploration:** quick-pick, verified against lexer
**Status:** captured (R1-15 response)

## D6-701: Traversal scope — all non-primitive properties recursed, type filter on emission only

**Choice:** During recursive descent, the traverser recurses into ALL non-primitive, non-null properties of EVERY visited node, regardless of the type filter. The type filter `(Employee)` is applied to determine which nodes to EMIT properties from, not which nodes to recurse into.

For a node of type `Department` with `{manager: Employee, name: String, employees: List<Employee>}`:
- Recurse into `manager` (reference type — might lead to more Employees)
- Recurse into `employees` (collection of reference types)
- Skip `name` (String is primitive/terminal — leaf node, never recursed into)

Primitive/terminal types that are NOT recursed into:
- Primitive types and their wrappers (`int`/`Integer`, `char`/`Character`, `boolean`/`Boolean`, etc.)
- `String`
- `Number` and all subclasses (`BigDecimal`, `BigInteger`, `Long`, `Double`, etc.)
- `Enum` subclasses
- `java.time.*` temporal types (`LocalDate`, `LocalDateTime`, `Instant`, `Duration`, `ZonedDateTime`, `OffsetDateTime`, `LocalTime`, `Period`, `Year`, `YearMonth`, `MonthDay`)
- `java.util.Date`, `java.sql.Date`, `java.sql.Timestamp`
- `java.util.UUID`
- `Class<?>`
- `java.net.URI`, `java.net.URL`

The rule: a type is terminal if it is a well-known JDK value type — immutable, identity-less, used as a leaf in object graphs. Recursing into `LocalDate.getYear()` or `String.getBytes()` would produce nonsensical traversal results. This list is authoritative and can be extended if new JDK value types emerge.
**Alternatives:**
- Only recurse into properties compatible with the target type or its supertypes — misses cases where non-Employee nodes contain Employees
- Recurse into all properties including primitives — wastes cycles attempting to traverse String/int fields
- Use DataAccessor heuristics to determine what to traverse — over-engineering for the traversal strategy
**Rationale:** The whole point of recursive descent is "find this type anywhere in the graph." If we only recurse into nodes of compatible type, we miss Employee nodes nested inside Department nodes. Full traversal of all reference-type properties is the correct semantics, with the type filter as a pure emission gate. This matches jq's `..` (traverse all, filter on emission) and XPath `//` (traverse all document nodes, test on match).
**Trade-offs:** May traverse more nodes than expected if the object graph has deep unrelated branches. Acceptable — the user chose `../` specifically for "search everywhere."
**Sources:** Issue #701 §4 (graph vs tree), jq `.. | .name?` semantics, XPath `//` document traversal
**Exploration:** quick-pick
**Status:** revised (R2-04 — extended terminal type list to cover java.time.*, UUID, Class, Character, URI/URL)

## D7-701: DataAccessor integration — `propertyNames()` for enumeration, requires new wiring

**Choice:** Recursive descent uses `DataAccessor.propertyNames(Object target)` for DataAccessor-backed objects (JSON/YAML, Maps) and `BeanInfo.getPropertyDescriptors()` for plain POJOs. The DataAccessor API (`propertyNames()`) already exists. However, the existing OOPath interpreter does NOT use DataAccessors — it uses its own inline `getProperty()` (Map.get → getter reflection → public field) and `populateOoPathScope()` (Map instanceof check + BeanInfo). Recursive descent introduces the DataAccessor integration point into the OOPath interpreter: `evalContext.getMetaModel().findAccessor(node)` → `accessor.propertyNames(node)` for property enumeration, with fallback to `BeanInfo` when no accessor is registered.
**Alternatives:**
- Use only BeanInfo/Map inline resolution (match existing OOPath) — contradicts the stated motivation (CaseHub graph-like data backed by Jackson/JSON-P DataAccessors)
- Migrate all of OOPath to DataAccessors first — scope creep; recursive descent can be the first OOPath integration point
- Restrict recursive descent to reflective POJOs only — directly contradicts the stated motivation
**Rationale:** The `DataAccessor` interface (from issue-677) declares `Set<String> propertyNames(Object target)`. `MetaModel.findAccessor()` locates the accessor for a given object by walking the class/interface hierarchy. `EvalContext.getMetaModel()` is accessible from the interpreter (already used in `visitCastExpression` and `visitInlineCastExpression`). The new code is: check MetaModel for a registered accessor; if found, use `propertyNames()` + `get()` for enumeration and property access; if not found, fall back to `BeanInfo.getPropertyDescriptors()`. This makes recursive descent the first OOPath feature to integrate with DataAccessors, establishing the pattern for migrating existing OOPath segments later.
**Trade-offs:** Recursive descent will be the only OOPath visitor method using DataAccessors. This creates an asymmetry: existing `./` OOPath uses inline resolution; new `../` uses DataAccessor-first with fallback. Acceptable — the asymmetry is resolved when existing OOPath is migrated to DataAccessors (tracked as future D7 migration issue).
**Sources:** `DataAccessor.java` (line 12 — `Set<String> propertyNames(Object target)`), `MetaModel.findAccessor()` (line 59), `EvalContext.getMetaModel()` (line 133), `Mvel3InterpreterVisitor.getProperty()` (line 740 — does NOT use DataAccessor), `Mvel3InterpreterVisitor.populateOoPathScope()` (line 1892 — does NOT use DataAccessor)
**Exploration:** verified against codebase
**Status:** revised (R2-01 — corrected misleading "no extension required" claim; honestly states the new wiring needed)

## D8-701: Duplicate results — allowed (document order, like XPath/jq)

**Choice:** Duplicate results are permitted. If a `Manager` is referenced by two `Department` nodes, `../(Employee).name` returns the manager's name twice. No identity-based deduplication is performed.
**Alternatives:**
- Identity-based deduplication (IdentityHashSet during traversal) — eliminates duplicates but adds memory overhead for every traversal, even pure-tree cases
- Configurable via expression syntax — overcomplicates the common case
**Rationale:** XPath `//` returns nodes in document order with duplicates if structure allows. jq `..` similarly emits every match in traversal order. Duplicates are observable and meaningful ("this person appears in two places"). Users who need deduplication can collect to `Set<String>` or use `.distinct()` on the result list. Identity deduplication would have to maintain an `IdentityHashSet` for the entire traversal — extra allocation for the common case (pure trees).
**Trade-offs:** DAG traversal returns duplicates; users must handle this explicitly.
**Sources:** XPath document order, jq `..` traversal, issue #701 §4 (graph vs tree)
**Exploration:** quick-pick
**Status:** captured (R1-11 response)

## D9-701: Traversal order — depth-first pre-order

**Choice:** Results are returned in depth-first pre-order: a node's matching property is emitted BEFORE recursing into its children. This means for a tree `A → {B, C}`, `B → {D}`, the order is A, B, D, C.
**Alternatives:**
- Depth-first post-order (children before node) — counter-intuitive for most use cases
- Breadth-first — requires a queue; more memory; less natural for POJO traversal
- Unspecified — creates non-deterministic tests
**Rationale:** Depth-first pre-order matches XPath document order and jq `..` traversal. It is the most natural order for tree/graph traversal (visit this node, then recurse). It enables test determinism and matches user expectations from XPath/jq analogies.
**Trade-offs:** None significant.
**Sources:** XPath document order, jq traversal order
**Exploration:** quick-pick
**Status:** captured (R1-12 response)

## D10-701: Cycle detection — ancestry-path tracking, silently stop branch

**Choice:** Each recursive descent evaluation (`../` expression) maintains an **ancestor stack** (`IdentityHashSet<Object>` used as a push/pop set). When entering a node: check if the node's identity is in the ancestor set; if yes, this is a cycle — silently stop that branch (do not recurse, do not emit). If no, add the node to the ancestor set, process it (emit if matching, recurse into properties), then remove it from the ancestor set when leaving.

This is **ancestry-path** cycle detection, NOT global visited-set deduplication. A node reachable via two independent paths (DAG convergence) is visited and emitted both times — consistent with D8-701 (duplicates allowed). Only a node that appears in its own ancestry (A → B → C → A) is a cycle and is stopped.
**Alternatives:**
- Global IdentityHashSet (never remove) — prevents cycles BUT also prevents DAG duplicates, contradicting D8-701. A node reached via two independent paths would be suppressed on the second path, changing semantics from "document order like XPath/jq" to "set semantics." This was the original D10-701 choice; revised because the contradiction with D8-701 is a correctness bug.
- Depth limit only (e.g., max 100 levels) — cannot distinguish deep legitimate trees from actual cycles. A blunt instrument.
- No cycle detection (let StackOverflowError propagate) — unacceptable for a language runtime; self-referential types like `Employee.manager: Employee` are common.
- Throw an exception on cycle — inconsistent with D6 (issue-545) null-safety philosophy. Cycles are structural, not programmer errors.
**Rationale:** The key distinction is between **cycles** (self-referential paths: node is its own ancestor → infinite recursion) and **DAG convergence** (same node reachable via multiple independent paths → duplicates). D8-701 explicitly allows duplicates for DAG convergence. A global IdentityHashSet conflates these two cases — it suppresses DAG duplicates as a side effect of cycle prevention. Ancestry-path tracking correctly separates them: push on enter, pop on leave. `IdentityHashSet` gives O(1) add/remove/contains with identity semantics (`System.identityHashCode()` and `==`). The ancestor set is typically very small (bounded by traversal depth, not total nodes). Silently stopping the branch on a cycle is consistent with OOPath null-safety: a cycle is structurally "this path goes nowhere new."
**Trade-offs:** Slightly more complex than a global visited set — requires push/pop discipline. The ancestor set is bounded by traversal depth (O(d) memory), which is smaller than the O(n) global set. For pure trees, the ancestor set is never triggered and the push/pop overhead is minimal.
**Sources:** Issue #701 §4 (graph vs tree, cycle detection concern), D8-701 (duplicates allowed — DAG convergence), `java.util.Collections.newSetFromMap(new IdentityHashMap<>())`, D6 from issue-545 (null-safety)
**Exploration:** quick-pick, revised after R3-01 exposed contradiction with D8-701
**Status:** revised (R3-01 — changed from global IdentityHashSet to ancestry-path tracking to preserve D8-701 duplicate semantics)

## D11-701: Parser grammar — two expression alternatives for recursive descent

**Choice:** Add two expression alternatives to `Mvel3Parser.g4`, ordered typed-first:
```
| expression RECUR_DESC '(' typeType ')' '.' ooPathSegment ('/' ooPathSegment)*  #RecursiveDescentTypedExpression
| expression RECUR_DESC ooPathSegment ('/' ooPathSegment)*                       #RecursiveDescentBareExpression
```
The typed form `../(Employee).name` starts with `'('` after `RECUR_DESC`; the bare form `../name` starts with `identifier` or `'['` (from `ooPathSegment`). These are LL(1)-distinguishable: the first token after `RECUR_DESC` determines which alternative the parser takes — `'('` for typed, `identifier`/`'['` for bare.
**Alternatives:**
- Single rule with optional type filter — `expression RECUR_DESC ('(' typeType ')' '.')? ooPathSegment...` — works but makes the `.` after `)` load-bearing for the parse; two explicit alternatives are clearer in the grammar and generate separate visitor methods
- Merge into existing OOPath rule — the existing `OoPathNavigationExpression` uses `PATH_NAV`; recursive descent uses `RECUR_DESC` and has different semantics (depth-first traversal vs segment-by-segment). Separate rules keep the grammar and visitors clean.
**Rationale:** After `RECUR_DESC`, the parser is not in general expression context. `ooPathSegment` starts with `identifier` or `'['` — never `'('`. So `'('` unambiguously selects the typed form. The `typeType` rule in ANTLR4 is well-defined (class/interface types, primitives, arrays). There is no ambiguity with parenthesized expressions because parenthesized expressions are not valid in `ooPathSegment` position.
**Trade-offs:** Two visitor methods instead of one. This is a benefit — the typed and bare forms have different runtime behavior (type filter vs no filter) and should be handled separately.
**Sources:** `Mvel3Parser.g4` lines 108, 299-302 (existing OOPath rule, ooPathSegment rule), ANTLR4 LL(*) parsing
**Exploration:** quick-pick, surfaced by reviewer in R2-02
**Status:** captured (R2-02 response)

## D12-701: `RECUR_DESC` does not conflict with valid range-then-division

**Choice:** The `RECUR_DESC : '../'` token does not steal any valid expression from users. MVEL range expressions require two operands (`a..b`); `a../b` is not a valid range-then-division because `a..` (range with implicit end) followed by `/b` (division) is not grammatically valid — the range operator binds tighter and expects both operands. This is a documentation note, not a design constraint.
**Alternatives:** N/A — no conflict exists
**Rationale:** Ranges in MVEL are `a..b` or `a..<b`. A range requires an explicit right operand. `a../b` cannot be parsed as range-then-division under the existing grammar, so the RECUR_DESC token cannot steal a valid expression.
**Trade-offs:** None.
**Sources:** `Mvel3Parser.g4` range rule, `Mvel3Lexer.g4` RANGE/RANGE_EXCL tokens
**Exploration:** quick-pick, surfaced by reviewer in R2-05
**Status:** captured (R2-05 response)
