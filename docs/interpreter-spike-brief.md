# MVEL3 Interpreter Spike — Session Brief

## Goal

Build an interpreted execution mode for MVEL3 that evaluates expressions
directly from the ANTLR parse tree, without transpiling to Java source
or invoking javac. The interpreter is the default execution mode; compiled
(transpiled) execution becomes an optional optimisation for hot paths.

## Motivation

CaseHub is moving toward LLM-led dynamic declaration and execution of
models. LLMs generate candidate expressions, test them, iterate — each
expression evaluated a handful of times. The compilation overhead (parse →
transpile → javac → defineHiddenClass) is wasted for throwaway expressions.
Interpreted mode gives:

- **Instant evaluation** — no javac latency
- **Better error diagnostics** — point directly at the MVEL source, not generated Java
- **Zero Metaspace pressure** — no hidden classes for transient expressions
- **No JDK dependency at runtime** — works on JRE-only deployments
- **Same grammar** — the ANTLR parse tree is shared with the transpiler path

## Architecture

```
MVEL expression string
  → ANTLR4 Parser (Mvel3Parser.g4/Mvel3Lexer.g4)   ← SHARED
  → ANTLR4 Parse Tree
  ├── [INTERPRETED] Mvel3InterpreterVisitor → Object result (direct evaluation)
  └── [COMPILED]    Mvel3ToJavaParserVisitor → JavaParser AST → javac → bytecode
```

The interpreter is a new ANTLR visitor (`Mvel3InterpreterVisitor`) that
walks the parse tree and evaluates directly, returning `Object` values
instead of JavaParser AST nodes. It's a sibling of the existing
`Mvel3ToJavaParserVisitor`, sharing the same grammar and parser.

## Prior Research (from previous session)

### MVEL2's stack executor
- `MVELRuntime.execute()` walks a linked list of `ASTNode` objects
- Each node's `getReducedValueAccelerated()` self-evaluates
- Stack-based reduction via `ExecutionStack` and `MathProcessor`
- **Tightly coupled to MVEL2's custom parser** — `ASTNode` stores `char[]`
  source positions, constructors call back into the parser
- **Reusable concepts** (not direct code): `MathProcessor` type-widening
  arithmetic, `ExecutionStack` reduction pattern, `VariableResolverFactory`
  chain, `Accessor` caching pattern

### Competing interpreters
- JEXL3: pure tree-walking, ~67K ops/s — slow because no accessor caching
- BeanShell, SpEL, OGNL: all interpreted-only, all stuck on Java 1.4-era grammars
- None of them handle modern Java syntax (records, pattern matching, switch
  expressions, text blocks, `var`)
- MVEL3's interpreter would be the only lightweight evaluator with a modern
  Java grammar (JDK 23 + MVEL extensions)

### Key design decision
- **Don't port MVEL2 wholesale** — the `char[]` and parser coupling runs too deep
- **New tree-walking visitor** over ANTLR contexts, informed by MVEL2's patterns
- **Accessor caching** is the performance differentiator — resolve reflective
  property/method paths once, reuse. Without it, you get JEXL-speed (~67K ops/s).
  With it, significantly faster.

## Current Codebase State

- **Branch:** `main`
- **Tests:** 1712 pass, 0 failures, 5 pre-existing errors, 198 skipped
- **ANTLR grammar:** aligned with upstream grammars-v4 HEAD (JDK 23)
- **javaparser-mvel:** rebased to 3.28.2, installed as `3.28.2-mvel3-1-SNAPSHOT`
- **ANTLR→JavaParser mapping:** complete for all JDK 17-23 constructs

### Key files for the interpreter

**Grammar (what the interpreter walks):**
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — overrides
  `expression`, `statement`, `literal`, `block` with MVEL additions
- `src/main/antlr4/org/mvel3/parser/antlr4/JavaParser.g4` — upstream JDK 23 grammar
- Generated context classes are in `Mvel3Parser.*Context` (e.g.,
  `BinaryOperatorExpressionContext`, `PrimaryExpressionContext`,
  `MethodCallExpressionContext`)

**Existing transpiling visitor (reference implementation):**
- `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`
  — ~55 visit methods, converts ANTLR contexts to JavaParser AST nodes
- `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/` — converter
  classes for statements, expressions, types, parameters, switches

**Parser entry point:**
- `src/main/java/org/mvel3/parser/antlr4/Antlr4MvelParser.java`
  — `parseExpressionAsAntlrAST()` returns a raw `ParseTree` without visiting.
  This is the branch point for the interpreter.

**Public API:**
- `src/main/java/org/mvel3/MVEL.java` — `MVEL.map()`, `MVEL.list()`, `MVEL.pojo()`
- `src/main/java/org/mvel3/MVELBuilder.java` — fluent builder
- `src/main/java/org/mvel3/Evaluator.java` — `Evaluator<C,W,O>` interface

## Spike Scope

Start narrow. Prove the concept with:

1. **Arithmetic expressions** — `+`, `-`, `*`, `/`, `%`, parenthesised
2. **Literals** — int, long, float, double, string, boolean, null, BigDecimal, BigInteger
3. **Variable access** — from a `Map<String, Object>` context
4. **Property access** — `person.name`, `person.getAge()`
5. **Method calls** — `person.getName()`, `String.valueOf(x)`
6. **Comparison and logical** — `==`, `!=`, `<`, `>`, `&&`, `||`, `!`
7. **Ternary** — `x > 0 ? "positive" : "negative"`
8. **String concatenation** — `"Hello " + name`

This is maybe 10-15 visit methods in the new visitor. Property access and
method calls are where accessor caching matters for performance.

## Implementation Approach

1. Create `Mvel3InterpreterVisitor extends Mvel3ParserBaseVisitor<Object>`
2. Each visit method evaluates its subtree and returns a result `Object`
3. Variable resolution via a simple `Map<String, Object>` context (expand
   to VariableResolverFactory pattern later)
4. Type coercion for arithmetic (follow MVEL2's `MathProcessor` patterns)
5. Property/method access via reflection (add accessor caching later)
6. Add an `MVEL.eval(String expr, Map<String, Object> vars)` entry point
   that parses and interprets without compilation

## Testing Strategy

Run existing `MVELCompilerTest` test expressions through both paths
(compiled and interpreted) and assert identical results. The compiled
path is the oracle.

## What NOT to do in the spike

- No control flow (if/else, for, while) — add after spike
- No MVEL-specific syntax (modify, with, null-safe, inline cast) — add after spike
- No accessor caching — prove correctness first, then performance
- No compilation fallback or auto-promotion — keep the two modes separate
