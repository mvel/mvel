# MVEL3 REPL — Design Spec

**Issue:** mvel/mvel#500
**Date:** 2026-12-30
**Scale:** L/High (Phase 1: M/High)

## Overview

An interactive REPL for MVEL3 with JShell-style snippet accumulation, dependency tracking with impact preview, and a session engine designed for pluggable views. Phase 1 delivers the core engine and JLine view. Phase 2 adds Tamboui TUI.

## Foundational Principle

**`.mvel` files are compilation units. The REPL is a separate mode.**

A `.mvel` file follows Java file conventions: package declaration, imports, type declarations. Everything inside a class. No top-level statements. No ambiguity.

The REPL is interactive mode: top-level expressions, statements, variable declarations, method definitions, class definitions — all at the top level, accumulating in a session. This is JShell's model with improvements: impact preview on removal/redefinition, and a Tamboui TUI option.

These are different contexts with deliberately different rules — not a heuristic, but by design.

## Architecture

```
┌───────────────────────────────────────────────┐
│              ReplSession (core)               │
│  ┌──────────────┐  ┌───────────────────────┐  │
│  │ SnippetStore  │  │   DependencyGraph     │  │
│  └──────────────┘  └───────────────────────┘  │
│  ┌──────────────┐  ┌───────────────────────┐  │
│  │  EvalContext  │  │   ImportRegistry      │  │
│  └──────────────┘  └───────────────────────┘  │
│                                               │
│  submit(String) → SnippetResult               │
│  remove(SnippetId) → ImpactReport             │
│  redefine(String) → ImpactReport              │
│  variables() → Map<String, Variable>          │
│  snippets() → List<Snippet>                   │
│  imports() → Set<String>                      │
│  dependentsOf(SnippetId) → Set<Snippet>       │
│  reset()                                      │
└──────────────────┬────────────┬───────────────┘
                   │            │
           ┌───────┘            └────────┐
           ▼                             ▼
    ┌──────────────┐            ┌────────────────┐
    │  JLine View  │            │  Tamboui View  │
    │ (Phase 1)    │            │  (Phase 2)     │
    └──────────────┘            └────────────────┘
```

All state lives in `ReplSession`. Views call the same API. A third view (IDE panel, web UI) is trivial later.

## Module Location

The REPL lives in `mvel3-runner`. The runner already has the CLI entry point (`MvelRunner`) and JSR-223 engine (`MvelScriptEngine`). The REPL is another mode of running MVEL. jline3 and Tamboui dependencies stay in the runner module — `mvel3-core` consumers are unaffected.

## Session Engine

### Snippet Types

The REPL accepts six snippet types as individual inputs:

| Type | Example | Identity |
|------|---------|----------|
| Expression | `1 + 2`, `p.x` | Auto-ID (`$1`, `$2`) |
| Variable declaration | `var x = 10`, `Point p = new Point()` | Name (`x`, `p`) |
| Import | `import java.util.List` | Full import string |
| Class/record/enum | `class Point { int x; int y; }` | Type name (`Point`) |
| Method | `int add(int a, int b) { return a + b; }` | Method name (`add`) |
| Statement | `System.out.println("hello")` | Auto-ID |

Named snippets are addressed by name. Anonymous expressions/statements get auto-IDs for referencing past results.

### SnippetStore

Ordered list of all snippets in the session. Each snippet has:

```java
record Snippet(
    SnippetId id,           // name or auto-ID
    SnippetKind kind,       // EXPRESSION, VARIABLE, IMPORT, TYPE, METHOD, STATEMENT
    String source,          // original input text
    SnippetStatus status,   // VALID, INVALIDATED
    Object value,           // last evaluated result (for expressions/variables)
    Class<?> type           // result type
) {}
```

### DependencyGraph

Tracks which snippets reference which other snippets. Built during evaluation by observing name resolution against the session context.

Operations:
- `dependentsOf(SnippetId)` → all snippets that reference this one (transitive)
- `dependenciesOf(SnippetId)` → all snippets this one references
- `impactOf(SnippetId)` → `ImpactReport` listing everything that would be invalidated

```java
record ImpactReport(
    Snippet target,
    List<Snippet> invalidated,  // direct + transitive dependents
    List<Snippet> unaffected    // rest of session
) {}
```

### Impact Preview

Both removal and redefinition trigger impact preview before acting:

**Removal:** "Removing `Point` will invalidate `p` (variable), `distanceTo` (method). Proceed?"

**Redefinition:** "Redefining `Point` — 2 variables hold old-Point instances, `distanceTo` references Point. Proceed?"

After confirmation:
- Removal: snippet removed, dependents marked INVALIDATED
- Redefinition: old snippet replaced, dependents marked INVALIDATED (they can be re-evaluated individually or via `:refresh`)

### EvalContext Integration

`ReplSession` maintains a persistent root `EvalContext` that accumulates state across inputs:

- **Variables** — `declareVariable()` / `setVariable()` on the persistent context
- **Imports** — mutable `ImportRegistry` feeds into context reconstruction
- **Classes** — `declareClass(InterpretedClass)` on the persistent context
- **Methods** — stored as entries in the snippet store; the interpreter resolves method calls against the session's method registry

Each snippet evaluation:
1. Parse input via `replSnippet` grammar rule
2. Classify snippet kind
3. Evaluate against the persistent `EvalContext`
4. Update `SnippetStore` and `DependencyGraph`
5. Return `SnippetResult`

### Scope and Packages

The REPL session is a single flat namespace. No package declarations. All types, methods, and variables share one scope. Packages are a file-mode concept.

## Grammar

New `replSnippet` rule in `Mvel3Parser.g4`:

```antlr
replSnippet
    : importDeclaration EOF
    | methodDeclaration EOF
    | blockStatement+ EOF
    | mvelExpression SEMI? EOF
    ;
```

`mvelStart` stays unchanged — file mode and expression evaluation are unaffected. New parser entry point: `Antlr4MvelParser.parseReplSnippet(String)`.

The interpreter gets a corresponding `visitReplSnippet` in `Mvel3InterpreterVisitor` that delegates to the appropriate handler based on which alternative matched.

## JLine View (Phase 1)

### Readline

jline3 `LineReader` with:
- Multi-line input detection (open braces/parens)
- History with persistence across sessions (`~/.mvel3/history`)
- Tab completion for: keywords, variable names, type names, method names, import packages

### Commands

| Command | Action |
|---------|--------|
| `:vars` | List all variables with types and values |
| `:methods` | List all defined methods |
| `:types` | List all defined types |
| `:imports` | List all imports |
| `:snippets` | List all snippets with IDs and status |
| `:remove <name>` | Show impact, confirm, remove snippet |
| `:deps <name>` | Show dependency tree for a snippet |
| `:load <file>` | Load and execute a `.mvel` file or seed context from JSON |
| `:reset` | Clear all session state |
| `:refresh` | Re-evaluate all INVALIDATED snippets |
| `:help` | Show available commands |
| `:exit` | Exit the REPL |

### Error Display

Parse errors and runtime errors display with source position:

```
> var x = 1 / 0
Error at 1:12: ArithmeticException: / by zero
    var x = 1 / 0
               ^
```

Uses `InterpreterException` line/column for positioning.

### Result Display

Every expression prints its value and type:

```
> 1 + 2
$1: int = 3

> new Point(10, 20)
$2: Point = Point{x=10, y=20}

> "hello".toUpperCase()
$3: String = "HELLO"
```

Auto-IDs (`$1`, `$2`) are referenceable in subsequent expressions.

## File Execution

`:load <file.mvel>` for `.mvel` files delegates to `MvelRunner.run()` (compilation unit mode). Results and types defined in the file become available in the session context.

`:load vars.json` seeds variables into the `EvalContext` from a JSON file.

## Tamboui View (Phase 2)

Full-screen TUI with split panels. Same `ReplSession` API — different presentation.

Panels:
- **Input** — expression input with syntax highlighting
- **Output** — evaluation results with history
- **Variables** — live view of `variables()`, updates on each evaluation
- **Snippets** — list with status (VALID/INVALIDATED), selectable for `:remove`/`:deps`
- **Impact** — when removing/redefining, shows dependency tree visually

Interactive selection: highlight a snippet, see its dependents highlighted in real-time before confirming removal.

## Phasing

**Phase 1 (this issue):**
- `ReplSession` core: `SnippetStore`, `DependencyGraph`, `EvalContext`, `ImportRegistry`
- `replSnippet` grammar rule and interpreter support
- JLine view with all commands, text-based impact preview
- File execution via `MvelRunner`
- Tab completion, history, error display

**Phase 2:**
- Tamboui TUI view over the same engine
- Visual dependency tree, interactive snippet selection
- Syntax highlighting in input panel

**Phase 3+ (from #500 issue):**
- LLM pair mode — suggestions stream into side panel
- LLM agent mode — natural language drives MVEL generation
- These are additional views over `ReplSession`

## References

- `mvel3-core/.../interpreter/EvalContext.java` — persistent context foundation
- `mvel3-core/.../interpreter/Mvel3InterpreterVisitor.java:118` — `evaluate(ParseTree, EvalContext)` entry point
- `mvel3-core/.../parser/antlr4/Antlr4MvelParser.java:95` — `parseExpressionAsAntlrAST` parser entry
- `mvel3-core/.../parser/antlr4/Mvel3Parser.g4` — `mvelStart` rule (stays unchanged)
- `mvel3-runner/.../runner/MvelRunner.java` (on main) — CLI runner for file execution
- Issue #804 — JShell differentiators (expression-oriented, dual mode, shadow semantics)
- Issue #500 — full REPL vision (5 phases)
- `.notes/specs/issue-500-mvel-repl/decisions.md` — 10 design decisions
