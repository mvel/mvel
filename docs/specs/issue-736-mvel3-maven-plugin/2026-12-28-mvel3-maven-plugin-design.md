# mvel3-maven-plugin — Design Document

**Issue:** mvel/mvel#736
**Date:** 2026-12-28
**Status:** Draft

## Overview

`mvel3-maven-plugin` integrates `.mvel` file compilation into the Maven build
lifecycle. Two goals — `compile` and `test-compile` — bind to their respective
Maven phases, producing `.class` files in `target/classes` (or
`target/test-classes`). The plugin wraps the existing `mvel3-compiler` pipeline:
front-end discovery and type resolution via `MvelProjectCompiler`, then backend
emission via `TranspileBackend` (default) or `BytecodeCompiler`.

Schema files (`.schema.json`, `.schema.yaml`) are discovered and registered in
`MetaModel` alongside `.mvel` sources, using `JacksonSchemaAdapter`.

The plugin does **not** support interpreted mode. The current
`MvelFileInterpreter` bypasses the front-end's type resolution — it re-parses
`.mvel` files from disk and dispatches via reflection. An IR-based interpreter
with cached MethodHandles and pre-resolved types is the fix, but that is a
separate issue. When the IR-based interpreter lands, interpreted mode becomes a
third plugin option.

## Module Structure

```
mvel3-parent/
├── mvel3-core/
├── mvel3-compiler/
├── mvel3-maven-plugin/        (NEW — maven-plugin packaging)
│   ├── pom.xml
│   └── src/
│       ├── main/java/org/mvel3/maven/
│       │   ├── AbstractMvelMojo.java       (shared pipeline)
│       │   ├── MvelCompileMojo.java        (compile goal)
│       │   └── MvelTestCompileMojo.java    (test-compile goal)
│       └── test/
│           ├── java/org/mvel3/maven/
│           │   └── MvelPluginIT.java       (integration tests)
│           └── resources/projects/         (test project fixtures)
├── mvel3-trait-jackson/
└── ...
```

### Dependencies

```xml
<dependencies>
    <dependency>
        <groupId>org.mvel</groupId>
        <artifactId>mvel3-compiler</artifactId>
        <version>${project.version}</version>
    </dependency>
    <dependency>
        <groupId>org.mvel</groupId>
        <artifactId>mvel3-trait-jackson</artifactId>
        <version>${project.version}</version>
    </dependency>
    <dependency>
        <groupId>org.apache.maven</groupId>
        <artifactId>maven-plugin-api</artifactId>
        <scope>provided</scope>
    </dependency>
    <dependency>
        <groupId>org.apache.maven.plugin-tools</groupId>
        <artifactId>maven-plugin-annotations</artifactId>
        <scope>provided</scope>
    </dependency>
    <dependency>
        <groupId>org.apache.maven</groupId>
        <artifactId>maven-core</artifactId>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

## Mojo Design

Both goals share most logic — the difference is source/output directories and
classpath scope. `AbstractMvelMojo` holds the pipeline.

### AbstractMvelMojo

```java
public abstract class AbstractMvelMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true)
    MavenProject project;

    @Parameter(defaultValue = "transpile")
    String mode;                            // "transpile" or "bytecode"

    @Parameter
    List<String> sourceRoots;               // override convention default

    @Parameter
    Map<String, Boolean> features;          // feature flags (units, imperfect, etc.)

    abstract Path getDefaultSourceRoot();
    abstract Path getOutputDirectory();
    abstract List<String> getClasspathElements() throws DependencyResolutionRequiredException;
}
```

### MvelCompileMojo

```java
@Mojo(name = "compile", defaultPhase = LifecyclePhase.COMPILE,
      requiresDependencyResolution = ResolutionScope.COMPILE)
public class MvelCompileMojo extends AbstractMvelMojo {
    // source: src/main/mvel
    // output: target/classes
    // classpath: compile scope
}
```

### MvelTestCompileMojo

```java
@Mojo(name = "test-compile", defaultPhase = LifecyclePhase.TEST_COMPILE,
      requiresDependencyResolution = ResolutionScope.TEST)
