# Move Extension Generators — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #532 — Move extension generators from fork to MVEL3 build
**Issue group:** #529, #530, #532

**Goal:** Restructure MVEL3 as a multi-module Maven project, move extension nodes + MetaModel + generators from the javaparser-mvel fork, and wire build-time visitor/type-casting generation.

**Architecture:** Three Maven modules: `mvel3-ast` (extension nodes + MetaModel), `mvel3-generators` (generator classes), and the main `mvel3` module. The fork gains a MetaModel registry pattern so extension metamodels are discovered at runtime rather than hardcoded. Generators run during Maven's `generate-sources` phase with timestamp-based incremental skipping.

**Tech Stack:** Java 17, Maven, JavaParser (fork), ANTLR4

## Global Constraints

- Fork JAR version: `3.28.2-mvel3-1-SNAPSHOT` (groupId `org.mvel.javaparser`)
- Fork source: `/Users/mdproctor/dev/javaparser-mvel`
- MVEL3 source: `/Users/mdproctor/dev/mvel`
- All fork changes must build and install locally before MVEL3 can use them
- Extension node package: `org.mvel3.parser.ast.expr`
- MetaModel package: `com.github.javaparser.metamodel`
- Visitor output package: `org.mvel3.parser.ast.visitor`

---

## Batch 1: MetaModel registry in fork (#529)

The fork's node classes currently hardcode references to `MvelMetaModel`/`DrlMetaModel`.
Add a registry pattern so extension metamodels register at runtime.

### Task 1: Add MetaModelRegistry to fork

**Files:**
- Create: `javaparser-core/src/main/java/com/github/javaparser/metamodel/MetaModelRegistry.java`
- Modify: `javaparser-core/src/main/java/com/github/javaparser/metamodel/JavaParserMetaModel.java`
- Test: `javaparser-core-testing/src/test/java/com/github/javaparser/metamodel/MetaModelRegistryTest.java`

**Interfaces:**
- Produces: `MetaModelRegistry.register(String extensionName, List<BaseNodeMetaModel> models)`, `MetaModelRegistry.getNodeMetaModels(String extensionName)`, `MetaModelRegistry.getAllNodeMetaModels()`

- [ ] **Step 1: Write failing test for MetaModelRegistry**

```java
package com.github.javaparser.metamodel;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class MetaModelRegistryTest {

    @Test
    void registerAndRetrieveExtension() {
        MetaModelRegistry registry = MetaModelRegistry.getInstance();
        BaseNodeMetaModel testModel = new BaseNodeMetaModel(
                null, null, "TestNode", "com.example", null, false, false);
        registry.register("test", List.of(testModel));
        assertThat(registry.getNodeMetaModels("test")).containsExactly(testModel);
        assertThat(registry.getAllNodeMetaModels()).contains(testModel);
        registry.unregister("test");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl javaparser-core-testing -Dtest=MetaModelRegistryTest -f /Users/mdproctor/dev/javaparser-mvel/pom.xml`
Expected: compilation failure — MetaModelRegistry doesn't exist

- [ ] **Step 3: Implement MetaModelRegistry**

```java
package com.github.javaparser.metamodel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class MetaModelRegistry {

    private static final MetaModelRegistry INSTANCE = new MetaModelRegistry();

    private final Map<String, List<BaseNodeMetaModel>> extensions = new ConcurrentHashMap<>();

    private MetaModelRegistry() {}

    public static MetaModelRegistry getInstance() {
        return INSTANCE;
    }

    public void register(String extensionName, List<BaseNodeMetaModel> models) {
        extensions.put(extensionName, List.copyOf(models));
    }

    public void unregister(String extensionName) {
        extensions.remove(extensionName);
    }

    public List<BaseNodeMetaModel> getNodeMetaModels(String extensionName) {
        return extensions.getOrDefault(extensionName, List.of());
    }

    public List<BaseNodeMetaModel> getAllNodeMetaModels() {
        List<BaseNodeMetaModel> all = new ArrayList<>();
        extensions.values().forEach(all::addAll);
        return Collections.unmodifiableList(all);
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl javaparser-core-testing -Dtest=MetaModelRegistryTest -f /Users/mdproctor/dev/javaparser-mvel/pom.xml`
Expected: PASS

- [ ] **Step 5: Wire MvelMetaModel/DrlMetaModel to register via the registry**

