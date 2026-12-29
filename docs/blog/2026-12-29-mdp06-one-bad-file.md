---
layout: post
title: "One bad file shouldn't ruin the project"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [compiler, error-recovery, diagnostics, maven-plugin]
---

# One bad file shouldn't ruin the project

A typo in `Patient.mvel` was breaking diagnostics in `Ward.mvel` — even though Ward doesn't use Patient. The compiler was treating any error as a reason to give up on everything.

This is the kind of problem that only surfaces in IDE-scale usage. When you're compiling one expression at a time, error handling is straightforward — the expression either works or it doesn't. With project-mode compilation, files depend on each other, and the compiler has to decide what to do when one file in a multi-file project has problems.

## Four failure modes, four fixes

The compiler pipeline has four stages, and each one had its own version of "one error kills everything."

![Error recovery pipeline — each stage now handles errors independently](images/error-recovery-pipeline.svg)

**Discovery stopping early.** `MvelProjectCompiler.compile()` checked for any discovery-phase error (schema parse failures, type collisions) and returned immediately with zero compilation units. A bad schema file would prevent compilation of every `.mvel` file in the project, even ones with no connection to the schema. The fix: filter out the files associated with discovery errors, pass the rest through to the two-pass compiler.

**Lost diagnostics.** `TwoPassCompiler.compile()` collected parse errors and semantic analysis failures in a local list — and then never returned them. The caller got the compilation units but had no idea which files had failed or why. I added a `TwoPassCompiler.Result` record that carries both units and diagnostics, and wired `MvelProjectCompiler` to merge them into `ProjectCompilationResult`.

**Confusing secondary errors.** When a file fails pass1, its types are never registered with `MvelSourceTypeSolver`. Any file that references those types would eventually fail too — but the error message was an opaque resolution failure, not "Patient.mvel had parse errors." I expected to catch this in pass2 as a thrown exception, but the parser doesn't throw on unresolved types. It accepts `Patient patient;` syntactically without resolving the type. Resolution only fails later, in the backend. So instead of catching exceptions in pass2, I scan the resulting ASTs for type references that match failed files and flag them proactively with a `DEPENDS_ON_ERRORED_FILE` diagnostic.

**All-or-nothing javac.** `TranspileBackend` sends all units to `KieMemoryCompiler.compileNoLoad()` as a single batch. One type error — `String x = 42;` — fails the entire batch and returns empty bytecode for every file. The fix: when the batch fails, retry each unit individually. Independent files compile; files with errors get per-file diagnostics mapped back to MVEL source positions.

![Before and after — the compiler now produces partial results instead of failing entirely](images/error-recovery-before-after.svg)

## The fallback report

While I was in the compiler neighbourhood, I picked up #771 — a Maven plugin feature for `prefer` mode. When the bytecode backend falls back to javac for a unit (because it hits an unsupported construct), the plugin now writes a `target/mvel3/fallback.txt` report listing which files fell back and why. For projects working toward `require` mode, this is the progress tracker: run the build, check the report, see what's left to implement in the bytecode backend.

## What this opens up

The compiler now behaves the way an IDE needs it to: edit one file, get diagnostics for that file, and everything else stays green. Incremental compilation (#772) builds directly on this — it needs per-file error isolation as a foundation, since re-compiling a changed file has to leave the unchanged files alone.