public class MvelTestCompileMojo extends AbstractMvelMojo {
    // source: src/test/mvel
    // output: target/test-classes
    // classpath: test scope
}
```

### Execution Pipeline

The `execute()` method in `AbstractMvelMojo`:

1. **Resolve source roots.** Use configured `sourceRoots` or fall back to the
   convention default (`src/main/mvel` or `src/test/mvel`). If no source root
   exists, skip silently (like kotlin-maven-plugin).

2. **Build classpath.** Create a `URLClassLoader` from
   `MavenProject.getCompileClasspathElements()` (compile goal) or
   `getTestClasspathElements()` (test-compile goal). This gives the compiler
   access to all project dependencies for type resolution.

3. **Configure schema parser.** Create a `JacksonSchemaAdapter`-backed
   `BiFunction<Path, String, TypeDescriptor>` for schema discovery. This
   discovers `.schema.json` and `.schema.yaml` files from both source roots
   and classpath JARs (`META-INF/mvel-schemas/`).

4. **Build and run the compiler.**
   ```java
   MvelProjectCompiler compiler = MvelProjectCompiler.builder()
       .sourceRoots(resolvedSourceRoots)
       .classLoader(projectClassLoader)
       .schemaParser(schemaParser)
       .build();
   ProjectCompilationResult result = compiler.compile();
   ```

5. **Check for front-end errors.** If `result.hasErrors()`, format each
   `MvelDiagnostic` as a Maven error message with `.mvel` source positions
   and throw `MojoFailureException`. Never expose generated Java file names.

6. **Run the backend.**
   - **Transpile mode:** `TranspileBackend.compile(result)` returns
     `TranspileBackend.Result` with `Map<String, byte[]>` bytecode (SMAP
     already injected).
   - **Bytecode mode:** For each `MvelCompilationUnit`, call
     `BytecodeCompiler.compile(unit.ast(), projectClassLoader, mvelFileName)`.
     If any unit throws `UnsupportedConstructException`, fail the build with
     an actionable error naming the unsupported construct and suggesting
     transpile mode. No silent fallback.

7. **Write output.** Call `KieMemoryCompiler.persist(bytecode, outputDirectory)`
   to write `.class` files to `target/classes` (or `target/test-classes`).

8. **Log summary.** Report the number of files compiled, the backend used, and
   the output directory.

## Configuration

Convention over configuration. Most projects need zero configuration beyond
adding the plugin to their POM:

```xml
<plugin>
    <groupId>org.mvel</groupId>
    <artifactId>mvel3-maven-plugin</artifactId>
    <version>${mvel3.version}</version>
    <executions>
        <execution>
            <goals>
                <goal>compile</goal>
                <goal>test-compile</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

### Optional Configuration

```xml
<configuration>
    <!-- Compilation backend: "transpile" (default) or "bytecode" -->
    <mode>transpile</mode>

    <!-- Override convention source roots -->
    <sourceRoots>
        <sourceRoot>src/main/mvel</sourceRoot>
        <sourceRoot>src/main/rules</sourceRoot>
    </sourceRoots>

    <!-- Feature flags -->
    <features>
        <units>true</units>
        <imperfect>true</imperfect>
    </features>
</configuration>
```

### Convention Defaults

| Setting | Default |
|---------|---------|
| Compile source root | `src/main/mvel` |
| Test source root | `src/test/mvel` |
| Compile output | `${project.build.outputDirectory}` (`target/classes`) |
| Test output | `${project.build.testOutputDirectory}` (`target/test-classes`) |
| Mode | `transpile` |
| Schema discovery | enabled (source roots + classpath JARs) |

## Error Reporting

Errors surface as Maven build failures with `.mvel` source positions — never
generated Java file names or line numbers.

### Front-End Errors

```
[ERROR] src/main/mvel/com/example/PayrollService.mvel:[12,8] cannot resolve type 'Employee'
[ERROR] src/main/mvel/com/example/PayrollService.mvel:[7,15] incompatible types: found String, required Integer
```