Modify `MvelMetaModel` and `DrlMetaModel` to register themselves in a static initializer block:

```java
// In MvelMetaModel, after initializeNodeMetaModels():
static {
    initializeNodeMetaModels();
    initializePropertyMetaModels();
    MetaModelRegistry.getInstance().register("mvel", nodeMetaModels);
}
```

Same for DrlMetaModel with `"drl"`.

- [ ] **Step 6: Test that registry is populated after MvelMetaModel class load**

```java
@Test
void mvelMetaModelRegistersAutomatically() {
    // Force class loading
    MvelMetaModel.getNodeMetaModels();
    MetaModelRegistry registry = MetaModelRegistry.getInstance();
    assertThat(registry.getNodeMetaModels("mvel")).isNotEmpty();
    assertThat(registry.getNodeMetaModels("drl")).isNotEmpty();
}
```

- [ ] **Step 7: Build and install fork locally**

Run: `mvn clean install -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -DskipTests`

- [ ] **Step 8: Commit fork changes**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: add MetaModelRegistry for extension metamodel discovery

Refs mvel/mvel#529"
```

---

## Batch 2: Multi-module restructure + move nodes and MetaModel (#530)

Restructure MVEL3 as a three-module Maven project, move extension nodes and MetaModel classes from fork.

### Task 2: Create parent POM and restructure as multi-module

**Files:**
- Create: `pom.xml` (new parent POM at repo root — current pom.xml becomes child)
- Modify: current `pom.xml` → becomes `mvel3/pom.xml`
- Create: `mvel3-ast/pom.xml`
- Create: `mvel3-generators/pom.xml`

**Interfaces:**
- Produces: Parent POM with `<modules>` listing mvel3-ast, mvel3-generators, mvel3

- [ ] **Step 1: Rename current module to mvel3 subdirectory**

This is a git operation — move `src/`, current `pom.xml`, and all source directories into a `mvel3/` subdirectory. Update the POM's `<artifactId>` and add `<parent>` reference.

Note: this step requires careful git operations. Use `git mv` for each top-level directory. The current pom.xml becomes mvel3/pom.xml with a parent reference.

- [ ] **Step 2: Create parent POM**

The parent POM at the repo root with `<packaging>pom</packaging>`, shared dependency management, and `<modules>`.

- [ ] **Step 3: Create mvel3-ast module skeleton**

Minimal POM with dependency on `javaparser-core`. Empty src/main/java directory.

- [ ] **Step 4: Create mvel3-generators module skeleton**

Minimal POM with dependencies on `javaparser-core` and `mvel3-ast`. Empty src/main/java directory.

- [ ] **Step 5: Verify multi-module build compiles**

Run: `mvn clean compile`
Expected: all three modules compile (mvel3-ast and mvel3-generators are empty but valid)

- [ ] **Step 6: Commit**

### Task 3: Move extension nodes from fork to mvel3-ast

**Files:**
- Create: 33 files in `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/` (moved from fork)
- Modify: fork's javaparser-core (delete the moved files)

**Interfaces:**
- Produces: Extension node classes compiled in mvel3-ast module, available as dependency

- [ ] **Step 1: Copy extension node source files from fork to mvel3-ast**

Copy all 33 .java files from `/Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/expr/` to `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/`.

- [ ] **Step 2: Verify mvel3-ast compiles with the nodes**

Run: `mvn clean compile -pl mvel3-ast`

Fix any import issues — nodes extend fork base classes (Expression, Statement, etc.) which should be available via javaparser-core dependency.

- [ ] **Step 3: Delete moved files from fork, rebuild and install fork**

Remove the files from fork, rebuild:
Run: `mvn clean install -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -DskipTests`

- [ ] **Step 4: Update mvel3 module to depend on mvel3-ast**

Add `<dependency>` on `mvel3-ast` to the main module's POM.

- [ ] **Step 5: Verify full build**

Run: `mvn clean test`
Expected: all tests pass — the main module gets extension nodes from mvel3-ast instead of fork JAR.

- [ ] **Step 6: Commit both repos**

### Task 4: Move MvelMetaModel/DrlMetaModel from fork to mvel3-ast

**Files:**
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java`
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/DrlMetaModel.java`
- Create: individual MetaModel classes for each node (e.g., `BigDecimalLiteralExprMetaModel.java`)
- Modify: fork (delete moved MetaModel files)

**Interfaces:**
- Produces: MetaModel classes in mvel3-ast, registered via MetaModelRegistry

- [ ] **Step 1: Copy MvelMetaModel + DrlMetaModel and individual node MetaModel classes from fork**

The MetaModel classes reference per-node MetaModel classes (e.g., `BigDecimalLiteralExprMetaModel`). These are defined on `JavaParserMetaModel` as static fields in the fork. They need to move too.

- [ ] **Step 2: Update MetaModel classes to work from mvel3-ast**

Adapt references: instead of static import from `JavaParserMetaModel`, use `MetaModelRegistry` or direct references.

- [ ] **Step 3: Verify mvel3-ast compiles**

Run: `mvn clean compile -pl mvel3-ast`

- [ ] **Step 4: Delete moved MetaModel files from fork, rebuild fork**

Run: `mvn clean install -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -DskipTests`

- [ ] **Step 5: Verify full build**

Run: `mvn clean test`

- [ ] **Step 6: Commit both repos**

---

## Batch 3: Move generators and wire build-time generation (#532)

### Task 5: Move existing generators to mvel3-generators module

**Files:**
- Move: `mvel3/src/main/java/org/mvel3/generator/*.java` → `mvel3-generators/src/main/java/org/mvel3/generator/`
- Move: `mvel3/src/test/java/org/mvel3/generator/*.java` → `mvel3-generators/src/test/java/org/mvel3/generator/`

**Interfaces:**
- Produces: All generator classes compiled in mvel3-generators module

- [ ] **Step 1: Move generator source and test files to mvel3-generators**

Use `ide_move_file` for each file (or git mv if IDE MCP unavailable for cross-module moves).

- [ ] **Step 2: Update mvel3-generators POM dependencies**

Must depend on `mvel3-ast` (for MetaModel classes) and `javaparser-core` (for JavaParser API).

- [ ] **Step 3: Verify mvel3-generators compiles and tests pass**

Run: `mvn clean test -pl mvel3-generators`

- [ ] **Step 4: Update main module to depend on mvel3-generators**

Add `<dependency>` on `mvel3-generators` to the main module's POM.

- [ ] **Step 5: Verify full build**

Run: `mvn clean test`

- [ ] **Step 6: Commit**

### Task 6: Port ExtensionVisitorClassGenerator and ExtensionTypeCastingGenerator

**Files:**
- Create: `mvel3-generators/src/main/java/org/mvel3/generator/ExtensionVisitorClassGenerator.java`
- Create: `mvel3-generators/src/main/java/org/mvel3/generator/ExtensionTypeCastingGenerator.java`
- Modify: `mvel3-generators/src/main/java/org/mvel3/generator/ExtensionGenerator.java` (add outputSourceRoot)
- Modify: `mvel3-generators/src/main/java/org/mvel3/generator/ExtensionGeneratorRunner.java` (add new generators)
- Test: `mvel3-generators/src/test/java/org/mvel3/generator/ExtensionVisitorClassGeneratorTest.java`
- Test: `mvel3-generators/src/test/java/org/mvel3/generator/ExtensionTypeCastingGeneratorTest.java`

**Interfaces:**
- Consumes: `ExtensionGenerator` base class, `BaseNodeMetaModel`, `MvelMetaModel`, `DrlMetaModel`
- Produces: `ExtensionVisitorClassGenerator.generate()`, `ExtensionTypeCastingGenerator.generate()`

- [ ] **Step 1: Add outputSourceRoot to ExtensionGenerator**

```java
protected final SourceRoot outputSourceRoot;

protected ExtensionGenerator(SourceRoot sourceRoot) {
    this(sourceRoot, sourceRoot);
}

protected ExtensionGenerator(SourceRoot sourceRoot, SourceRoot outputSourceRoot) {
    this.sourceRoot = sourceRoot;
    this.outputSourceRoot = outputSourceRoot;
}
```

- [ ] **Step 2: Write test for ExtensionTypeCastingGenerator**

Test that the generator produces a utility class with `isXxx()`, `asXxx()`, `toXxx()`, `ifXxx()` methods for each concrete extension node.

- [ ] **Step 3: Port ExtensionTypeCastingGenerator from fork, adapt to ExtensionGenerator base**

Adapt from `com.github.javaparser.generator.Generator` to `org.mvel3.generator.ExtensionGenerator`. Use `outputSourceRoot` for file creation.

- [ ] **Step 4: Write test for ExtensionVisitorClassGenerator**

Test that the generator produces the expected set of 10 visitor classes (interface, clone, adapter, equals, hashcode, modifier, etc.) for a given prefix and node list.

- [ ] **Step 5: Port ExtensionVisitorClassGenerator from fork, adapt to ExtensionGenerator base**

Largest generator (~470 lines). Port all 10 `generate*` methods. Adapt constructors and output to use `outputSourceRoot`.

- [ ] **Step 6: Update ExtensionGeneratorRunner to call new generators**

Add output SourceRoot parameter. Wire VisitorClassGenerator for both MVEL (prefix="Mvel", parentPrefix="") and DRL (prefix="Drl", parentPrefix="Mvel") layers. Wire TypeCastingGenerator for both layers.

- [ ] **Step 7: Verify generators produce correct output**

Run generators manually against a temp directory, compare output to hand-written visitor files.

- [ ] **Step 8: Commit**

### Task 7: Wire build-time generation and delete hand-written visitors

**Files:**
- Modify: `mvel3/pom.xml` (add exec-maven-plugin, update build-helper)
- Modify: `mvel3-generators/src/main/java/org/mvel3/generator/ExtensionGeneratorRunner.java` (add incremental generation)
- Delete: 20 hand-written visitor files from `mvel3/src/main/java/org/mvel3/parser/ast/visitor/`

**Interfaces:**
- Consumes: ExtensionGeneratorRunner.main(sourceRoot, outputRoot)

- [ ] **Step 1: Add incremental generation to ExtensionGeneratorRunner**

Implement `.generator-state` file with generation timestamp and output file list. Check input file timestamps (generator classes, fork JAR, extension node sources) against generation timestamp. Skip if all inputs are older.

- [ ] **Step 2: Add exec-maven-plugin to main module POM**

Bind to `generate-sources` phase. Run `ExtensionGeneratorRunner` with args: `src/main/java` (input), `target/generated-sources/extension-generators` (output).

- [ ] **Step 3: Add target/generated-sources/extension-generators to build-helper**

Update the existing `build-helper-maven-plugin` configuration to include the new generated source directory.

- [ ] **Step 4: Verify build-time generation works**

Run: `mvn clean compile -pl mvel3`
Expected: visitors generated in `target/generated-sources/extension-generators/`

- [ ] **Step 5: Diff generated visitors against hand-written**

Compare generated output to existing hand-written files. Fix any semantic differences in the generators.

- [ ] **Step 6: Delete hand-written visitor files**

Remove all 20 Mvel*/Drl* visitor files from `mvel3/src/main/java/org/mvel3/parser/ast/visitor/` (keeping non-visitor files like `MvelExpressions.java`, `DrlExpressions.java`).

