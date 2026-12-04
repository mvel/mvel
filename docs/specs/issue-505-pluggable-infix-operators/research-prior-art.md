# Research: Pluggable Infix Operators — Prior Art and Pitfalls

**Issue:** mvel/mvel#505
**Date:** 2026-12-04
**Purpose:** Gather evidence on how languages handle custom/importable infix operators, what traps exist, and what constraints matter most for MVEL3's transpiler-to-Java architecture with ANTLR4.

---

## 1. How Major Languages Handle Custom Infix Operators

### 1.1 Kotlin — `infix fun`

**Mechanism:** Any single-parameter extension or member function marked with `infix` can be called as `a foo b` instead of `a.foo(b)`. The keyword is opt-in at the declaration site.

**Grammar rule:** The ANTLR4 grammar defines:
```
infixExpression
    : ...
    | infixExpression simpleIdentifier NL* infixExpression
    | ...
    ;
```
Any three consecutive identifiers can be parsed as an infix expression.

**Ambiguity:** The parser cannot distinguish `a foo b` (infix call) from three separate expressions without type information. Kotlin resolves this with a **newline rule**: a newline is allowed only *after* the operator, not before it. `s op\n i` → infix call. `s\n op\n i` → three separate expressions.

**Tradeoff accepted:** The Kotlin compiler accepts that some valid programs produce parse errors because resolving the ambiguity fully would require type information during parsing, which the compiler's architecture deliberately avoids. The specification grammar (ANTLR4) is more permissive than the actual compiler's hand-written parser.

**Key lesson:** Even with a simple `infix` modifier, **consecutive identifiers create parsing ambiguity**. The ambiguity is *syntactic* — the parser cannot know if `a foo b` is an infix call or three expressions without semantic information.

