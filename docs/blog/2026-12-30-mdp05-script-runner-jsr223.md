---
layout: post
title: "Running MVEL3 from the command line"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, jsr-223, scripting, runner]
---

# Running MVEL3 from the command line

MVEL3 has had a full compilation pipeline for a while — parse, transpile or emit bytecode, execute — but it was locked behind `MvelProjectCompiler`, which expects project structure. Source roots, classpath, output directories. No way to hand it a single `.mvel` file and say "run this."

That's what `mvel3-runner` fixes. A new module with two entry points: a JSR-223 `ScriptEngine` for JVM ecosystem integration, and a CLI `main()` for standalone script execution.

## Two eval paths

The interesting design choice was how `eval(String)` and `eval(Reader)` should differ. A JSR-223 `ScriptEngine` needs to handle both simple expressions (`1 + 2`) and full `.mvel` files with class declarations. These are fundamentally different compilation paths.

![eval() routing decision](images/eval-routing-decision.svg)

For expressions and statement blocks, the MVEL expression API (`MVEL.map().out(Object.class).expression(...)`) compiles and executes in one step. Bindings from the `ScriptContext` become variable declarations on the builder — the type of each variable is inferred from the runtime value. A semicolon in the input flips from `.expression()` to `.block()`, which handles multi-statement scripts that return the last value.

For file content — anything with a `class`, `enum`, `record`, or `interface` declaration — the full compilation pipeline runs: `MvelProjectCompiler` → `BytecodeBackend` → `ClassManager.defineNamedClasses()` → reflective `main(String[])` invocation. The script is written to a temp directory, compiled as a single-file project, and cleaned up after execution.

## The script wrapping trick

`MvelRunner` handles bare statements — a `.mvel` file that's just top-level code without a class wrapper. It detects whether the file content contains a class declaration (regex heuristic: `\b(class|enum|record|interface)\s+\w+`) and wraps bare statements in a generated class with `public static void main(String[] args)`. The class name comes from the filename: `hello.mvel` → class `Hello`.

This means you can write:

```mvel
System.out.println("Hello from MVEL3!");
```

and run it directly. The runner synthesises the class structure the compilation pipeline expects.

## The cross-classloader surprise

The first end-to-end test hit an `IllegalAccessException`: the compiled classes, loaded via `ClassManager.defineNamedClasses()`, live in a `ByteArrayClassLoader` that the runner's own classloader can't reflect into. The fix is `setAccessible(true)` on the `main` method before invoking it. Not elegant, but correct — these are freshly compiled classes in a child classloader, not a security boundary.

![mvel3-runner module architecture](images/runner-module-architecture.svg)

## What this opens up

The runner is the foundation for #804 (JBang interactive shell) and eventually JBang native `.mvel` support. With JSR-223 registration, any JVM tool that supports script engines can now execute MVEL3 — build tools, testing frameworks, embedded scripting. The JAR is executable (`java -jar mvel3-runner.jar script.mvel`), so there's zero ceremony between writing a `.mvel` file and running it.

The expression eval path also makes MVEL3 usable as a drop-in scripting engine for applications that need runtime-evaluated expressions with variable bindings — the classic JSR-223 use case.
