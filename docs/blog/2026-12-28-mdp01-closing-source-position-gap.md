---
layout: post
title: "Closing the Source-Position Gap"
date: 2026-12-28
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [compiler, diagnostics, source-maps, antlr, javac]
---

# Closing the Source-Position Gap

MVEL3's compilation pipeline — MVEL expression → ANTLR parse → JavaParser AST → Java source → javac → bytecode — creates a translation distance problem. When javac rejects the generated Java, the error it reports is in Java coordinates: a file the user never wrote, at a line number that means nothing to them. Two changes today close this gap from both ends.

![Source position flow — before and after](images/2026-12-28-source-position-flow.svg)

## TokenRange on outer AST nodes

The ANTLR-to-JavaParser visitor (`Mvel3ToJavaParserVisitor`) was already setting `TokenRange` on inner nodes — expressions, statements, method calls. But the structural wrappers that contain those nodes — `CompilationUnit`, `ClassOrInterfaceDeclaration`, `MethodDeclaration` — had no source position at all.

The `PositionTrackingPrinter` from #619 compensates for missing ranges by falling back to output-line-number heuristics, which works when the generated Java mirrors the MVEL structure line-for-line. It breaks when rewriters insert coercion wrappers, trait proxy calls, or other transformations that shift lines. With outer nodes missing ranges, the printer has no anchor for the structural scaffolding — it guesses, and the guesses drift.

The fix is four `setTokenRange` calls in the converters, plus one in each of the generic-method and generic-constructor paths that need to override with the broader context (the generic declaration spans more than the inner method/constructor it wraps). `FieldDeclaration`, `ConstructorDeclaration`, interfaces, enums, records, and annotations already had ranges — the gap was specifically in the class declaration and method declaration paths.

## Mapping javac diagnostics to MVEL positions

The other end of the pipeline — `KieMemoryCompiler` → `TranspileBackend` — was discarding structured diagnostic information. When javac reported errors, `KieMemoryCompilerException` serialised the `CompilationProblem[]` array into a flat string with `Arrays.toString()`, and `TranspileBackend` caught the exception and created a single generic `MvelDiagnostic` with error code `JAVAC_ERROR`. Individual file positions, error messages, and severity levels were all lost.

The fix enriches `KieMemoryCompilerException` with the original `CompilationProblem[]` array — backward-compatible, since existing constructors initialise to an empty array. `TranspileBackend` now catches `KieMemoryCompilerException` specifically, iterates over individual problems, looks up the `SourcePositionMap` by matching the problem's Java filename to the FQN key, and calls `mapJavaLineToMvel()` to translate each Java line number back to its MVEL origin.

The result: instead of "Java compilation failed: [TypeMismatch.java (6:16) : incompatible types...]", the user sees individual diagnostics pointing at their `.mvel` file with the MVEL line number.

## The two changes are complementary

The token range work ensures the `SourcePositionMap` has accurate data to map from — the printer knows which MVEL line produced each Java line because every outer node now carries its source position. The diagnostic mapping ensures that data actually reaches the user when javac fails.

The column number still passes through unmapped — `SourcePositionMap` only tracks line mappings — so column positions may be inaccurate when the transpiler inserts or removes text on a line. Fixing that would require character-level position tracking through every rewriter, which is a different kind of problem. For now, line-level accuracy is the right trade-off: the user lands on the right line and can see what's wrong from there.
