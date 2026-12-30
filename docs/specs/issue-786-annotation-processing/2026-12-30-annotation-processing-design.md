# Annotation Processing Support for .mvel Files

**Issue:** mvel/mvel#786
**Date:** 2026-12-30
**Status:** Draft

## Goal

MVEL3 `.mvel` files participate in Java annotation processing (JSR 269)
the same way `.java` files do. Standard Java annotation processors — CDI,
MapStruct, Immutables, Dagger, AutoValue — work unmodified on MVEL source.

## Context

MVEL3 transpiles `.mvel` files to Java source, then compiles via one of
three backends:

- **TranspileBackend**: prints JavaParser AST to Java source → javac → bytecode
- **BytecodeBackend**: JavaParser AST → IR (`IrBuilder`) → ASM bytecode (no javac)
- **Interpreted**: evaluates the AST directly

Annotation processing must work across all backends. The BytecodeBackend
bypasses javac entirely, so APT cannot be a backend concern — it must be
a pipeline phase that runs before backend dispatch.

## Prior Art

No JVM language has made existing Java annotation processors work without
javac. Every language that avoided javac either dropped compatibility
(Kotlin KSP, Scala) or only supports post-compile processing (Ceylon).

| Language    | Mechanism                          | Existing processors work? |
|-------------|------------------------------------|---------------------------|
| Kotlin kapt | Generate Java stubs → javac proc:only | Yes (slow — stub gen)   |
| Kotlin KSP  | Native Kotlin API                  | No (rewrite required)     |
| Scala       | Not supported                      | No                        |
| Groovy      | Optional stub gen via Gradle       | Only via stubs            |
| Ceylon       | Post-compile on .class files      | Only post-compile         |

MVEL3 has a unique advantage: its transpiled output is **complete Java
source**, not stubs. The kapt overhead of stub generation (25–30% of
Kotlin build time) does not apply.

## Architecture

### Pipeline with APT

```
.mvel files
  → TwoPassCompiler (parse, register signatures, resolve types)
  → ProjectCompilationResult
  → [AnnotationProcessingPhase]        ← NEW
      → print ASTs to Java source
      → javac -proc:only (processors execute, no compilation)
      → capture generated source files
      → parse generated Java into JavaParser ASTs
      → merge into ProjectCompilationResult as first-class units
  → Backend (transpile / bytecode / interpreted)
  → output
```

The APT phase is **optional** — it runs only when
`AnnotationProcessingConfig` is present on the compiler builder. Projects
without annotation processors pay zero cost.

### AnnotationProcessingPhase

New class in `org.mvel3.compiler`. Responsibilities:

1. **Render**: print each `MvelCompilationUnit`'s JavaParser AST to Java
   source via `PrintUtil.printNode()`.
2. **Process**: invoke javac with `-proc:only` on the rendered source.
   Pass processor classes, processor path, and `-Akey=value` options from
   `AnnotationProcessingConfig`. Use an in-memory `MemoryFileManager` to
   capture all processor output (source files, class files, resource
   files).
3. **Harvest**: collect generated source files. Parse each into a
   JavaParser AST using the standard `Antlr4MvelParser`. Register type
   signatures in `MvelSourceTypeSolver` (same registration logic as
   TwoPassCompiler pass 1). Resolve types with the existing
   `MvelTypeSolver` (same as pass 2). This reuses the type solver
   infrastructure without re-invoking TwoPassCompiler.
4. **Merge**: add the generated `MvelCompilationUnit`s to the
   `ProjectCompilationResult`. Update the dependency graph to include
   edges from/to generated types.
5. **Resources**: processor-generated resource files (e.g.,
   `META-INF/services`) are captured and returned alongside the enriched
   result for the backend or Maven plugin to write to the output
   directory.

The phase returns an enriched `ProjectCompilationResult` that the backend
compiles as usual — it never knows APT was involved.

When APT has run, backends must not re-run processors. TranspileBackend
passes `-proc:none` to its javac invocation to suppress the default
processor discovery. BytecodeBackend and the interpreter don't invoke
javac, so no action is needed for them.

### AnnotationProcessingConfig

New record in `org.mvel3.compiler`:

