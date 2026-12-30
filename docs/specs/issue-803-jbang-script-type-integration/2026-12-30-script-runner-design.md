# MVEL3 Script Runner — Design Spec

**Issue:** mvel/mvel#803
**Date:** 2026-12-30
**Scale:** M | **Complexity:** Med

## Problem

MVEL3 has a full compilation pipeline (parse → transpile/bytecode → execute) used by the Maven plugin for project-based compilation. But there's no way to run a single `.mvel` script from the command line or from other JVM tools. The compilation pipeline is locked behind `MvelProjectCompiler`, which expects project structure (source roots, classpath, output directories).

## Design

### New module: `mvel3-runner`

A lightweight module that wraps MVEL3's compilation pipeline into two standard interfaces: a JSR-223 `ScriptEngine` for JVM ecosystem integration, and a CLI `main()` for standalone script execution.

**Dependencies:** `mvel3-compiler` (provides `MvelProjectCompiler`, `BytecodeBackend`, `MvelFileInterpreter`)

### 1. JSR-223 ScriptEngine

Implement `javax.script.ScriptEngine` and `javax.script.ScriptEngineFactory`:

**`MvelScriptEngineFactory`** — registered via `META-INF/services/javax.script.ScriptEngineFactory`:
- Engine name: `"mvel3"`
- Language name: `"MVEL"`
- Extensions: `["mvel"]`
- MIME types: `["text/x-mvel"]`
- Returns `MvelScriptEngine` instances

**`MvelScriptEngine`** — implements `ScriptEngine`:
- `eval(String script)` — compiles and executes a single MVEL expression/statement block. Uses direct bytecode backend by default, falls back to transpile for unsupported constructs.
- `eval(Reader reader)` — reads the full script content, compiles as a file (using `MvelProjectCompiler` with a temp source root), executes the `main` method or top-level statements.
- `eval(String, ScriptContext)` / `eval(Reader, ScriptContext)` — bindings from the `ScriptContext` are passed as variables to the MVEL compilation.
- Uses a shared `ClassLoader` per engine instance for compiled classes.

**Compilation flow for `eval(String)`:**
1. Write script to a temp file in a temp source root
2. `MvelProjectCompiler.builder().sourceRoot(tempRoot).build().compile()`
3. `BytecodeBackend.compile(result)` → class bytes
4. Load via `ClassManager.define()` or `MethodHandles.Lookup.defineHiddenClass()`
5. Find and invoke `main(String[])` or the evaluator's `eval()` method

**Compilation flow for file-based execution:**
Same pipeline but reads directly from the file path, no temp file needed.

### 2. CLI Runner

**`MvelRunner`** — a `main()` class that:
1. Parses command-line arguments: `mvel3-runner <script.mvel> [args...]`
2. Reads the script file
3. Compiles via the same pipeline as the ScriptEngine
4. Passes `args` to the script's `main(String[])` method
5. Exits with the script's return code (0 for success, non-zero for errors)

**Error handling:**
- Compilation errors: print diagnostics to stderr with source-mapped line numbers (using `MvelStackTraceUtils`)
- Runtime exceptions: print stack trace with MVEL source mapping

**Packaging:** The module's JAR is executable (`Main-Class: org.mvel3.runner.MvelRunner` in MANIFEST.MF). Users run `java -jar mvel3-runner-3.0.0-SNAPSHOT.jar script.mvel`.

### 3. Script file conventions

A `.mvel` file in script mode contains top-level statements (no class wrapper required):

```mvel
import com.fasterxml.jackson.databind.ObjectMapper;

var mapper = new ObjectMapper();
var json = mapper.writeValueAsString(["hello", "world"]);
System.out.println(json);
```

The runner wraps this in a generated class with a `main` method before compilation. This matches what `MvelProjectCompiler` already does for `.mvel` files — the runner just adds the entry point and execution.

## Files

### New module: `mvel3-runner/`
- `pom.xml` — depends on `mvel3-compiler`
- `src/main/java/org/mvel3/runner/MvelScriptEngine.java`
- `src/main/java/org/mvel3/runner/MvelScriptEngineFactory.java`
- `src/main/java/org/mvel3/runner/MvelRunner.java`
- `src/main/resources/META-INF/services/javax.script.ScriptEngineFactory`
- `src/main/resources/META-INF/MANIFEST.MF` (or maven-jar-plugin config)

### Modified
- `pom.xml` (parent) — add `<module>mvel3-runner</module>`

### Tests
- `src/test/java/org/mvel3/runner/MvelScriptEngineFactoryTest.java` — SPI discovery, metadata
- `src/test/java/org/mvel3/runner/MvelScriptEngineTest.java` — eval expressions, eval files, bindings
- `src/test/java/org/mvel3/runner/MvelRunnerTest.java` — CLI execution, error handling, args passing
- `src/test/resources/scripts/` — sample `.mvel` scripts for tests

## Out of Scope

- `//DEPS` parsing and Maven dependency resolution — deferred to #806 (JBang fork)
- JBang catalog or JBang-specific code — deferred to #806
- Interactive/REPL mode — that's #804
- Interpreter backend for the ScriptEngine — direct bytecode is the default

## Relationship to Other Issues

- **#805** (IrBuilder parity) — the ScriptEngine uses direct bytecode with transpile fallback; #805 closes the fallback gaps
- **#806** (JBang fork) — builds on this; JBang's `MvelSource` delegates to the ScriptEngine/runner
- **#804** (JBang interactive shell) — builds on this; adds `--interactive` mode
- **#500** (MVEL REPL) — independent; uses interpreter backend, not the compilation pipeline

## References

- `MvelProjectCompiler.java` — compilation pipeline entry point
- `BytecodeBackend.java` — direct bytecode compilation with transpile fallback
- `MvelFileInterpreter.java` — file-mode interpreted execution (alternative backend)
- `AbstractMvelMojo.java` — Maven plugin's compilation flow (pattern for runner)
- `javax.script.ScriptEngine` / `ScriptEngineFactory` — JSR-223 SPI
- Issue #805 — IrBuilder fallback gap closure
- Issue #806 — JBang fork with native `.mvel` support
