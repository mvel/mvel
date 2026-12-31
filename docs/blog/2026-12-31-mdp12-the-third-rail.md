---
layout: post
title: "The Third Rail"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, testing, tck, irbuilder]
series: issue-500-mvel-repl
---

# The Third Rail

*Continues from [The Socket in the Shell](2026-12-31-mdp11-the-socket-in-the-shell.md).*

MVEL3 has had two execution modes since the beginning. COMPILED transpiles
an expression to Java source, hands it to javac, and runs the resulting
bytecode. INTERPRETED walks the ANTLR AST directly with
`Mvel3InterpreterVisitor`. Every TCK test runs both ways via
`@EnumSource(ExecutionMode.class)` — one parameterised test method, two
executions, same expected result.

The bytecode backend arrived later. It skips javac entirely: ANTLR →
JavaParser AST → IR → ASM bytecode. Faster compilation, no source
generation. But it had its own test class, `DirectBytecodeTest`, running
52 expression-level tests in `DirectBytecode.Mode.REQUIRE`. Separate
tests, separate coverage, separate maintenance.

The question that had been nagging: why isn't this the third enum value?

## One Enum Value, 2500 Tests

The change is almost comically small. Add `BYTECODE` to the `Mode` enum.
Add it to `ExecutionMode`. Wire `MVELBuilder.compile(Mode.BYTECODE)` to
set `DirectBytecode.Mode.REQUIRE` for that compilation. Every
`@EnumSource(ExecutionMode.class)` test immediately runs three ways.

![Tri-mode TCK architecture](images/tri-mode-tck-architecture.svg)

The first run: 7767 tests. Where COMPILED and INTERPRETED had been
running ~5200 tests between them, BYTECODE added ~2500 more. The
arithmetic is right — roughly half the TCK tests are parameterised, so
a third enum value adds about 50%.

Sixteen assertion failures. All in BYTECODE mode. All `hasMessageContaining`
checks where the bytecode backend throws the right error but with
different message wording than javac. Not missing validation — wrong
phrasing. The fix was mechanical: widen the assertions to accept both
message formats.

After normalising the messages: zero failures. Fifteen errors. Those
fifteen are the actual IrBuilder gaps — constructs it genuinely cannot
compile yet.

## The Lambda Cache Trap

The first attempt looked catastrophic. 733 errors, 84 failures.
Expressions that passed fine in COMPILED mode were crashing. The
pattern: a BYTECODE test compiles an expression via IrBuilder, the
`LambdaRuntime` persists the resulting class file. A subsequent
COMPILED test for the same expression finds the persisted file and
loads it instead of recompiling via javac. But the bytecode was produced
under REQUIRE mode constraints — sometimes subtly wrong, sometimes for
a construct that the BYTECODE path handled differently.

![Lambda cache contamination](images/tri-mode-lambda-contamination.svg)

The fix: reset the lambda cache before each BYTECODE compilation in
`MVELBuilder.compile(Mode)`. Heavy-handed for production use, but
correct for test isolation. The real solution — a scoped cache keyed
to expression and mode — is a future refinement.

`DirectBytecode.setMode()` is a global volatile, not a ThreadLocal.
Sequential JUnit execution hides this, but parallel test runners would
trip over it. Another thing to fix when the bytecode backend graduates
from "prefer" to "default."

## Fifteen Gaps

The fifteen remaining errors are the roadmap for closing IrBuilder's
fallback gaps (#805). They cluster around four construct families:

![IrBuilder gap map](images/tri-mode-irbuilder-gaps.svg)

Enum support is the biggest cluster. Constants with class bodies,
enums with fields and constructors, enum standard methods — these all
need IrBuilder to handle the synthetic `<clinit>` generation that javac
does automatically. Script-local types (inner classes, generic
interfaces) need scope and access tracking. Pattern switch and lambda
argument type inference are the most architecturally interesting gaps.

Each gap closed removes one error from the tri-mode TCK. The test
already exists and asserts the correct result — the only work is making
IrBuilder produce valid bytecode for that construct. No new test
writing, no assertion design, no coverage analysis. The TCK is now
both the specification and the progress tracker.

## Import Enforcement

A smaller fix that landed alongside the tri-mode work:
`MvelFileInterpreter` collects imports from MVEL source files but never
wired them into the `EvalContext`. More importantly, it never checked
them against the `ClassFilter` at construction time. A `.mvel` file
with `import java.lang.Runtime;` would load without complaint, even
when the ClassFilter blocks Runtime.

The fix extracts imports from the ANTLR AST during `parseUnit` and
passes them to the `EvalContext`. When a ClassFilter is present, each
non-wildcard import is resolved at construction time — triggering the
filter before any code runs. Defence in depth: the runtime enforcement
still catches access attempts, but now the import itself fails early.

## What This Opens

The tri-mode TCK changes how bytecode backend work feels. Before, each
IrBuilder improvement required writing new tests in `DirectBytecodeTest`
to prove it worked. Now the tests already exist — 2500 of them — and
each IrBuilder gap closure lights up more green. The gap map is
concrete: seven enums, three script types, four declared types, one
switch. When those fifteen hit zero, the bytecode backend handles
everything the transpiler does. That's when it becomes the default.th