Formatted from `MvelDiagnostic` fields: `file`, `line`, `column`, `message`.
The plugin maps source root-relative paths for readability.

### Bytecode Mode Errors

```
[ERROR] Bytecode compilation failed for PayrollService.mvel: unsupported construct 'pattern matching for instanceof'
[ERROR] Use <mode>transpile</mode> to compile with javac instead.
```

`UnsupportedConstructException` is caught per-unit and reported with the
construct name and an actionable suggestion. No silent fallback to transpile.

### Schema Errors

```
[ERROR] src/main/mvel/com/example/model/Employee.schema.json: malformed schema — missing 'properties' field
[ERROR] src/main/mvel/com/example/model/Employee.mvel:[3,1] cannot resolve type 'Employee' (caused by schema parse error above)
```

Cascading errors from schema failures are annotated with the root cause.

## Testing

The plugin's tests are integration tests that exercise the full Maven build
lifecycle — not unit tests of individual classes. They prove that a user's
project compiles correctly through Maven.

### Framework

Tests use `maven-invoker-plugin` to run each test project as a real Maven
build. Each test project is a self-contained Maven project under
`src/test/resources/projects/` with its own `pom.xml`, `.mvel` files, schema
files, and verification scripts or Java test classes.

A `verify.groovy` or `verify.bsh` script in each project runs post-build
assertions: load compiled classes, invoke methods, check return values, inspect
bytecode attributes, verify error output.

### Test Project Fixtures

| Test Project | What it proves |
|---|---|
| `basic-class/` | Single `.mvel` class compiles, loads, executes. Method returns correct value. Hospital `Patient` class with `calculateAge()`. |
| `schema-types/` | `.mvel` file references `Employee.schema.json`. Schema type as method param, property access, `new Employee()`, `instanceof`. Companion interfaces generated and functional. |
| `schema-hierarchy/` | `Entity.schema.json` → `Person.schema.json` → `Employee.schema.json`. Supertype property access, `instanceof` across hierarchy, topological registration order verified. |
| `schema-from-jar/` | Multi-module project: `schemas-lib` packages schemas in `META-INF/mvel-schemas/`. `app` depends on it and resolves types from JAR-packaged schemas. Cross-module schema discovery. |
| `cross-file/` | `Warehouse.mvel` instantiates `StockReport.mvel`, calls methods, receives return values. Two-pass compilation handles cross-file type resolution. |
| `mixed-java-mvel/` | `.mvel` class uses Java types from project classpath (`List`, `Map`, custom POJOs from `src/main/java`). Three-source type resolver (Java + schema + .mvel) working together. |
| `mvel-sugar/` | MVEL-specific syntax in method bodies: null-safe `??`, collection literals, percentages. Verifies rewriter works correctly in file-mode context. Each sugar feature asserted individually. |
| `error-positions/` | Intentional type error at a known `.mvel` line. Build fails. Test verifies the error message references the `.mvel` file and correct line number — never generated Java. |
| `error-no-java-leak/` | Multiple intentional errors across files. Every diagnostic asserted: no `.java` file names, no `GeneratorEvaluator`, no generated class names anywhere in output. |
| `error-cascade/` | Parse error in one `.mvel` file. Other files compile successfully. Cascading "unresolved type" errors annotated with root cause. All errors reference `.mvel` source positions. |
| `smap-verification/` | Compiles a project. Reads `.class` files from `target/classes/`. Verifies `SourceDebugExtension` attribute contains valid SMAP referencing the `.mvel` source file with plausible line mappings. |
| `stack-trace/` | Compiled `.mvel` code throws an exception. Test catches it, calls `MvelStackTraceUtils.sanitize()`. Sanitized frame references `.mvel` file name and mapped line number. No internal MVEL frames. |
| `bytecode-mode/` | Same as `basic-class/` but with `<mode>bytecode</mode>`. Verifies the bytecode backend produces correct, executable output through the Maven plugin. |
| `bytecode-fail-fast/` | Uses a construct the bytecode backend doesn't support. Build fails with actionable error naming the construct and suggesting transpile mode. No silent fallback. |
| `no-sources-skip/` | Plugin configured but no `src/main/mvel/` directory. Build succeeds silently — plugin skips without error. |
| `custom-source-root/` | Configures `<sourceRoots><sourceRoot>src/main/rules</sourceRoot></sourceRoots>`. Verifies custom source root is used instead of convention default. |
| `test-compile/` | `.mvel` files in `src/test/mvel/` compiled to `target/test-classes/`. Java test class in `src/test/java/` loads and verifies the compiled `.mvel` class via JUnit. |
| `feature-flags/` | Configures `<features><units>true</units></features>`. `.mvel` file uses unit syntax. Verifies feature flags propagate from plugin config through to the compiler. |
| `multi-source-root/` | Two source roots configured. `.mvel` files in both roots compile. Cross-root type references resolve correctly. |
| `duplicate-type/` | Same FQN defined in both a `.mvel` file and a `.schema.json` file. Build fails with a collision error naming both source files. |

