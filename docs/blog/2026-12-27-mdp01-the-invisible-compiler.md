---
layout: post
title: "The Invisible Compiler"
date: 2026-12-27
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, compiler, smap, debugger, stack-trace, dx]
series: issue-619-mvel-file-support
---

# The Invisible Compiler

Continues [When the Compiler Compiles](2026-12-26-mdp14-when-the-compiler-compiles.md).

The last entry ended with "the remaining work is about developer experience." That work is done. The MVEL file-mode compiler is now invisible — errors reference `.mvel` files, debuggers step through `.mvel` source, and stack traces show `.mvel` line numbers. The generated Java is an implementation detail nobody should ever see.

## The Line Mapping Problem

A transpiler creates a gap between what the developer writes and what executes. When javac reports an error on line 6 of `Calculator.java`, the developer doesn't have a `Calculator.java` — they have a `Calculator.mvel`. Line 6 in the generated Java might correspond to line 5 in the MVEL source, depending on how the pretty printer handled whitespace and imports.

Bridging this gap requires tracking which MVEL source line produced each Java output line during printing. The printer visits AST nodes depth-first, calling `println()` after each line of output. Each AST node carries the MVEL source position from the ANTLR parser. The tracking printer intercepts `println()` and records which MVEL line was active for each Java output line.

![DX layer: source position tracking, SMAP injection, stack trace sanitisation](images/619-dx-layer-smap.svg)

One complication: the ANTLR parser doesn't set source positions on all nodes. `CompilationUnit`, `ClassOrInterfaceDeclaration`, and `MethodDeclaration` all have empty ranges — only inner nodes like statements and expressions carry positions. The fix: when a declaration has no range, walk its descendants to find the first child with one. If no descendant has a range either, fall back to the output line number. For simple MVEL files — which are structurally identical to Java — the output line and the input line are the same.

## JSR-45: The Spec That Time Forgot

JSR-45 — Debugging Support for Other Languages — was designed in 2001 for JSP. It defines SMAP (Source Map), a text format embedded in bytecode via the `SourceDebugExtension` class attribute. When a debugger hits a breakpoint, the JVM checks for an SMAP and translates the bytecode line number back to the original source file and line.

The format is terse:

```
SMAP
Calculator.java
MVEL
*S MVEL
*F
1 Calculator.mvel
*L
1#1:1
3#1,2:3
5#1:5
*E
```

The `*L` section maps input (MVEL) lines to output (Java) lines. Consecutive Java lines from the same MVEL line collapse into ranges — `3#1,2:3` means "MVEL line 3, file ID 1, produces 2 Java lines starting at line 3." The `SmapGenerator` builds this from the `SourcePositionMap`, collapsing runs and skipping unmapped lines.

Injecting the SMAP into bytecode is straightforward with ASM. `ClassVisitor.visitSource()` accepts a `debug` parameter — that's the SMAP string. The JVM stores it as the `SourceDebugExtension` attribute. No custom ASM attributes needed.

## Stack Traces at Runtime

SMAP handles debuggers. Stack traces are a different problem — they're produced by the JVM at throw time, not read by the debugger. When a `.mvel` class throws an exception, the stack trace says `Calculator.java:6`. The developer needs to see `Calculator.mvel:5`.

`MvelStackTraceUtils.sanitize()` walks every frame, checks if the class has a `SourcePositionMap`, and rewrites matching frames. It recurses into `getCause()` and `getSuppressed()` — try-with-resources in generated Java produces suppressed exceptions whose frames need the same treatment.

The source maps live in the `TranspileBackend.Result` alongside the bytecode. The caller decides when to register them — the `ClassManager` doesn't hold them because that would create a circular dependency between `mvel3-core` and `mvel3-compiler`.

## The Split Package Trade-off

JavaParser's `SourcePrinter` has package-private constructors. To inject a tracking printer into `MVELPrintVisitor`, I needed either reflection or same-package access. I chose the latter: `TrackingSourcePrinter` lives in `com.github.javaparser.printer` inside the `mvel3-compiler` module. On the classpath this works — the classloader merges the packages. On the module path it would break.

Since `javaparser-mvel` is a controlled fork, the right long-term fix is adding a `protected` constructor to `SourcePrinter` in the fork. The split package is a pragmatic interim choice, not a permanent fixture.

## What's Ahead

Five issues filed for the remaining stages of file-mode support. The immediate ones are small: wire companion class linking (#730), set ANTLR ranges on outer nodes (#733), map individual javac diagnostics (#734). The larger ones — a file-mode interpreter (#735), a Maven plugin (#736), and an LSP server (#737) — build on what's here but are each distinct projects.

The compilation pipeline from #619 is complete. Nine commits on the branch, 85 tests, all five batches landed. The compiler works. And if I've done the DX layer right, nobody will notice it's there.
