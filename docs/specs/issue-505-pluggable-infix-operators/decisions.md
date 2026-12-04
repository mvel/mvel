# Decisions — Pluggable Infix Operators (#505)

## D1: Grammar approach — context-free, no semantic predicates

**Choice:** The ANTLR4 grammar always parses `expression identifier arguments? expression` as an infix expression, for ANY identifier. The parser does not check whether the identifier is a registered operator. Validation happens in the semantic phase (rewriter).

**Alternatives:**
- Context-sensitive parsing (JavaCC `isPointFreeOperator()` LOOKAHEAD) — couples parser to operator registry, the C++ trap
- Semantic predicates in ANTLR4 — kills DFA cache, couples grammar to external state
- Multiple grammar variants — one per operator set, unmanageable

**Rationale:** Phase separation. Parsing is context-free; operator validation is semantic. The existing JavaCC `PointFreeExpr` used `isPointFreeOperator()` in LOOKAHEAD — that's the context-sensitive approach we're deliberately avoiding. Java-like syntax with mandatory semicolons means `a foo b` has no other valid parse, so no disambiguation is needed.

**Trade-offs:** Parser accepts invalid infix expressions (unknown operators) — these are caught as semantic errors, not parse errors. Error messages say "unknown operator" instead of "syntax error."

**Sources:** C++ undecidability proof (2003), Kotlin ANTLR4 grammar (always parses infix), DRL6Expressions.g line 3717 (context-sensitive LOOKAHEAD)

**Exploration:** deep-analysis
**Status:** captured

## D2: Extensibility model — open set, any identifier can be infix

**Choice:** Any identifier can be used as an infix operator when imported by the caller. The set of operators is not known at grammar-design time. This supports user-defined operators, Drools accumulate functions, and future extensions without grammar changes.

**Alternatives:**
- Fixed set of hardcoded operators (Drools DRL, Groovy) — can't extend without grammar changes
- Author-declared (`infix` keyword like Kotlin) — doesn't work for existing Java standard library methods

**Rationale:** MVEL3 serves Drools, which needs pluggable accumulate functions imported at use-site. The same mechanism must work for both infix operators and accumulate functions. Kotlin's model (any `infix fun`) shows this works at scale; Scala's experience shows starting open is fine as long as activation is opt-in.

**Trade-offs:** More permissive grammar means more reliance on semantic validation for error reporting.

**Depends on:** D1 (context-free grammar enables open set without semantic predicates)

**Sources:** Kotlin `infix fun`, Scala 3 `infix` modifier, Drools `EvaluatorDefinition` SPI

**Exploration:** deep-analysis
**Status:** captured

## D3: Activation model — caller imports

**Choice:** The caller imports a function as an infix operator at the use site. The function author doesn't need to declare anything special. Any compatible method (correct signature) can be used as infix.

**Alternatives:**
- Author declares (Kotlin `infix` keyword) — requires touching every function definition, doesn't work for `String.matches()` etc.
- Both layers (author marks + caller imports) — maximum safety but maximum ceremony, overkill for MVEL3

**Rationale:** Works with existing Java methods. The import is via `MVELBuilder.addOperator(Class<?> operatorClass)` at the API level. Drools would call this during rule compilation to register available operators.

**Trade-offs:** No declaration-site control — the author can't prevent their method from being used as infix. Acceptable because MVEL3 is an expression language embedded in Drools, not a general-purpose language.

**Sources:** Drools `setPointFreeOperators(Collection<String>)`, Kotlin caller-side resolution

**Exploration:** quick
**Status:** captured

## D4: Argument syntax — parentheses `()`

**Choice:** Operator arguments use parentheses: `a strsim(0.8) b`. Not square brackets.

**Alternatives:**
- Square brackets `[]` (DRL legacy: `after[3m, 5m]`) — DRL precedent but already overloaded in MVEL3 (list literals, index access)
- No arguments — too limiting for probability thresholds and operator configuration

**Rationale:** Parentheses are Java-consistent and reinforce the mental model that operators transpile to method calls. `a strsim(0.8) b` → `Strsim.apply(a, b, 0.8)` — the `()` is consistent in both forms. No backward compatibility constraint (user confirmed clean slate).

**Trade-offs:** Visually similar to method calls, but the infix position disambiguates.

**Sources:** User preference; Java convention; DRL `[]` rejected as overloaded

**Exploration:** quick
**Status:** captured

## D5: Imperfect reasoning prefix — `~` retained

**Choice:** The `~` character prefixes any operator (named or symbolic) to signal "use the imperfect/probabilistic version." `a ~contains b`, `a ~==(0.8) b`.

**Alternatives:**
- Drop prefix, use arguments as mode switch — insufficient because `==` can't take arguments in its crisp form; the prefix is a cross-cutting concern across ALL operators
- Different character (`?`, `%`) — `?` conflicts with ternary/null-safe; `%` not intuitive
- `NOT` keyword (DRL existing) — only handles negation, not imperfect mode