Sources:
- [SonarSource: Challenges of Parsing Kotlin Part II](https://www.sonarsource.com/blog/the-challenges-of-parsing-kotlin-part-ii-lookahead-and-ambiguity/)
- [Kotlin ANTLR4 Grammar](https://github.com/antlr/grammars-v4/blob/master/kotlin/kotlin/KotlinParser.g4)
- [Kotlin Language Specification](https://kotlinlang.org/spec/kotlin-spec.html)

### 1.2 Scala — Any Method as Infix, Then Regret

**Scala 2:** Any method could be used in infix position: `a contains b` was always valid. This led to widespread abuse — methods never intended as operators got used as infix.

**Scala 3 correction:** Alphanumeric methods in infix position are **deprecated** unless explicitly marked with `infix`. Symbolic operators (`+`, `::`, etc.) remain unrestricted.

**The `infix` modifier:**
```scala
infix def union(other: MultiSet[T]): MultiSet[T]
```
Only methods with exactly one parameter (excluding receiver) can be `infix`.

**Migration pain:** Libraries like ScalaTest (`shouldBe`, `should equal`) and jOOQ had to add `infix` annotations across hundreds of methods. The deprecation warning: "Alphanumeric method equals is not declared infix; it should not be used as infix operator."

**Key lesson:** Making *everything* infix by default is a mistake. Scala spent a major version cycle (3.1 → 3.4) tightening this down. **Opt-in is strictly better than opt-out.** The author of a method should decide whether it should be used as infix — this is exactly the direction MVEL3 should follow.

Sources:
- [Scala 3: Rules for Operators](https://docs.scala-lang.org/scala3/reference/changed-features/operators.html)
- [Scala 3: Infix Operator Notation (Medium)](https://medium.com/scala-3/scala-3-infix-operator-notation-26bd7c13d0a3)
- [ScalaTest infix warning issue](https://github.com/scalatest/scalatest/issues/2036)

### 1.3 Groovy — Convention-Based Operator Overloading

**Mechanism:** Groovy maps operators to method names by convention: `+` → `plus()`, `-` → `minus()`, `[]` → `getAt()`, etc. You can't create new operators — only overload existing ones.

**`@OperatorRename` (Groovy 5.0+):** Maps alternative method names to operator overloading names. E.g., `@OperatorRename(plus='add')` lets a Java class's `add()` method be called with `+`.

**Key lesson:** Groovy's approach is the most conservative — a **fixed set of operators** with a **fixed mapping table**. No grammar ambiguity, no precedence confusion, no new operators. The cost is inflexibility: you can't express `a contains b` in infix form at all.

Sources:
- [Groovy Operators](https://groovy-lang.org/operators.html)
- [Groovy @OperatorRename](https://blog.mrhaki.com/2025/09/groovy-goodness-map-methods-to-operators.html)

### 1.4 Haskell — Backtick Syntax with Fixity Declarations

**Mechanism:** Any binary function can be used infix via backticks: `` a `contains` b ``. Custom symbolic operators (e.g., `<+>`) are natively infix.

**Fixity declarations:** Precedence (0-9) and associativity (`infixl`, `infixr`, `infix`) declared in the same module as the function:
```haskell
infixl 6 `contains`  -- same precedence as +
```
Default: `infixl 9` (tightest left-associative).

**Key lesson:** Haskell's backtick syntax is **unambiguous** because the backticks are syntactic delimiters — the parser always knows when an identifier is being used as an infix operator. No context sensitivity, no semantic feedback needed. This is the gold standard for disambiguation but requires syntactic markers.

**Risk:** Haskell's *symbolic* operators (without backticks) have been criticized as creating "operator soup" that is a barrier to entry. The backtick form doesn't have this problem because the function name is still readable.

Sources:
- [Haskell 98 Report: Declarations](https://www.haskell.org/onlinereport/decls.html)
- [Kowainik: Fix(ity) me](https://kowainik.github.io/posts/fixity)
- [Custom Infix Operators in Haskell](https://bugfactory.io/articles/custom-infix-operators-in-haskell/)

### 1.5 Swift — Precedence Groups (DAG-based)

**Mechanism:** Custom operators use symbolic characters only. Precedence is defined via named groups with `higherThan`/`lowerThan` relationships forming a DAG (not numeric levels).

**SE-0077 (the fix):** Swift originally used numeric precedence (like Haskell). Problem: impossible to insert an operator between two adjacent levels. The fix: partial ordering via named groups. If two operators are in unrelated groups, using them together without parentheses is an error.

**Cross-library conflicts:** If library A and library B define operators in their own groups, relating those groups requires coordination. This is a governance problem, not a technical one.

**Key lesson:** Numeric precedence is **forward-incompatible** — you can't insert levels between existing ones. DAG-based partial ordering is better but introduces potential for unrelated-group errors. For MVEL3's small fixed set of operators, this complexity is likely unnecessary.

Sources:
- [SE-0077: Improved Operator Declarations](https://github.com/swiftlang/swift-evolution/blob/main/proposals/0077-operator-precedence.md)
- [Swift Operators (NSHipster)](https://nshipster.com/swift-operators/)
- [Custom Operators: Use with Caution](https://www.swiftbyrahul.com/posts/CustomOperatorsInSwiftUseWithCaution/)

### 1.6 Rust — No Custom Operators (Deliberate)

**Mechanism:** Only a fixed set of operators can be overloaded via traits (`std::ops::Add`, `Mul`, etc.). No new operators can be defined.

**Design rationale:** "The main problem with custom operators is that the symbols included in the operator identifier does not usually inform the meaning of what the operator does." The RFC for custom operators (#818) was closed — community and language team rejected it.

**Haskell cited as cautionary example:** "Haskell has demonstrated exactly why this kind of feature usually doesn't belong in a language. The idiom of custom operator use in Haskell is a barrier to entry."

**Key lesson:** Rust's deliberate conservatism shows that **not every language needs custom operators**. The alternative — well-named methods — is often clearer. This is worth considering for MVEL3: is `list.contains(x)` actually worse than `list contains x`?

Sources:
- [Rust std::ops](https://doc.rust-lang.org/std/ops/index.html)
- [Custom operators RFC #818](https://github.com/rust-lang/rfcs/issues/818)
- [Rust Forum: Why no custom operators?](https://users.rust-lang.org/t/why-rust-does-not-provide-several-custom-operators/69229)

### 1.7 Raku (Perl 6) — Maximum Extensibility

**Mechanism:** Operators are subroutines with special names. Precedence is specified *relative* to existing operators using traits: `is tighter(&infix:<+>)`, `is equiv(&infix:<*>)`, `is looser(&infix:<+>)`.

**Internal representation:** Precedence levels are stored as strings, not numbers. Each level gets a letter, with `<` and `>` appended to create new levels — so you never "run out" of levels between existing ones.

**Key lesson:** Raku's approach is the most extensible — unlimited new operators with arbitrary relative precedence. But Raku is also one of the least widely adopted languages, partly because of its complexity. Maximum extensibility ≠ maximum usability.

Sources:
- [Raku Operators](https://docs.raku.org/language/operators)
- [Raku Functions (operator definition)](https://docs.raku.org/language/functions)
- [Raku Advent Calendar: Operator Overloading](https://perl6advent.wordpress.com/2009/12/22/day-22-operator-overloading/)

### 1.8 Ceylon — Interface-Based Operator Polymorphism

**Mechanism:** Each operator is defined to act upon a specific interface. `+` works on anything satisfying `Summable`, `<` works on `Comparable`, etc. No new operators can be created — only new types that satisfy the right interfaces.

**Key lesson:** Like Groovy/Rust, this is a **closed operator set**. The operators are syntactic sugar for interface methods, keeping the grammar completely fixed. For MVEL3, this model is relevant because it maps operators to method calls — exactly what the transpiler needs to generate.

Sources:
- [The Ceylon Language Spec](https://web.mit.edu/ceylon_v1.3.3/ceylon-1.3.3/doc/en/spec/html_single/)
- [Ceylon: The Language Module](https://ceylon-lang.org/documentation/1.2/tour/language-module/)

### 1.9 Drools DRL — Hardcoded Infix Keywords

**Mechanism:** `contains`, `not contains`, `matches`, `not matches` are built into the ANTLR grammar as special infix operators within constraint expressions. They are not extensible by users.

**Grammar approach:** The operators are defined as specific alternatives in the constraint expression rule of `DRL.g` (ANTLR3). They only appear inside pattern constraints (`()` or `[]` syntax), not in arbitrary expression positions.

**Key lesson:** Drools took the simplest possible approach — hardcode the operators in the grammar. This works for a fixed set but doesn't scale. It's also tied to a specific expression context (constraints), not general expressions. MVEL3 should avoid this coupling.

Sources:
- [Drools Rule Language Reference](https://kie.apache.org/docs/10.1.x/drools/drools/language-reference/index.html)
- [Drools 8.39 Language Reference](https://docs.drools.org/8.39.0.Final/drools-docs/docs-website/drools/language-reference/index.html)

---

## 2. Grammar Ambiguity Traps

### 2.1 The Core Ambiguity: `a op b`

When an identifier can be both a normal identifier AND an infix operator, the parser faces an inherent ambiguity:

```
a contains b
```

Is this:
- **Infix operator:** `a.contains(b)`
- **Two expressions:** `a` followed by `contains` followed by `b` (three separate statements)
- **Variable declaration:** `a` of type `contains` named `b` (in some languages)

This is the fundamental problem. Every language that allows alphanumeric infix operators must solve it, and **every solution has a cost**.

### 2.2 Solutions and Their Costs

| Approach | Languages | Cost |
|----------|-----------|------|
| Syntactic delimiters (backticks) | Haskell, F# (proposed) | Extra syntax; not "natural" looking |
| Newline sensitivity | Kotlin | Whitespace affects semantics; surprising |
| All-or-nothing (always infix) | Scala 2 | No disambiguation needed but can't turn off |
| Explicit `infix` modifier | Scala 3, Kotlin | Declaration-site only; parser still can't see it |
| Hardcoded in grammar | Drools DRL | Not extensible |
| Semantic predicates | ANTLR4, C++ | Performance cost; phase coupling |
| Post-parse rewriting | (proposed for MVEL3?) | Clean phase separation; more complex pipeline |

### 2.3 The Dangling-Else Equivalent

Consider:
```
a contains b contains c
```

Is this `(a contains b) contains c` or `a contains (b contains c)`? Without declared precedence/associativity, this is ambiguous. With a fixed set of operators with known associativity, this is solvable. With user-defined operators, it requires fixity declarations (Haskell) or errors on ambiguity (Swift).

### 2.4 Precedence Interactions

If `contains` is an infix operator, what is its precedence relative to `+`, `&&`, `==`?

```
a + b contains c && d
```

Could parse as:
- `(a + b) contains (c && d)`
- `((a + b) contains c) && d`
- `a + (b contains (c && d))`

For MVEL3's small set (`contains`, `matches`, `soundslike`, `strsim`), all are comparison-like operations that should sit at the same level as relational operators (level 9 in Java precedence — same as `<`, `>`, `instanceof`).

---

## 3. Type-Directed Parsing and Phase Coupling

### 3.1 The C++ Cautionary Tale

C++ is the canonical example of what happens when parsing depends on semantic information:

- `a < b , c > d()` — is this a template instantiation or two comparisons?
- The parser must consult the symbol table to decide.
- Result: "parsing C++ is literally undecidable" (proven in 2003).
- The "most vexing parse" (`Widget w(Gadget())`) is a declaration/expression ambiguity caused by grammar interaction.

**Key lesson:** Any design that makes the ANTLR4 parser depend on knowing what operators are "imported" couples the parser to the semantic analysis phase. This is the C++ trap.

Sources:
- [DeepSource: Problems & Pains in Parsing](https://deepsource.com/blog/problems-and-pains-in-parsing)
- [Most Vexing Parse (GitHub Gist)](https://gist.github.com/MangaD/2e4f7bcf8fd0929f310c95c254edc9b4)

### 3.2 Standard Phase Separation

Well-designed compilers maintain strict phase separation:

```
Lexing → Parsing → Name Resolution → Type Checking → Code Generation
```

Each phase should depend only on the output of previous phases, not on later ones. When parsing depends on name resolution (which imports are active), you get:

- Circular dependencies between phases
- Parser can't be tested independently
- Grammar specification no longer fully defines the language
- Error messages degrade (parser errors vs. semantic errors become entangled)

### 3.3 MVEL3's Advantage: The Transpiler Architecture

MVEL3 already has a multi-phase pipeline:
```
ANTLR4 Parser → JavaParser AST → MVELToJavaRewriter → Compilation
```

The rewriter phase (`MVELToJavaRewriter`) already performs semantic transformations. **This is exactly where operator rewriting should happen** — not in the grammar.

### 3.4 Context-Aware Scanning (Van Wyk & Schwerdfeger)

Academic work on "context-aware scanning" proposes that import statements can control which keywords are active during scanning. The scanner is subordinated to the parser — the parser tells the scanner what tokens are valid in each context.

This is powerful but requires tight coupling between lexer and parser. In ANTLR4, this would mean using lexer modes or semantic predicates, both of which have performance costs and complexity implications.

Sources:
- [Van Wyk & Schwerdfeger: Context-Aware Scanning (GPCE '07)](https://www-users.cse.umn.edu/~evw/pubs/vanwyk07gpce/vanwyk07gpce.pdf)
- [Principled Stateful Parsing (arXiv)](https://arxiv.org/pdf/1609.05365)

---

## 4. ANTLR4-Specific Concerns

### 4.1 Semantic Predicates — Performance Cost

If the grammar used semantic predicates to check whether an identifier is an imported operator:

```antlr
expression
    : expression {isImportedOperator($ctx)}? identifier expression  #InfixOperatorExpression
    | ...
    ;
```

**Problems:**
- Alternatives with left-hand predicates are **not cached** in ANTLR4's DFA cache, causing significant performance degradation.
- The predicate is evaluated on every parse attempt, not just on the first match.
- The grammar becomes dependent on external state (the import registry), breaking the grammar-as-specification property.

### 4.2 Grammar Import Inheritance

MVEL3's grammar already uses ANTLR4 `import` to inherit from JavaParser.g4. Adding new alternatives to the `expression` rule is straightforward — just add a new alternative in the override. But the alternative must be syntactically distinguishable from existing ones.

### 4.3 The "Always Parse, Rewrite Later" Pattern

The cleanest ANTLR4 approach: parse `a contains b` as three separate expressions (or as an existing rule), then in the visitor/rewriter, detect the infix pattern and transform it. This keeps the grammar context-free and moves all operator logic to the semantic phase.

---

## 5. Transpiler-Specific Concerns

### 5.1 Target Language Constraints

MVEL3 transpiles to Java. Java has no infix operator mechanism beyond the built-in operators. So `a contains b` *must* become a method call in the generated Java:

```java
a.contains(b)           // instance method
Operators.contains(a, b) // static utility
```

The transpiler must know:
- The receiver type (to resolve the method)
- The parameter type (for overload resolution)
- Whether the method exists on the receiver (type checking)

This type information is already needed by `MVELToJavaRewriter` for other transformations (coercion, overload resolution). Adding operator rewriting here is architecturally consistent.

### 5.2 Kotlin's JVM Compilation Model

Kotlin compiles `a op b` (infix) to `a.op(b)` on the JVM — identical to a regular method call. The `infix` keyword has no runtime representation; it's purely a parser/compiler hint. This is exactly what MVEL3 would do.

### 5.3 Method Resolution

When transpiling `a contains b` to `a.contains(b)`, the transpiler needs to verify that `a` has a `contains(T)` method where `T` is compatible with `b`'s type. MVEL3's existing `TypeResolver` and `MethodUtils` already handle this for regular method calls — the same mechanism applies.

---

## 6. Known Pitfalls and "Nooses"

### 6.1 The Hundred-Year Mistake (Lippert)

Eric Lippert's analysis of C's operator precedence mistake shows that bad operator design decisions propagate through decades of language evolution. C's `&` operator precedence mistake (should have been fixed when there were only "several hundred KB" of C code) has propagated into C++, Java, JavaScript, C#, PHP. Key quote: "The best time to make a breaking change that involves updating existing code is now."

**Relevance to MVEL3:** MVEL3 is pre-release (alpha). Now is the time to get precedence, associativity, and scoping right. Any design mistakes will be much harder to fix after adoption.

Source: [Eric Lippert: Hundred Year Mistakes](https://ericlippert.com/2020/02/27/hundred-year-mistakes/)

### 6.2 Irrevocable Design Decisions

Certain choices, once made, cannot be changed without breaking existing code:

| Decision | Why it's permanent |
|----------|-------------------|
| Operator precedence levels | Changing precedence silently changes program semantics |
| Token classification (keyword vs. identifier) | Existing code using the identifier breaks if it becomes a keyword |
| Grammar structure for operator expressions | Changing the parse tree shape breaks all visitors/rewriters |
| Whether operators require imports | Adding mandatory imports breaks existing code that worked without them |
| Whether identifiers can shadow operators | Removing this ability breaks code that uses them as identifiers |

### 6.3 The Scala Lesson: Opt-Out → Opt-In Is Painful

Scala 2 allowed everything as infix. Scala 3 had to deprecate this. The migration required:
- Adding `infix` to hundreds of library methods
- Warning suppression across codebases
- Multi-version compatibility (`Scala 2 compiled code` exempted)
- 4+ version cycle (3.0 → 3.4) to fully enforce

**Lesson:** Start with opt-in. It's trivial to later relax restrictions ("now all methods are infix!"). It's very painful to later add restrictions ("now only marked methods are infix").

### 6.4 The Readability Trap

Custom operators reduce readability for newcomers. The Rust community's rejection of custom operators cited: "Standard operators used in mathematics are so often used that everyone knows their meaning instantly. A function which has its identifier written in English conveys the meaning of what it does much more clearly."

However, **domain-specific operators** like `contains`, `matches`, `soundslike` are well-understood within their domain. These are not arbitrary symbols — they are English words with clear semantics. The readability concern applies primarily to symbolic operators, not named ones.

### 6.5 The Grammar Complexity Trap

Every alternative added to ANTLR4's `expression` rule increases:
- Parse time (more alternatives to try)
- Ambiguity potential (more interactions between alternatives)
- Maintenance burden (more cases in the visitor)

For a fixed set of ~4 operators, this is manageable. For an open-ended extension mechanism, it could grow unbounded.

### 6.6 The "Cannot Remove It" Problem

Once an operator is in the grammar, removing it is a breaking change. If `contains` is a grammar-level keyword:
- Code using `contains` as a variable name breaks (unless the identifier rule still allows it)
- Code using `contains` as an infix operator relies on the grammar rule existing

If instead operators are purely a rewriter concern (post-parse), they can be added/removed without grammar changes. Only the rewriter configuration changes.

---

## 7. Summary of Design Constraints for MVEL3

Based on all research, the key constraints for MVEL3's pluggable infix operators are:

1. **Phase separation:** The ANTLR4 grammar should NOT depend on import state. Parsing must remain context-free.

2. **Opt-in, not opt-out:** Operators should be explicitly imported/activated. Never make everything infix by default (Scala's lesson).

3. **Fixed precedence:** With ~4 operators, all comparison-like, use a single precedence level (relational). No need for user-defined precedence.

4. **Identifier preservation:** `contains`, `matches`, etc. must remain valid as identifiers (method names, variable names) when not imported as operators. The #471 fix already ensures this.

5. **Post-parse rewriting preferred:** Transform in the visitor/rewriter phase, not in the grammar. This keeps the grammar clean and makes operators configurable without grammar changes.

6. **Method call target:** All operators transpile to method calls. The transpiler already has the type resolution infrastructure for this.

7. **Now is the time:** MVEL3 is alpha. Any precedence/scoping decisions should be finalized before adoption. Lippert's lesson applies directly.

8. **Syntactic disambiguation:** If the grammar parses `a contains b` as an infix expression, it needs syntactic (not semantic) cues to distinguish it from three separate tokens. Options: always parse the form (Kotlin-style), use delimiters (Haskell backticks), or handle it in post-parse rewriting.

---

## References

- [SonarSource: Challenges of Parsing Kotlin Part II](https://www.sonarsource.com/blog/the-challenges-of-parsing-kotlin-part-ii-lookahead-and-ambiguity/)
- [Scala 3: Rules for Operators](https://docs.scala-lang.org/scala3/reference/changed-features/operators.html)
- [Groovy Operators](https://groovy-lang.org/operators.html)
- [Haskell 98 Report: Declarations](https://www.haskell.org/onlinereport/decls.html)
- [SE-0077: Improved Operator Declarations (Swift)](https://github.com/swiftlang/swift-evolution/blob/main/proposals/0077-operator-precedence.md)
- [Rust Custom Operators RFC #818](https://github.com/rust-lang/rfcs/issues/818)
- [Raku Operators Documentation](https://docs.raku.org/language/operators)
- [Ceylon Language Module](https://ceylon-lang.org/documentation/1.2/tour/language-module/)
- [Drools Rule Language Reference](https://kie.apache.org/docs/10.1.x/drools/drools/language-reference/index.html)
- [Eric Lippert: Hundred Year Mistakes](https://ericlippert.com/2020/02/27/hundred-year-mistakes/)
- [DeepSource: Problems & Pains in Parsing](https://deepsource.com/blog/problems-and-pains-in-parsing)
- [ANTLR4 Semantic Predicates](https://github.com/antlr/antlr4/blob/dev/doc/predicates.md)
- [Kotlin ANTLR4 Grammar](https://github.com/antlr/grammars-v4/blob/master/kotlin/kotlin/KotlinParser.g4)
- [Kotlin Language Specification](https://kotlinlang.org/spec/kotlin-spec.html)
- [Grimm: Better Extensibility through Modular Syntax (PLDI '06)](https://static.aminer.org/pdf/PDF/000/542/599/better_extensibility_through_modular_syntax.pdf)
- [Van Wyk: Context-Aware Scanning (GPCE '07)](https://www-users.cse.umn.edu/~evw/pubs/vanwyk07gpce/vanwyk07gpce.pdf)
- [Pratt: Top Down Operator Precedence (1973) via Crockford](https://www.crockford.com/javascript/tdop/tdop.html)
- [Nystrom: Pratt Parsers — Expression Parsing Made Easy](https://journal.stuffwithstuff.com/2011/03/19/pratt-parsers-expression-parsing-made-easy/)
- [Palmkvist et al.: Resolvable Ambiguity (arXiv)](https://arxiv.org/html/1911.05672v2)
- [User-Defined Operators Including Name Binding (arXiv)](https://arxiv.org/pdf/1703.10861)
- [Laurent & Mens: Principled Stateful Parsing (arXiv)](https://arxiv.org/pdf/1609.05365)
- [D Language Rationale](https://dlang.org/articles/rationale.html)
- [Kotlin Operator Overloading](https://kotlinlang.org/docs/operator-overloading.html)
- [F# Operator Overloading (Microsoft Learn)](https://learn.microsoft.com/en-us/dotnet/fsharp/language-reference/operator-overloading)
- [Operator Overloading Considered Harmful](https://cafe.elharo.com/programming/operator-overloading-considered-harmful/)