- [ ] **Step 7: Delete fork's ExtensionNodeMethodsGenerator**

Already in MVEL3 — remove duplicate from fork, rebuild fork:
Run: `mvn clean install -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -DskipTests`

- [ ] **Step 8: Full validation**

Run: `mvn clean test`
Expected: all tests pass — generated visitors are behaviorally equivalent.

- [ ] **Step 9: Test incremental generation**

Run: `mvn compile -pl mvel3` (second time, no clean)
Expected: "Extension generators: up to date, skipping." in output

- [ ] **Step 10: Commit**

---

## References

- [2026-12-05-move-extension-generators-design.md] — design spec
- `ExtensionTypeCastingGenerator.java` (fork: `javaparser-core-generators/.../core/node/`)
- `ExtensionVisitorClassGenerator.java` (fork: `javaparser-core-generators/.../core/visitor/`)
- `ExtensionGenerator.java` (MVEL3: `org.mvel3.generator`)
- `ExtensionGeneratorRunner.java` (MVEL3: `org.mvel3.generator`)
- `MvelMetaModel.java` (fork: `com.github.javaparser.metamodel`)
- `DrlMetaModel.java` (fork: `com.github.javaparser.metamodel`)
- GitHub #526 — Epic: Minimise javaparser-mvel fork diff
- GitHub #529 — MetaModel extension factory
- GitHub #530 — Move MvelMetaModel/DrlMetaModel
- GitHub #532 — Move extension generators