**Rationale:** `~` has no grammar ambiguity in ANTLR4. ANTLR4's left-recursive rule transformation puts prefix unary (`~x` = bitwise NOT) in base alternatives and infix continuation (`a ~contains b`) in suffix alternatives — they're structurally separated and never compete. All cases work: `a ~contains b` (imperfect infix), `a contains ~b` (crisp infix with bitwise-NOT operand), `a ~contains ~b` (imperfect infix with bitwise-NOT operand).

**Trade-offs:** `~` is bitwise NOT in Java — dual meaning could confuse newcomers. But the positions are unambiguous syntactically.

**Sources:** DRL planned-but-unfinished `~soundslike` prefix; ANTLR4 left-recursive rule transformation analysis

**Exploration:** deep-analysis
**Status:** captured

## D6: Imperfect symbolic operators — `~` prefix with optional arguments

**Choice:** Built-in symbolic operators get imperfect variants via `~` prefix with optional arguments: `a ~==(0.8) b`, `a ~>(0.5) b`. Separate grammar alternative from standard operators.

**Alternatives:**
- Only named operators support imperfect mode — too limiting; `==` with probability is a core requirement
- Compound tokens (`~==` as a single lexer token) — inflexible, requires lexer rule per combination

**Rationale:** The `~` prefix before a symbolic operator is unambiguous in the grammar. It creates a separate expression alternative at the same precedence level. Arguments configure the threshold/confidence.

**Trade-offs:** Adds grammar complexity for each supported symbolic operator. Limited to the predefined symbolic set — but that set is Java's operators, which is closed anyway.

**Depends on:** D5 (imperfect prefix)

**Sources:** Drools imperfect reasoning requirements; probability reasoning for rule engines

**Exploration:** quick
**Status:** captured

## D7: Parameter mapping — annotation-based SPI

**Choice:** Operator implementations use annotations to declare parameter roles: `@Left` (left operand), `@Right` (right operand), `@Arg` (inline arguments). The transpiler reads annotations at compile time to generate the correct method call.

**Alternatives:**
- Interface-based (`InfixOperator<L,R,O>` interface) — simpler but less flexible; can't use existing methods without wrapping; no custom parameter ordering
- Convention-based (first param = left, second = right, rest = args) — fragile, no self-documentation

**Rationale:** Annotations decouple the method signature from the syntactic position. The implementor can order parameters however makes sense for their API. The transpiler resolves the mapping at compile time — no runtime reflection.

**Trade-offs:** Requires annotation processing infrastructure. More ceremony than convention-based.

**Sources:** Manifold's structural typing (concept), JAX-RS `@PathParam`/`@QueryParam` (pattern)

**Exploration:** quick
**Status:** captured

## D8: Execution strategies — four types, implementor declares

**Choice:** Four execution strategies, declared by the operator implementation:

1. **Static method** — stateless, no config: `Strsim.apply(a, b)`
2. **Reusable instance** — constant args, construct once: `new Strsim(0.8)` cached as field
3. **Per-call instance** — variable args, construct each time: `new Strsim(threshold)`
4. **Externally managed** — stateful, continuously updated model, injected by runtime (Drools engine)

**Alternatives:**
- Caller decides strategy — wrong; the implementor knows the cost/state characteristics
- Single strategy (all static) — insufficient for stateful operators with underlying statistical models

**Rationale:** The managed strategy is a Drools requirement: operators backed by continuously updated statistical models (Bayesian networks, similarity indices) that persist across evaluations. These can't be static (they have state) or per-call (the model is expensive and shared). They must be injected by the runtime container.

**Trade-offs:** Four strategies increase transpiler complexity. The managed strategy requires the evaluator to accept injected operator instances (constructor injection or registry lookup).

**Depends on:** D7 (annotations declare the strategy via class structure)

**Sources:** Drools imperfect reasoning; dependency injection patterns; user experience with long-lived statistical models

**Exploration:** deep-analysis
**Status:** captured

## D9: AST approach — new clean node, not evolved from PointFreeExpr

**Choice:** Define a new `InfixOperatorExpr` AST node in the JavaParser fork. Do not evolve the existing `PointFreeExpr`.

**Alternatives:**
- Evolve `PointFreeExpr` — carries DRL baggage (4 fixed temporal arguments, `HalfPointFreeExpr` coupling)
- Use ANTLR4 parse tree directly — loses JavaParser's symbol resolution, pretty printing, visitor infrastructure

**Rationale:** `PointFreeExpr` was designed for DRL's specific constraint model (temporal arguments, half-expressions). The new infix operator system has different requirements (generic argument list, imperfect flag, annotation-based mapping). Clean break is cheaper than evolution.

**Trade-offs:** Parallel infrastructure until JavaCC `PointFreeExpr` is fully removed. But `DrlxParser` is already `@Deprecated(forRemoval = true)`.

**Sources:** `PointFreeExpr` source analysis; `DrlxParser` deprecation status

**Exploration:** quick
**Status:** captured
