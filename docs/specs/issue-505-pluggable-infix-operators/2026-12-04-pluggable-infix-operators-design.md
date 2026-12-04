# Design: Pluggable Infix Operators

**Issue:** mvel/mvel#505
**Date:** 2026-12-04
**Branch:** `issue-505-pluggable-infix-operators`
**Status:** Design approved, pending implementation planning

---

## Table of Contents

1. [Summary](#1-summary)
2. [Background and Motivation](#2-background-and-motivation)
3. [Research Findings](#3-research-findings)
4. [Architecture Constraints](#4-architecture-constraints)
5. [Design](#5-design)
6. [Grammar Changes](#6-grammar-changes)
7. [AST Nodes](#7-ast-nodes)
8. [Operator SPI](#8-operator-spi)
9. [Transpiler Pipeline](#9-transpiler-pipeline)
10. [Execution Strategies](#10-execution-strategies)
11. [Imperfect Reasoning](#11-imperfect-reasoning)
12. [Builder API](#12-builder-api)
13. [Drools Integration](#13-drools-integration)
14. [Known Limitations and Future Work](#14-known-limitations-and-future-work)
15. [References](#15-references)

---

## 1. Summary

Add support for pluggable infix operators that transpile to method calls. The
system supports:

- **Named infix operators:** `a contains b`, `a strsim(0.8) b`
- **Imperfect (probabilistic) variants:** `a ~contains b`, `a ~==(0.8) b`
- **Parameterized operators:** `a strsim(0.8, "jaro") b`
- **Four execution strategies:** static, reusable instance, per-call instance, externally managed
- **Annotation-based SPI:** operator authors declare parameter mapping via `@Left`, `@Right`, `@Arg`

The grammar is context-free — the parser accepts all infix patterns without
knowing which operators are registered. Validation happens in the semantic
phase (MVELToJavaRewriter), consistent with MVEL3's existing architecture.

---

## 2. Background and Motivation

### 2.1 MVEL2 Legacy

MVEL2 supported infix operators like `list contains x`, `str ~= pattern`,
`a soundslike b`. These were hardcoded in the grammar as keywords. MVEL3
deliberately aligned with Java syntax, dropping these operators. Issue #471
re-enabled these keywords as identifiers (method names, variable names) by
overriding the `identifier` rule in `Mvel3Parser.g4`.

### 2.2 Drools Requirements

MVEL3 is the expression language used by Drools. Drools has specific requirements
that shaped this design:

**Pluggable operators for rule constraints.** Drools DRL supported operators like
`contains`, `matches`, `after`, `before`, `soundslike` as infix operators in
pattern constraints. These were registered via `EvaluatorDefinition` SPI and
looked up during parsing via `setPointFreeOperators(Collection<String>)`.

**Accumulate functions.** Drools accumulate functions (`sum`, `avg`, `count`,
`collectList`) are pluggable functions imported at use-site. The same
pluggability mechanism should work for both infix operators and accumulate
functions.

**Imperfect reasoning (probability).** Drools planned but never completed
support for probabilistic operators using a `~` prefix:
`name ~soundslike[0.8] "Smith"`. The grammar parsed `~soundslike` correctly,
but `Operator.determineOperator("~soundslike")` returned null because no
evaluator was registered. The pipeline was:
- Parser produces `RelationalExprDescr(operator="~soundslike", parameters=["0.8"])`
- `OperatorDescr` stores operator, negated flag, and parameters
- `EvaluatorDefinition.getEvaluator()` receives operatorId and parameterText
- Each evaluator parses its own parameters (e.g., `TimeIntervalParser.parse("3m,5m")`)

The gap was purely downstream registration — the `~` prefix was never handled
after parsing.

**Stateful operators.** Some operators are backed by continuously updated
statistical models (Bayesian networks, similarity indices). These operators are
long-lived, stateful, and provided by external infrastructure (Drools engine).
They cannot be instantiated per-call or cached as static singletons.

**Parameterized operators.** Operators may need configuration arguments beyond
the left and right operands. DRL used square brackets: `after[3m, 5m] $other`.
For MVEL3, parentheses are used instead: `a strsim(0.8) b`.

### 2.3 Existing DRL Expression Support in MVEL3

The MVEL3 codebase has legacy DRL expression support:

- **JavaCC grammar** (`src/main/javacc/mvel.jj`): `PointFreeExpr`,
  `HalfPointFreeExpr`, `TemporalLiteralArguments` rules. Uses
  `isPointFreeOperator()` in LOOKAHEAD — context-sensitive parsing.
- **JavaParser fork**: `PointFreeExpr`, `HalfPointFreeExpr` AST nodes with
  operator name, negation flag, and 4 fixed temporal argument slots.
- **`DrlxParser`**: `@Deprecated(forRemoval = true)`. Calls
  `parser.setPointFreeOperators(operators)` to register operator names.
- **`DrlToJavaRewriter`**: Early-stage prototype with `RuleDeclaration` handling.
- **ANTLR4 grammar**: No infix operator rules. No DRL expression support.

This design replaces the legacy JavaCC `PointFreeExpr` infrastructure with a
clean ANTLR4-based implementation.

---

## 3. Research Findings

### 3.1 How Other Languages Handle Custom Infix Operators

Full research report: `research-prior-art.md` in this spec directory.

**Kotlin** (`infix fun`): Any single-parameter function marked `infix` can be
called as `a foo b`. Grammar accepts all identifiers as infix; the compiler
validates in the type checker. Ambiguity with newlines (`a\nfoo\nb` — three
statements or one infix?) resolved via newline rules. MVEL3 avoids this because
statements require semicolons.

**Scala**: Scala 2 made everything infix — spent 4 version cycles (3.0→3.4)
restricting it via `infix` modifier. Key lesson: **opt-in is strictly better
than opt-out.** Starting strict and relaxing later is painless; the reverse is a
migration nightmare.

**Groovy**: Fixed operator-to-method-name mapping (`+` → `plus()`). Cannot
create new operators. Too inflexible for MVEL3's needs.

**Haskell**: Backtick syntax (`` a `contains` b ``) is unambiguous but requires
syntactic delimiters. Fixity declarations (precedence 0-9, associativity).

**Swift**: DAG-based precedence groups. Overkill for MVEL3's small operator set.

**Rust**: Deliberately no custom operators. Alternative: well-named methods.

**Drools DRL**: Hardcoded infix keywords in ANTLR grammar. Not extensible.

**Manifold** (Java compiler plugin): Fixed symbolic operator overloading via
method name conventions. Binding expressions (`10 kg`) use two-phase precedence
(parse at one level, restructure during type attribution) — the kind of phase
coupling we want to avoid. Does NOT support custom named infix operators.

### 3.2 Grammar Ambiguity Analysis

**Core problem:** `a contains b` — is this an infix expression or three
separate tokens?

**Resolution for MVEL3:** In Java-like syntax with mandatory semicolons, two
consecutive expressions without an operator between them is always a syntax
error. So `a identifier b` can ONLY be parsed as an infix expression — no
disambiguation needed. The grammar is unambiguous for this pattern.

**Mandatory semicolons are essential.** Optional semicolons (Kotlin, Drools
legacy, MVEL2 legacy) introduce ambiguity that blocks language evolution. This
was learned firsthand in Drools and MVEL2 — optional semicolons caused so much
ambiguity they weren't worth it.

### 3.3 Context-Free vs Context-Sensitive Parsing

**The C++ trap:** When parsing depends on semantic information (imports, types),
you get undecidable grammars. C++ can't parse `a < b , c > d()` without knowing
whether `a` is a type name. The parser must consult the symbol table, creating
circular dependencies.

**The principle:** Parsing should be context-free. Semantic analysis (type
checking, operator validation, method resolution) happens after parsing. The
parser produces an AST based on syntactic structure alone.

**How OO languages handle this:** Java's parser is context-free — `a.foo(x)`
always parses the same way regardless of `a`'s type. Whether `a` has a method
`foo` is checked in the type checker. Our infix operators follow the same
principle: the parser always parses `a foo b` as infix; whether `foo` is a valid
operator is checked in the rewriter.

**The existing JavaCC grammar violates this.** `DRL6Expressions.g` line 3717
uses `isPointFreeOperator(getToken(1).image)` in LOOKAHEAD — the parser checks
the operator registry to decide how to parse. This is the context-sensitive
approach we're replacing.

### 3.4 The `~` Prefix — Grammar Safety

Initial concern: `~` is bitwise NOT in Java. `a ~contains b` — does the parser
see `~contains` as "bitwise NOT of identifier" or "imperfect infix prefix"?

**Resolution:** No ambiguity. ANTLR4's left-recursive rule transformation
separates these:
- Unary `~` is a **base alternative** (starts a new expression)
- Infix `~` is a **suffix alternative** (continues after a matched left operand)

After matching `a`, the parser is in the suffix loop looking for binary
continuations. The unary `~` base alternative is not tried in this position.

Verified cases:
- `a ~contains b` → imperfect infix (suffix `~` + identifier + expression)
- `a contains ~b` → crisp infix, right operand is bitwise NOT of `b`
- `a ~contains ~b` → imperfect infix, right operand is bitwise NOT of `b`

### 3.5 MVEL3 Dual-Grammar Architecture

**JavaCC grammar** generates JavaParser AST node classes (the data structures).
**ANTLR4 grammar** does the actual parsing. The `Mvel3ToJavaParserVisitor`
converts ANTLR4 parse trees into JavaParser AST nodes. The `MVELToJavaRewriter`
operates on the JavaParser AST.

The original motivation for ANTLR4: JavaCC couldn't work with LSP easily. This
decision predated LLMs. Whether to revisit is tracked separately (see §14).

For this design: new syntax goes into the ANTLR4 grammar, new AST nodes go into
the JavaParser fork.

---

## 4. Architecture Constraints

1. **Phase separation.** The ANTLR4 grammar must be context-free. No semantic
   predicates, no operator registry lookups during parsing.
2. **Mandatory semicolons.** Statements in blocks require semicolons. This
   eliminates the newline ambiguity that plagues Kotlin's infix parsing.
3. **Opt-in activation.** Operators are explicitly imported/registered. Never
   active by default (Scala's lesson).
4. **Transpiler target is Java.** All operators transpile to method calls. Java
   has no custom infix operators.
5. **Existing infrastructure.** The transpiler already has `MVELToJavaRewriter`,
   `TypeResolver`, `MethodUtils`, `OverloadRewriter`. New operator handling
   integrates with these, not beside them.
6. **Drools compatibility.** The mechanism must support Drools' accumulate
   functions, imperfect reasoning, and externally managed operators.

---

## 5. Design

### 5.1 Syntax

```
// Named infix operators
a contains b                    // crisp, no arguments
a strsim(0.8) b                 // crisp, with threshold argument
a strsim(0.8, "jaro") b        // crisp, with multiple arguments

// Imperfect (probabilistic) variants
a ~contains b                   // imperfect, default
a ~contains(0.8) b              // imperfect, with threshold
a ~strsim(0.8) b                // imperfect strsim

// Imperfect symbolic operators
a ~== b                         // imperfect equality
a ~==(0.8) b                    // imperfect equality with threshold
a ~>(0.5) b                     // imperfect greater-than with confidence
```

### 5.2 Grammar Rule

```
expression identifier arguments? expression
```

One rule. Context-free. The parser produces an `InfixOperatorExpression` AST
node containing left expression, operator name, optional arguments, right
expression, and imperfect flag.

### 5.3 Transpilation

```
// a strsim(0.8, "jaro") b
// Transpiles to (depending on execution strategy):
Strsim.apply(a, b, 0.8, "jaro")                    // static
__op_strsim.eval(a, b)                              // reusable instance (0.8 in constructor)
new Strsim(0.8, "jaro").eval(a, b)                  // per-call instance
operatorRegistry.get("strsim").eval(a, b, 0.8)      // externally managed
```

---

## 6. Grammar Changes

### 6.1 `Mvel3Parser.g4` — Expression Rule Additions

Add at relational precedence level (level 9), after `instanceof`:

```antlr
// Named infix operators (crisp and imperfect)
| expression '~'? identifier ('(' expressionList? ')')? expression  #InfixOperatorExpression

// Imperfect symbolic operators (relational and equality only)
| expression '~' bop = ('==' | '!=' | '<=' | '>=' | '>' | '<')
  ('(' expressionList? ')')? expression                             #ImperfectOperatorExpression
```

The `'~'?` optional prefix in the infix rule is grammatically safe because
ANTLR4's left-recursive transformation places it in the suffix loop, not
competing with unary `~`.

Only relational and equality operators (`==`, `!=`, `<`, `>`, `<=`, `>=`) get
`~` imperfect variants. Arithmetic operators (`+`, `-`, `*`, `/`), bitwise
operators (`&`, `|`, `^`), and logical operators (`&&`, `||`) do not —
probabilistic semantics apply to comparison/predicate operations, not arithmetic.
`instanceof` is excluded because pattern matching is structural, not
probabilistic.

### 6.2 `Mvel3Lexer.g4` — No Changes Required

The `~` token already exists as `TILDE` (inherited from JavaLexer for bitwise
NOT). `CONTAINS`, `MATCHES`, `SOUNDSLIKE`, `STRSIM` are already defined as
dedicated tokens. The `identifier` rule already re-admits them.

### 6.3 Precedence

Infix operators sit at relational precedence (level 9), same as `<`, `>`,
`<=`, `>=`, `instanceof`. This means:

```
a + b contains c && d
// Parses as: ((a + b) contains c) && d
// Because: + (level 11) > contains (level 9) > && (level 4)
```

All named infix operators share the same precedence. Chaining is
left-associative:

```
a contains b matches c
// Parses as: (a contains b) matches c
```

No user-defined precedence mechanism. With a small set of comparison-like
operators, a single precedence level is sufficient. Adding precedence machinery
(Swift DAGs, Haskell fixity) would be over-engineering.

---

## 7. AST Nodes

### 7.1 New Node: `InfixOperatorExpr`

Defined in the javaparser-mvel fork. Fields:

```java
public class InfixOperatorExpr extends Expression {
    private Expression left;
    private Expression right;
    private SimpleName operator;        // "contains", "strsim", "==", etc.
    private NodeList<Expression> arguments;  // optional (0.8, "jaro")
    private boolean imperfect;          // true if ~ prefix present
}
```

### 7.2 Why Not Evolve `PointFreeExpr`

`PointFreeExpr` carries DRL-specific baggage:
- 4 fixed temporal argument slots (`arg1`-`arg4`) instead of generic list
- Tight coupling to `HalfPointFreeExpr` (DRL constraint-specific)
- Negation via `NOT` keyword (different from imperfect `~`)
- No imperfect flag

Clean break is cheaper than evolution. `DrlxParser` is already
`@Deprecated(forRemoval = true)`.

---

## 8. Operator SPI

### 8.1 Annotation-Based Registration

Operators are Java classes/methods annotated with `@InfixOperator` and parameter
role annotations:

```java
// Static method operator
@InfixOperator("contains")
public class ContainsOperator {
    public static boolean contains(@Left Collection<?> collection,
                                   @Right Object element) {
        return collection.contains(element);
    }
}

// Parameterized operator with instance reuse
@InfixOperator("strsim")
public class StrsimOperator {
    private final double threshold;
    private final String algorithm;

    public StrsimOperator(@Arg double threshold,
                          @Arg String algorithm) {
        this.threshold = threshold;
        this.algorithm = algorithm;
    }

    public double eval(@Left String a, @Right String b) {
        return StringSimilarity.compute(a, b, algorithm, threshold);
    }
}
```

### 8.2 Parameter Role Annotations

| Annotation | Meaning | Source |
|------------|---------|--------|
| `@Left` | Left operand of the infix expression | The expression before the operator |
| `@Right` | Right operand of the infix expression | The expression after the operator |
| `@Arg` | Inline argument | The arguments in `(...)` after the operator name |

The transpiler reads these at compile time via reflection on the loaded operator
class (the class is on the classpath, resolved by `TypeResolver`). No
compile-time annotation processor is needed — the transpiler inspects the
class's method signatures and annotations directly, the same way it already
resolves types and methods.

Parameter order in the method signature is flexible for `@Left` and `@Right` —
annotations define the mapping, not position. For `@Arg` parameters, mapping is
**positional (left-to-right)**: the first `@Arg` parameter in the method
signature corresponds to the first inline argument, the second `@Arg` to the
second argument, and so on.

### 8.3 Strategy Detection

The transpiler determines the execution strategy from the operator class
structure:

- **Static:** The class contains a `public static` method annotated with `@Left`
  and `@Right`. No constructor with `@Arg` parameters.
- **Instance (reusable or per-call):** The class has a constructor with `@Arg`
  parameters AND an instance method with `@Left`/`@Right`. The transpiler checks
  whether inline arguments are compile-time constants (reusable) or contain
  variables (per-call).
- **Managed:** The class is annotated with
  `@InfixOperator(lifecycle = Lifecycle.MANAGED)`. No public constructor — the
  instance is provided by the runtime via `OperatorRegistry`.

### 8.4 Imperfect Variants

An operator class can declare an imperfect variant:

```java
@InfixOperator(value = "contains", imperfect = true)
public class FuzzyContainsOperator {
    public static double contains(@Left Collection<?> collection,
                                  @Right Object element,
                                  @Arg double threshold) {
        // Returns probability [0.0, 1.0] instead of boolean
        return FuzzyMatch.contains(collection, element, threshold);
    }
}
```

When the parser encounters `a ~contains(0.8) b`, the rewriter looks up the
imperfect variant of `contains` in the operator registry.

---

## 9. Transpiler Pipeline

### 9.1 Parse Phase (ANTLR4)

```
a strsim(0.8) b
  → InfixOperatorExpression { left=a, op="strsim", args=[0.8], right=b, imperfect=false }
```

No validation. No operator lookup. Pure syntax.

### 9.2 Visit Phase (Mvel3ToJavaParserVisitor)

New visitor method: `visitInfixOperatorExpression`. Converts ANTLR4 context to
`InfixOperatorExpr` JavaParser AST node. Visits left, right, and argument
sub-expressions recursively.

### 9.3 Rewrite Phase (MVELToJavaRewriter)

New case in `rewriteNode()` for `InfixOperatorExpr`:

1. Look up operator name in the operator registry (from `TranspilerContext`)
2. If not found → semantic error: "Unknown operator 'strsim'. Did you register it via MVELBuilder.addOperator()?"
3. If imperfect flag set, look up imperfect variant
4. Read `@Left`, `@Right`, `@Arg` annotations from the operator class
5. Resolve types of left/right operands (existing `TypeResolver` infrastructure)
6. Verify type compatibility with annotated parameter types
7. Generate method call based on execution strategy (§10)
8. Replace `InfixOperatorExpr` with generated `MethodCallExpr` or `ObjectCreationExpr`

### 9.4 Compile Phase (javac)

Standard. The generated Java is a plain method call. javac validates types.

---

## 10. Execution Strategies

The operator implementation declares its execution strategy. The transpiler
generates different Java code accordingly.

### 10.1 Static Method

No state, no configuration. Simplest.

```java
@InfixOperator("contains")
public static boolean contains(@Left Collection<?> c, @Right Object e) { ... }
```

Generated:
```java
ContainsOperator.contains(collection, element);
```

### 10.2 Reusable Instance

Configuration arguments are compile-time constants. Instance is constructed once
and reused across evaluations.

```java
@InfixOperator("strsim")
public class StrsimOperator {
    public StrsimOperator(@Arg double threshold) { ... }
    public double eval(@Left String a, @Right String b) { ... }
}
```

Generated (in evaluator class):
```java
private static final StrsimOperator __op_strsim_0 = new StrsimOperator(0.8);

// In eval method:
__op_strsim_0.eval(a, b);
```

### 10.3 Per-Call Instance

Configuration arguments include variables — can't cache.

```java
// Same class as 10.2, but threshold is a variable:
// a strsim(threshold) b
new StrsimOperator(threshold).eval(a, b);
```

The transpiler detects whether arguments are constants or variables and chooses
between reusable (10.2) and per-call (10.3) automatically.

### 10.4 Externally Managed

Stateful operators with underlying models that are continuously revised. Provided
by the runtime (Drools engine, DI container), not constructed by generated code.

```java
@InfixOperator(value = "strsim", lifecycle = Lifecycle.MANAGED)
public class ManagedStrsimOperator {
    // No public constructor — provided by container
    public double eval(@Left String a, @Right String b, @Arg double threshold) { ... }
}
```

Generated (evaluator receives operator via constructor injection):
```java
public class Evaluator_xxx {
    private final OperatorRegistry __operators;

    public Evaluator_xxx(OperatorRegistry operators) {
        this.__operators = operators;
    }

    public Object eval(Map<String, Object> context) {
        // ...
        return ((ManagedStrsimOperator) __operators.get("strsim")).eval(a, b, 0.8);
    }
}
```

---

## 11. Imperfect Reasoning

### 11.1 The `~` Prefix

The `~` prefix signals "use the imperfect/probabilistic version of this
operator." It applies uniformly across:

- **Named operators:** `a ~contains b`, `a ~strsim(0.8) b`
- **Symbolic operators:** `a ~== b`, `a ~==(0.8) b`, `a ~> b`

### 11.2 Semantic Difference

Crisp operators return deterministic results (boolean for predicates, exact
values for computations). Imperfect operators return probability degrees or
confidence scores, typically `double` in [0.0, 1.0].

The return type is determined by the operator's implementation — the imperfect
variant's method signature. The transpiler resolves this at compile time.

### 11.3 Grammar Safety

The `~` prefix creates no grammar ambiguity. ANTLR4's left-recursive rule
transformation places:
- Unary `~` (bitwise NOT) in **base alternatives** — matches at start of expression
- Infix `~` (imperfect prefix) in **suffix alternatives** — matches after a left operand

These are structurally separated in the transformed rule and never compete.

---

## 12. Builder API

### 12.1 Operator Registration

```java
MVEL.map(String.class)
    .out(boolean.class)
    .addOperator(ContainsOperator.class)
    .addOperator(StrsimOperator.class)
    .addOperator(FuzzyContainsOperator.class)  // imperfect variant
    .compile("list contains item");
```

### 12.2 `CompilerParameters` Extension

`CompilerParameters` (currently an immutable record) needs a new field:

```java
public record CompilerParameters(
    // ... existing fields ...
    Set<Class<?>> operatorClasses        // NEW
) { }
```

### 12.3 `TranspilerContext` Extension

`TranspilerContext` builds an `OperatorRegistry` from the operator classes in
`CompilerParameters`. The registry is available to `MVELToJavaRewriter` during
the rewrite phase.

---

## 13. Drools Integration

### 13.1 Operator Registration at Rule Compilation

Drools registers operators during rule compilation:

```java
MVELBuilder builder = MVEL.pojo(FactType.class)
    .out(boolean.class);

// Register operators from Drools' operator registry
for (EvaluatorDefinition evalDef : droolsOperatorRegistry.getAll()) {
    builder.addOperator(evalDef.getOperatorClass());
}

builder.compile(constraintExpression);
```

### 13.2 Managed Operators

Drools injects managed operators (backed by statistical models) via the
`OperatorRegistry` passed to the evaluator at construction time. The Drools
engine manages the operator lifecycle — creating, updating, and destroying
operator instances as models are trained.

### 13.3 Accumulate Functions

The same SPI works for accumulate functions. An accumulate function is an
operator that processes a collection:

```java
@InfixOperator("sum")
public class SumAccumulate {
    public static double sum(@Left Iterable<? extends Number> items) { ... }
}
```

Usage in MVEL (within Drools context):
```
items sum price
```

The specific accumulate integration requires further design work in the Drools
layer, but the MVEL3 operator SPI provides the foundation.

---

## 14. Known Limitations and Future Work

### 14.1 Negation

DRL supported `not contains` (negation via `NOT` keyword). This design uses `~`
for imperfect mode, not negation. Negation can be expressed as `!(a contains b)`.
If a lightweight negation syntax is needed later, it can be added as a separate
prefix without conflicting with `~`.

### 14.2 HalfPointFreeExpr (DRL Constraints)

DRL pattern constraints used `HalfPointFreeExpr` where the left operand was
implicit (the pattern-bound fact). This is a DRL-specific concept. MVEL3's
general infix operator system always has explicit left and right operands. The
Drools layer can supply the implicit left operand when building the MVEL
expression string.

### 14.3 ANTLR4-Generated AST Nodes

Currently, JavaParser AST node classes are generated from the JavaCC grammar.
The ANTLR4 grammar does the parsing. A potential simplification: generate
JavaParser-compatible AST nodes from the ANTLR4 grammar, eliminating the
dual-grammar architecture. This would be a larger architectural change.
**Tracked separately** — see issue to be filed.

### 14.4 Operator Precedence

All named infix operators share relational precedence (level 9). If future
operators need different precedence levels, the grammar can be extended with
additional alternatives at different levels. This is a grammar change, not an
SPI change — the annotation-based SPI is precedence-agnostic.

### 14.5 The `~` Character

`~` was chosen for continuity with Drools' planned imperfect reasoning syntax.
If a different character proves better (after implementation experience), the
grammar change is localized to two alternatives in the expression rule. The SPI
and rewriter are prefix-character-agnostic.

---

## 15. References

### Research and Prior Art

- [SonarSource: Challenges of Parsing Kotlin Part II](https://www.sonarsource.com/blog/the-challenges-of-parsing-kotlin-part-ii-lookahead-and-ambiguity/)
- [Scala 3: Rules for Operators](https://docs.scala-lang.org/scala3/reference/changed-features/operators.html)
- [Groovy Operators](https://groovy-lang.org/operators.html)
- [Haskell 98 Report: Declarations](https://www.haskell.org/onlinereport/decls.html)
- [SE-0077: Improved Operator Declarations (Swift)](https://github.com/swiftlang/swift-evolution/blob/main/proposals/0077-operator-precedence.md)
- [Rust Custom Operators RFC #818](https://github.com/rust-lang/rfcs/issues/818)
- [Eric Lippert: Hundred Year Mistakes](https://ericlippert.com/2020/02/27/hundred-year-mistakes/)
- [DeepSource: Problems & Pains in Parsing](https://deepsource.com/blog/problems-and-pains-in-parsing)
- [Van Wyk & Schwerdfeger: Context-Aware Scanning (GPCE '07)](https://www-users.cse.umn.edu/~evw/pubs/vanwyk07gpce/vanwyk07gpce.pdf)
- Manifold Java Project — operator overloading and binding expressions
- Drools DRL `DRL6Expressions.g` — `PointFreeExpr`, `squareArguments`, `EvaluatorDefinition`
- Raku operator definition and precedence system

### MVEL3 Source Files

- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — current grammar (expression rule, identifier override)
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — MVEL keyword tokens (CONTAINS, MATCHES, etc.)
- `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — ANTLR4→JavaParser visitor
- `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/BinaryOperatorExpressionConverter.java` — existing binary operator handling
- `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PowerExpressionConverter.java` — precedent: infix→method call (`**` → `Math.pow()`)
- `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — semantic rewriting (1809 lines)
- `src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — type-dependent operator overloading
- `src/main/java/org/mvel3/transpiler/context/TranspilerContext.java` — transpilation state
- `src/main/java/org/mvel3/MVELBuilder.java` — fluent builder API
- `src/main/java/org/mvel3/CompilerParameters.java` — immutable compilation parameters
- `src/main/java/org/mvel3/parser/DrlxParser.java` — legacy DRL parser (`@Deprecated(forRemoval = true)`)
- `src/main/javacc/mvel.jj` — JavaCC grammar (generates AST nodes; `PointFreeExpr` at line 6304)

### Decisions

- `decisions.md` — 9 design decisions with rationale, alternatives, and trade-offs

### Related Issues

- mvel/mvel#471 — Grammar fix for reserved method names (prerequisite: `identifier` rule override)
- mvel/mvel#506 — With statement dotted expressions
- mvel/mvel#507 — ANTLR4-generated AST nodes investigation