```java
public record AnnotationProcessingConfig(
    List<String> processorClassNames,   // explicit processor classes (optional)
    List<Path> processorPath,           // JARs/dirs for processor discovery
    Map<String, String> options         // -Akey=value processor options
) {
    public boolean isConfigured() {
        return !processorPath.isEmpty();
    }
}
```

Attached to `MvelProjectCompiler.Builder` via
`.annotationProcessing(config)`. When absent or not configured, the APT
phase is skipped.

### MvelProjectCompiler Integration

```java
// In MvelProjectCompiler.compile():
ProjectCompilationResult frontEnd = /* ... TwoPassCompiler ... */;

if (annotationProcessingConfig != null && annotationProcessingConfig.isConfigured()) {
    AnnotationProcessingPhase aptPhase = new AnnotationProcessingPhase(
            annotationProcessingConfig, classLoader);
    frontEnd = aptPhase.process(frontEnd, typeSolver, mvelSources);
}

// Backend dispatch (unchanged)
```

### MemoryFileManager Extensions

The existing `MemoryFileManager` in `JavaCompiler.java` captures class
outputs via `getJavaFileForOutput`. For APT, it additionally needs:

- **Source output**: override `getJavaFileForOutput` for `Kind.SOURCE` to
  capture processor-generated `.java` files in memory.
- **Resource output**: override `getFileForOutput` to capture
  processor-generated resource files (e.g., `META-INF/services`).

Both are stored in memory and returned to `AnnotationProcessingPhase` for
harvesting.

### Diagnostic Mapping

Processor diagnostics reference line numbers in the rendered Java source.
Two cases:

- **Diagnostics on MVEL-originated source**: map back to `.mvel` line
  numbers using the existing `SourcePositionMap` infrastructure.
- **Diagnostics on processor-generated source**: report the generated
  file path and line directly — there is no MVEL source to map to.

### Maven Plugin

`AbstractMvelMojo` gains configuration elements that map to
`AnnotationProcessingConfig`:

```xml
<configuration>
  <annotationProcessorPaths>
    <path>
      <groupId>org.mapstruct</groupId>
      <artifactId>mapstruct-processor</artifactId>
      <version>1.5.5.Final</version>
    </path>
  </annotationProcessorPaths>
  <annotationProcessors>
    <processor>org.mapstruct.ap.MappingProcessor</processor>
  </annotationProcessors>
  <compilerArgs>
    <arg>-Amapstruct.defaultComponentModel=cdi</arg>
  </compilerArgs>
</configuration>
```

The plugin resolves `<annotationProcessorPaths>` to JARs via Maven's
artifact resolver, constructs `AnnotationProcessingConfig`, and passes
it to `MvelProjectCompiler.Builder`.

## Incremental Compilation Integration

### Tracking APT Outputs

`IncrementalState` gains a new field:

```java
public record IncrementalState(
    int version,
    Map<String, FileState> files,
    Set<String> processorGeneratedOutputs  // FQNs of processor-generated types
) { ... }
```

After APT runs, all processor-generated type FQNs are recorded in the
incremental state. On the next incremental build, these are available
for staleness detection.

### Invalidation Strategy

**Coarse invalidation**: if any file in the compilation set has changed
(detected by `DirtySetComputer`), all processor outputs are considered
stale and all processors re-run. This is correct for both isolating and
aggregating processors.

The incremental flow with APT:

1. `DirtySetComputer` detects changed files
2. If any file changed AND processor config is present:
   - Delete all previously-generated processor outputs from the output set
   - Re-run `AnnotationProcessingPhase` on ALL files (not just dirty ones —
     aggregating processors need the full picture)
   - Merge new generated units into the compilation set
3. Backend compiles dirty files + newly-generated files

### Stale Output Cleanup

When a processor previously generated `FooImpl.java` but no longer does
(because the annotation was removed), the old output must be cleaned up.
The `processorGeneratedOutputs` set from the previous build is compared
to the current run's output — any FQN present in the previous set but
absent in the current run is a stale output. Its class file is deleted
from the output directory.

## Known Limitations

### Lombok