### Backend Parity Tests

Every test project that verifies compiled output runs **twice** — once with
`<mode>transpile</mode>`, once with `<mode>bytecode</mode>`. Same assertions,
same expected results. A test that passes transpile but fails bytecode (or
vice versa) is a parity violation.

This is enforced by parameterizing the invoker configuration so that each
project is built with both mode settings, not by duplicating test projects.

Parity tests compare:
- Return values from method invocations
- Side effects (field mutations, collection state)
- Exception types and messages
- Property access results on schema types
- `instanceof` results across type hierarchies

### Test Quality Standard

Following the project's testing convention:

- **Assert on state, not survival.** Every test loads the compiled class,
  invokes a method, and asserts the return value. "It compiled without errors"
  is not a test.
- **Themed, real-world examples.** Hospital records, payroll, inventory,
  warehouse management — not `Foo.mvel` or `Bar.mvel`.
- **Actionable error assertions.** Error tests assert on the diagnostic
  message content, the `.mvel` file name, and the line number — not just
  "build failed."
- **No test is an island.** Each test project documents what pipeline stage
  it exercises and what a failure means.

## Decisions

| # | Decision | Choice |
|---|----------|--------|
| D1 | Plugin backends | Transpile + bytecode only. No interpreted mode until IR-based interpreter lands. |
| D2 | Default mode | Transpile (proven, complete). Bytecode configurable via `<mode>bytecode</mode>`. |
| D3 | Bytecode fallback | Fail fast. No silent fallback to transpile on `UnsupportedConstructException`. |
| D4 | Schema support | Full schema discovery from day one — source roots and classpath JARs. |
| D5 | Classpath | URLClassLoader from Maven compile/test classpath elements. |
| D6 | Module location | New module in existing multi-module build. |

## Related Issues

- **mvel/mvel#619** — file-mode compilation design (parent design). This
  plugin is Stage 4 of that design.
- **mvel/mvel#731** — direct-to-bytecode backend (IR pipeline). The bytecode
  mode in this plugin uses it.
- **mvel/mvel#730** — companion class linking. Required for schema type
  companions to work.
- **mvel/mvel#734** — javac diagnostic mapping. The transpile backend's error
  mapping uses this.
- **IR-based interpreter** — new issue to be filed. Blocks interpreted mode
  in the plugin.

## References

- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelProjectCompiler.java` — public API
- `mvel3-compiler/src/main/java/org/mvel3/compiler/backend/TranspileBackend.java` — transpile pipeline
- `mvel3-core/src/main/java/org/mvel3/bytecode/BytecodeCompiler.java` — bytecode pipeline
- `mvel3-core/src/main/java/org/mvel3/javacompiler/KieMemoryCompiler.java` — `persist()` for disk writing
- `mvel3-trait-jackson/src/main/java/org/mvel3/trait/jackson/JacksonSchemaAdapter.java` — schema parsing
- `docs/specs/issue-619-mvel-file-support/2026-12-26-mvel-file-support-design.md` — parent design (Stage 4)
- `.notes/specs/issue-736-mvel3-maven-plugin/decisions.md` — decision log
