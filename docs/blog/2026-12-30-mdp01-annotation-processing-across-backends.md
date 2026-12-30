---
layout: post
title: "Making Java Annotation Processors Work on .mvel Files"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [compiler, annotation-processing, incremental-compilation, javac]
series: issue-786-annotation-processing
---

# Making Java Annotation Processors Work on .mvel Files

MVEL3 has three compiler backends: TranspileBackend (generates Java, feeds it to javac), BytecodeBackend (goes straight from the JavaParser AST through IR to ASM bytecode), and an interpreter. Standard Java annotation processors — CDI bean discovery, MapStruct mapper generation, Dagger dependency injection — expect to run inside javac. The BytecodeBackend never touches javac. So where does APT go?

The obvious answer — "just enable APT in javac" — works for TranspileBackend but leaves BytecodeBackend out in the cold. If annotation processing is a backend concern, it only works for one of three backends. That's not acceptable when MVEL3's promise is "it's all Java."

## What Every JVM Language Gets Wrong (And Right)

I looked at how Kotlin, Scala, Groovy, and Ceylon handle this. The pattern is stark:

![JVM language APT comparison](images/apt-pipeline-phase.svg)

Kotlin's kapt generates lightweight Java stubs — class and method signatures with empty bodies — feeds them to javac with `-proc:only`, captures whatever the processors generate, then compiles everything with kotlinc. It works. Every standard Java processor runs unmodified. But stub generation is slow — 25–30% of Kotlin build time — and the reason KSP exists.

Kotlin KSP replaced kapt with a Kotlin-native processing API. Faster, cleaner, supports incremental processing natively. But every processor has to be rewritten. The ecosystem took years to migrate. Scala gave up entirely — no Java APT support at all. Groovy supports it optionally through Gradle stub generation. Ceylon only does post-compile processing on `.class` files.

The pattern: **the only way to run existing Java processors unmodified is to give javac something to process.** Every alternative either breaks compatibility or requires processor authors to rewrite to a new API.

## MVEL3's Advantage: No Stubs Needed

MVEL3 is in a fundamentally better position than Kotlin was. Kotlin had to *generate* stubs — fake Java source files with the right shape but empty bodies. MVEL3 already *produces complete Java source* as part of its normal transpilation pipeline. The kapt tax of stub generation doesn't apply.

![kapt vs MVEL3 comparison](images/apt-kapt-comparison.svg)

This means APT can be a pipeline phase — not a backend concern, but a stage that runs between the front-end (TwoPassCompiler) and whichever backend the user selected. The phase prints the already-resolved JavaParser ASTs to Java source, runs `javac -proc:only`, captures generated files, parses them back into JavaParser ASTs, and merges them into the compilation unit set. The backend never knows APT happened.

For BytecodeBackend, this does mean rendering Java source even though it normally bypasses javac. But the render is cheap (`PrintUtil.printNode()` already exists) and only happens when processors are configured. Projects without APT pay zero cost.

## The Incremental Problem

Annotation processors fall into two categories. *Isolating* processors (Dagger, AutoValue) produce output that depends on a single annotated type. *Aggregating* processors (CDI, MapStruct component models) scan all annotated types to produce their output. If you change one file and only re-run the processor on that file, an aggregating processor produces wrong output — it's missing the other annotated types.

![Incremental APT flow](images/apt-incremental-flow.svg)

I went with coarse invalidation: if any file changes and APT is configured, mark all previous APT outputs as stale and re-run processors on all files. This is what Kotlin kapt uses. It's correct for both processor types. Fine-grained tracking — classifying each processor as isolating or aggregating, like Gradle does — is an optimisation for a problem that doesn't exist yet at MVEL3's scale.

The tricky part was that the incremental compiler only produces compilation units for dirty files. But APT needs all files for aggregating processors. The solution: when APT is configured and files are dirty, run a second full TwoPassCompiler pass to produce a complete unit set for the APT phase. The backend still only gets the incremental result plus whatever APT generated.

## What Doesn't Work: Lombok

Lombok is the exception. It doesn't use `Filer` to generate source files like a standard processor. Instead it modifies javac's internal AST during compilation — a technique that bypasses every standard API. With `-proc:only`, Lombok's modifications execute but are discarded (no compilation happens, so the modified AST is thrown away). With BytecodeBackend, there's no javac AST to modify at all.

This isn't an MVEL3 limitation — it's an industry-wide one. Lombok breaks in Kotlin, Groovy, GraalVM native-image, and anywhere javac isn't the final compiler. Java records are the recommended replacement for Lombok's most common use cases.

## The API Surface

Configuration flows through a single record:

```java
public record AnnotationProcessingConfig(
    List<String> processorClassNames,
    List<Path> processorPath,
    Map<String, String> options
) { ... }
```

The Maven plugin maps standard `<annotationProcessorPaths>` and `<annotationProcessors>` XML to this config. When absent, the APT phase is skipped — the entire code path is behind `config.isConfigured()`.

TranspileBackend now passes `-proc:none` to its javac invocation when APT has already run, preventing processors from executing twice.

## What This Opens Up

CDI-based applications can now have their beans defined in `.mvel` files and discovered by the CDI processor. MapStruct mapper interfaces in `.mvel` generate their implementations. Any processor that follows the JSR 269 standard works out of the box, on any backend.

The incremental compilation engine (#772) was designed with "extensible output sets" anticipating this — the `processorGeneratedOutputs` field in `IncrementalState` v2 slots cleanly into the existing dirty-set propagation logic.

The next step is #798 — the Maven plugin currently hardcodes `~/.m2/repository` for processor JAR resolution, which breaks on CI systems with non-default Maven caches. Proper artifact resolution via Maven's `RepositorySystemSession` will fix that.
