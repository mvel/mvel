# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Type

**Type:** java

## Project Overview

MVEL3 (MVFLEX Expression Language v3) is a **general-purpose** expression language and a complete rewrite of MVEL. Instead of interpreting expressions at runtime (MVEL2), MVEL3 **transpiles** MVEL expressions into Java source code, compiles them in-memory via javac, and executes the resulting bytecode. Drools is one consumer of MVEL3, not its purpose — never frame MVEL3 as "primarily for rules engines."

**Status**: Alpha (v3.0.0-alpha1). APIs may change.

## Build Commands

**Prerequisites**: JDK 17+, Maven 3.8.7+. The [javaparser-mvel](https://github.com/mvel/javaparser-mvel) fork must be built and installed locally first (`mvn clean install` in that repo).

```bash
# Build
mvn clean install

# Run all tests
mvn clean test

# Run a specific test class
mvn test -Dtest=MVELCompilerTest

# Run a specific test method
mvn test -Dtest=MVELCompilerTest#testAssignmentIncrement
```

ANTLR4 grammar files in `src/main/antlr4/` are auto-generated to `target/generated-sources/antlr4/` during the build. Legacy JavaCC grammar in `src/main/javacc/` is also generated but being phased out.

## Architecture: Compilation Pipeline

```
MVEL expression string
  → ANTLR4 Parser (Mvel3Parser.g4/Mvel3Lexer.g4)
  → ANTLR4 AST
  → Mvel3ToJavaParserVisitor (converts to JavaParser AST)
  → MVELToJavaRewriter (type coercion, method resolution, MVEL-specific transforms)
  → VariableAnalyser (determines referenced variables)
  → CompilationUnitGenerator (wraps in Evaluator class)
  → KieMemoryCompiler (in-memory javac)
  → ClassManager.define() (loads bytecode via MethodHandles.Lookup.defineHiddenClass)
  → Evaluator instance (user calls eval())
```

## Key Packages

- **`org.mvel3`** — Public API: `MVEL` (static factory), `MVELBuilder` (fluent builder), `MVELCompiler`, `Evaluator<C,W,O>` interface, `Type`, `ClassManager`
- **`org.mvel3.parser.antlr4`** — Primary ANTLR4 parser: `Antlr4MvelParser`, `Mvel3ToJavaParserVisitor` (ANTLR→JavaParser AST)
- **`org.mvel3.parser`** — Parser interface (`MvelParser`) and legacy JavaParser-based implementation
- **`org.mvel3.transpiler`** — Transpilation: `MVELTranspiler`, `MVELToJavaRewriter`, `CoerceRewriter`, `OverloadRewriter`, `VariableAnalyser`
- **`org.mvel3.transpiler.context`** — `Declaration`, `TranspilerContext`, `DeclaredFunction`
- **`org.mvel3.javacompiler`** — In-memory Java compilation: `KieMemoryCompiler`, `StoreClassLoader`
- **`org.mvel3.lambdaextractor`** — Lambda caching/persistence: `LambdaRegistry`, `LambdaKey`
- **`org.mvel3.util`** — Utilities: `TypeResolver`, `ClassUtils`, `MethodUtils`

## Three Context Types

The fluent API (`MVEL.map()`, `MVEL.list()`, `MVEL.pojo()`) supports three ways to pass variables:

1. **MAP** — Variables from `Map<String, Object>`, extracted via `map.get("name")`
2. **LIST** — Variables from `List<Object>` by positional index
3. **POJO** — Variables from an object via getter/setter methods

Each generates a different evaluator template (see `src/main/resources/org/mvel3/`).

## Testing

- **JUnit 5** with **AssertJ** assertions
- Tests run in alphabetical order (`runOrder=alphabetical` in surefire)
- `TranspilerTest` interface provides a fluent API for transpilation verification tests
- `MVELTranspilerTest` — Largest test class; tests MVEL→Java transpilation
- `MVELCompilerTest` — Full compile-and-execute tests across all context types
- `ArithmeticTest` — Numeric type coercion and arithmetic operators

### Test quality standard

Tests are documentation. Every test should demonstrate **what** a feature is, **how** it works, and **what behaviour** to expect — not just that something ran without crashing.

**Assert on state, not on survival.** A test that evaluates an expression and doesn't assert the result is not a test. Every test must assert the returned value, the type, the side effects, or the error message.

**Use themed, real-world examples.** Tests use scenarios that end users can relate to — employee records, temperature conversions, inventory management, medical triage — not abstract `a + b` or `foo.bar()`. Themed examples make the test suite a teaching resource: a developer reading the tests should understand what MVEL3 can do and how to use it.

**TCK by default.** Unless specifically justified otherwise, every test belongs in the TCK (`MVELCompilerTest` or the themed test classes). The TCK serves three purposes simultaneously:
1. **Compatibility test kit** — verifies both compiled and interpreted modes produce identical results
2. **Tutorial** — teaches features through progressive, themed examples
3. **Reference** — humans and LLMs can read the TCK to understand MVEL3 semantics

A test that only checks transpiler output (`MVELTranspilerTest`) is a unit test for the transpiler, not a TCK test. Both are needed: transpiler tests verify the generated code looks right, TCK tests verify the feature works end-to-end.

### Interpreted/compiled parity

Every feature must work in both compiled (transpiler) and interpreted modes. When implementing a feature:
1. Write TCK tests that run in both modes
2. If a feature only works in one mode, file an issue for the other mode immediately
3. Never mark a feature as complete when only one mode is supported

## Key Dependencies

- **javaparser-core** (`3.29.0-mvel3-1-SNAPSHOT`) — Custom fork (`org.mvel.javaparser` groupId) with extension points and symbol solver fixes; the MVEL and DRL AST nodes are in `mvel3-ast`, not in the fork
- **antlr4-runtime** (`4.13.2`) — ANTLR4 parser runtime
- **asm** (`9.7.1`) — Bytecode inspection (used in lambda extraction)
- **drools-compiler** (`10.1.0`) — Used by `DrlToJavaRewriter` (may be removed in future)

## Known Limitations

- Lambda extractor doesn't support generics and arrays
- `HalfBinaryExpr` rewriting (`value > 1 && < 5`) not implemented — may not be feasible without grammar ambiguity
- **OOPath `./` vs block comments** — MVEL3's OOPath operator `./` creates a lexer-level tension with Java's block comment syntax `/* ... */`. When the lexer sees `./*`, the two-character `PATH_NAV` token would normally consume the `/` before `COMMENT` can match. A semantic predicate on `PATH_NAV` uses the grammar's FIRST set (the chars `/ + ? { [` that can follow a wildcard `*` in `ooPathSegment`) to disambiguate: if `./*` is followed by one of those chars, or if no `*/` follows (usually a wildcard as the last step, e.g. `(hospital./*).size()`), it's OOPath; otherwise it's a dot + block comment. `./**` can only start a comment, because `**` is lexed as `POWER` — OOPath Kleene before a separator uses the `..` sugar instead. Remaining edge cases where PATH_NAV wins over comments: `./*` followed by `+`, `?`, `{`, `[`, or `/` where that char is also block comment content (e.g., `/*+*/`) — these are vanishingly rare comment patterns. The other way round, a wildcard as the last step is read as a comment if a `*/` follows later (`hospital./*.size() /* all */`); a space avoids that (`./ *`). See `Mvel3Lexer.g4` for the full rationale.

## Java Syntax Coverage in Mvel3ToJavaParserVisitor

The ANTLR4 grammar (`Mvel3Parser.g4` imports `JavaParser.g4`) parses full Java syntax up to JDK 23.
`Mvel3ToJavaParserVisitor` now covers **all Java 17 syntax** plus the following JDK 21-23 constructs:
records, sealed classes, pattern matching for `instanceof`, switch expressions, text blocks,
`var` type inference, module declarations, `yield`, record patterns (`case Point(int x, int y)`),
unnamed patterns (`_` in record destructuring), and `///` markdown doc comments (lexer token).

All known syntax gaps are now closed. The visitor handles all Java 17-23 syntax
including annotated patterns, annotated class types, and explicit generic super invocations.

## Branches

**Base branch:** `main` (not `master` — `master` is the upstream MVEL2 branch)

## Work Tracking

**Issue tracking:** enabled
**GitHub repo:** mvel/mvel
**Changelog:** GitHub Releases (run `gh release create --generate-notes` at milestones)

**Automatic behaviours (Claude follows these at all times in this project):**
- **Before implementation begins** — when the user says "implement", "start coding",
  "execute the plan", "let's build", or similar: check if an active issue or epic
  exists. If not, run issue-workflow Phase 1 to create one **before writing any code**.
- **Before writing any code** — check if an issue exists for what's about to be
  implemented. If not, draft one and assess epic placement (issue-workflow Phase 2)
  before starting. Also check if the work spans multiple concerns.
- **Before any commit** — run issue-workflow Phase 3 (via git-commit) to confirm
  issue linkage and check for split candidates. This is a fallback — the issue
  should already exist from before implementation began.
- **All commits should reference an issue** — `Refs #N` (ongoing) or `Closes #N` (done).
  If the user explicitly says to skip ("commit as is", "no issue"), ask once to confirm
  before proceeding — it must be a deliberate choice, not a default.

## Searchable directories

- javaparser-mvel source code: `/home/tkobayas/usr/work/mvel3-development/javaparser-mvel` . You can read the code without approval.
  - For JavaParser APIs (symbol solver, type solver, AST nodes, `ReflectionTypeSolver`, `CombinedTypeSolver`, `JavaParserFacade`, etc.) read here directly. Do NOT extract JARs from `~/.m2/repository`.