Lombok modifies javac's internal AST during compilation rather than
generating files via `Filer`. With `-proc:only`, Lombok's modifications
execute but are discarded (no compilation occurs). The BytecodeBackend
cannot support Lombok because it bypasses javac entirely.

This is an industry-wide limitation — Lombok breaks in Kotlin, Groovy,
GraalVM native-image, and other non-javac compilation environments. Java
records (JDK 16+) are the recommended replacement for Lombok's most
common use cases.

### MVEL files cannot reference processor-generated types at compile time

TwoPassCompiler runs before APT — it resolves types using
`MvelSourceTypeSolver` and the classpath. Processor-generated types
don't exist yet at that point. If an MVEL file imports a
processor-generated type (e.g., `import com.example.FooImpl`), pass 2
will fail to resolve it.

This is the same limitation Kotlin has with kapt: source files cannot
directly reference processor-generated types. In practice this rarely
matters — the common patterns use indirection:

- **CDI**: inject the interface (`@Inject MyService service`), the
  container provides the generated proxy at runtime
- **MapStruct**: inject the mapper interface, CDI provides the generated
  impl
- **Dagger**: generated components are accessed via factory methods

Processor-generated files still re-enter the pipeline as first-class
units (D5) for compilation by the backend — they just can't be
referenced by other MVEL files during type resolution.

### Round complexity

Javac handles multiple APT rounds automatically. If processor A in
round 1 generates source that processor B needs to process in round 2,
javac's `-proc:only` handles this internally. All generated files from
all rounds are captured by the `MemoryFileManager`.

## Testing Strategy

### Unit Tests

- `AnnotationProcessingPhaseTest`: phase with a trivial test processor
  that generates a source file. Verify the generated file appears in
  the enriched `ProjectCompilationResult`.
- `AnnotationProcessingConfigTest`: config construction, `isConfigured()`
  behavior, empty/null handling.
- `MemoryFileManager` extensions: verify source and resource output
  capture.

### End-to-End Tests

- **CDI scenario**: `.mvel` file with `@ApplicationScoped`. Verify
  processor discovers the bean and generates expected metadata.
- **MapStruct scenario**: `.mvel` file with `@Mapper` interface. Verify
  mapper implementation is generated and compiles correctly.
- **Multi-file**: processor-generated type referenced by another `.mvel`
  file. Verify type resolution works.
- **Both backends**: run each e2e test with both TranspileBackend and
  BytecodeBackend.

### Incremental Compilation Tests

- **Coarse invalidation**: change one annotated file, verify all
  processor outputs are regenerated.
- **Stale cleanup**: remove an annotation, verify the previously-generated
  output is cleaned up.
- **No-change rebuild**: verify processors are NOT re-run when nothing
  changed.
- **New file**: add a new annotated file, verify processors run and
  generated output is added.

### Robustness Tests

- **Processor failure**: processor throws an exception. Verify diagnostic
  is reported, non-APT compilation continues.
- **Processor generates invalid Java**: verify diagnostic with correct
  file attribution.
- **Empty processor path**: no processors configured. Verify APT phase
  is skipped, zero overhead.
- **Resource file generation**: processor generates
  `META-INF/services/com.example.Spi`. Verify resource is captured and
  written to output.

### Resource and Memory Tests

- **Cleanup**: verify `MemoryFileManager` and javac task are properly
  closed after APT phase.
- **ClassLoader isolation**: verify processor classloader doesn't leak
  into the project classloader.
- **Large project**: 100+ annotated files. Verify memory stays bounded
  (rendered Java source is not held longer than the APT phase).

## References

- [mvel/mvel#786](https://github.com/mvel/mvel/issues/786) — this issue
- [mvel/mvel#772](https://github.com/mvel/mvel/issues/772) — incremental compilation (informs pipeline shape)
- [mvel/mvel#511](https://github.com/mvel/mvel/issues/511) — extension model (different axis from APT)
- MvelProjectCompiler.java — compiler entry point
- TwoPassCompiler.java — front-end pipeline
- TranspileBackend.java, BytecodeBackend.java — backend implementations
- KieMemoryCompiler.java, JavaCompiler.java — javac invocation layer
- IncrementalState.java, DirtySetComputer.java — incremental compilation state
- Kotlin kapt/KSP design — prior art for JVM language APT
