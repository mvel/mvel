# Generator Extension Mode Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #511 — Generator extension mode: produce MVEL visitors/metamodel as extension classes
**Issue group:** #511

**Goal:** Teach MetaModelGenerator and CoreGenerator in the javaparser-mvel fork to produce layered extension classes (MvelGenericVisitor extends GenericVisitor, MvelCloneVisitor extends CloneVisitor, etc.) instead of modifying base JavaParser files. Three-layer architecture: Base → MVEL → DRL.

**Architecture:** MVEL nodes move from `ALL_NODE_CLASSES` to a separate `MVEL_NODE_CLASSES` list. The generators gain an extension mode that produces new extension classes and converts base visitor interface methods from abstract to default (throwing). This was spike-validated on branch `spike/511-extension-mode` (commit `03c281ec3`). DRL nodes get their own `DRL_NODE_CLASSES` list and a second extension layer extending the MVEL layer.

**Tech Stack:** Java 17, JavaParser (AST manipulation), Maven, JUnit 5

**All work is in the javaparser-mvel fork** at `/Users/mdproctor/dev/javaparser-mvel`. References to files below are relative to that root unless stated otherwise.

## Global Constraints

- JDK 17+ required
- Maven 3.8.7+
- Must pass full `mvn compile -DskipTests` after each batch
- Generators are run via `run_core_metamodel_generator.sh` then `run_core_generators.sh`
- Generated code is committed (not gitignored) — generator output IS the deliverable
- The javaparser-mvel fork must `mvn clean install` successfully so MVEL3 can depend on it

---

## Batch 1: Extension Configuration and Node List Split

After this batch: MetaModelGenerator has separate MVEL_NODE_CLASSES and DRL_NODE_CLASSES lists alongside the base ALL_NODE_CLASSES. An `ExtensionConfig` record parameterises the extension mode. No generated output changes yet.

### Task 1: Create ExtensionConfig record and split node lists in MetaModelGenerator

**Files:**
- Create: `javaparser-core-metamodel-generator/src/main/java/com/github/javaparser/generator/metamodel/ExtensionConfig.java`
- Modify: `javaparser-core-metamodel-generator/src/main/java/com/github/javaparser/generator/metamodel/MetaModelGenerator.java:58-231`
- Test: `javaparser-core-metamodel-generator/src/test/java/com/github/javaparser/generator/metamodel/ExtensionConfigTest.java`

**Interfaces:**
- Produces: `ExtensionConfig` record with fields: `String prefix`, `List<Class<? extends Node>> nodeClasses`, `String parentMetaModelClass`, `String outputPackage`
- Produces: `MetaModelGenerator.MVEL_NODE_CLASSES` — static list of ~26 MVEL node classes
- Produces: `MetaModelGenerator.DRL_NODE_CLASSES` — static list of ~6 DRL node classes
- Produces: `MetaModelGenerator.ALL_NODE_CLASSES` — base JavaParser nodes only (MVEL+DRL removed)

- [ ] **Step 1: Write failing test for ExtensionConfig**

```java
// ExtensionConfigTest.java
package com.github.javaparser.generator.metamodel;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import com.github.javaparser.ast.Node;

class ExtensionConfigTest {

    @Test
    void configHoldsRequiredFields() {
        ExtensionConfig config = new ExtensionConfig(
            "Mvel",
            List.of(),
            "JavaParserMetaModel",
            "org.mvel3.parser.ast.visitor"
        );
        assertEquals("Mvel", config.prefix());
        assertEquals("JavaParserMetaModel", config.parentMetaModelClass());
        assertEquals("org.mvel3.parser.ast.visitor", config.outputPackage());
    }

    @Test
    void chainedConfigPointsToParent() {
        ExtensionConfig mvel = new ExtensionConfig(
            "Mvel", List.of(), "JavaParserMetaModel", "org.mvel3.parser.ast.visitor"
        );
        ExtensionConfig drl = new ExtensionConfig(
            "Drl", List.of(), "MvelMetaModel", "org.mvel3.parser.ast.visitor"
        );
        assertEquals("MvelMetaModel", drl.parentMetaModelClass());
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-metamodel-generator test -Dtest=ExtensionConfigTest -q`
Expected: FAIL — class not found

- [ ] **Step 3: Create ExtensionConfig record**

```java
// ExtensionConfig.java
package com.github.javaparser.generator.metamodel;

import com.github.javaparser.ast.Node;
import java.util.List;

public record ExtensionConfig(
    String prefix,
    List<Class<? extends Node>> nodeClasses,
    String parentMetaModelClass,
    String outputPackage
) {}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-metamodel-generator test -Dtest=ExtensionConfigTest -q`
Expected: PASS

- [ ] **Step 5: Split MVEL and DRL nodes out of ALL_NODE_CLASSES**

In `MetaModelGenerator.java`, extract the MVEL nodes (lines 199-223) into a new `MVEL_NODE_CLASSES` static list, and the DRL nodes (lines 224-229) into `DRL_NODE_CLASSES`. Remove them from `ALL_NODE_CLASSES`. Use `ide_replace_member` for the existing list and `ide_insert_member` for the new lists.

MVEL_NODE_CLASSES contains:
```
InlineCastExpr, FullyQualifiedInlineCastExpr, BigDecimalLiteralExpr, BigIntegerLiteralExpr,
DrlNameExpr, DrlxExpression, HalfBinaryExpr, PointFreeExpr, HalfPointFreeExpr,
ListCreationLiteralExpression, ListCreationLiteralExpressionElement,
MapCreationLiteralExpression, MapCreationLiteralExpressionKeyValuePair,
NullSafeFieldAccessExpr, NullSafeMethodCallExpr,
TemporalChunkExpr, TemporalLiteralChunkExpr, TemporalLiteralExpr, TemporalLiteralInfiniteChunkExpr,
AbstractContextStatement, ModifyStatement, WithStatement,
OOPathChunk, OOPathExpr
```

DRL_NODE_CLASSES contains:
```
RuleItem, RulePattern, RuleJoinedPatterns, RuleConsequence, RuleBody, RuleDeclaration
```

Note: `CompactWithExpression` and `InfixOperatorExpr` are NOT in the current `ALL_NODE_CLASSES` (they were hand-written). They should be added to `MVEL_NODE_CLASSES` once they go through the generator pipeline (#510).

- [ ] **Step 6: Verify the project still compiles (generators not yet run in extension mode)**

At this point, the MVEL/DRL nodes are removed from `ALL_NODE_CLASSES` but nothing consumes the new lists yet. The generators still run on `ALL_NODE_CLASSES` only, so running `run_core_metamodel_generator.sh` would produce a JavaParserMetaModel WITHOUT MVEL nodes, which will break compilation.

**Do NOT run the generators yet.** Just verify the generator module itself compiles:

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-metamodel-generator compile -DskipTests -q`
Expected: Compiles successfully

- [ ] **Step 7: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: create ExtensionConfig and split MVEL/DRL node lists

Extract MVEL nodes (~24) and DRL nodes (~6) from ALL_NODE_CLASSES into
separate MVEL_NODE_CLASSES and DRL_NODE_CLASSES lists. Add ExtensionConfig
record to parameterise the extension generation mode.

Refs mvel/mvel#511"
```

---

## Batch 2: Extension VisitorGenerator — Default Methods on Base Interfaces

After this batch: A new `ExtensionVisitorGenerator` can generate default methods on GenericVisitor/VoidVisitor for extension nodes. Running it converts MVEL visit methods from abstract to default (throwing).

### Task 2: Create ExtensionVisitorGenerator for default methods on base interfaces

**Files:**
- Create: `javaparser-core-generators/src/main/java/com/github/javaparser/generator/ExtensionVisitorGenerator.java`
- Test: `javaparser-core-generators/src/test/java/com/github/javaparser/generator/ExtensionVisitorGeneratorTest.java`

**Interfaces:**
- Consumes: `ExtensionConfig` from Task 1
- Consumes: `VisitorGenerator` base class (extends it)
- Produces: `ExtensionVisitorGenerator` — given a base visitor interface (GenericVisitor/VoidVisitor) and a list of extension nodes, converts their visit methods from abstract to `default` methods that throw `UnsupportedOperationException`

- [ ] **Step 1: Write failing test**

```java
// ExtensionVisitorGeneratorTest.java
package com.github.javaparser.generator;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ExtensionVisitorGeneratorTest {

    @Test
    void generatorClassExists() {
        assertDoesNotThrow(() -> Class.forName(
            "com.github.javaparser.generator.ExtensionVisitorGenerator"));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-generators test -Dtest=ExtensionVisitorGeneratorTest -q`
Expected: FAIL — class not found

- [ ] **Step 3: Implement ExtensionVisitorGenerator**

The key insight: this generator does NOT create new files. It modifies an EXISTING visitor interface (GenericVisitor or VoidVisitor) by converting abstract visit methods for extension nodes into default methods.

```java
package com.github.javaparser.generator;

import static com.github.javaparser.ast.Modifier.Keyword.DEFAULT;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Log;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class ExtensionVisitorGenerator extends Generator {
    private final String pkg;
    private final String visitorClassName;
    private final String returnType;
    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionVisitorGenerator(
            SourceRoot sourceRoot,
            String pkg,
            String visitorClassName,
            String returnType,
            List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.pkg = pkg;
        this.visitorClassName = visitorClassName;
        this.returnType = returnType;
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        Log.info("Running %s for %s", () -> getClass().getSimpleName(), () -> visitorClassName);

        final CompilationUnit compilationUnit = sourceRoot
                .tryToParse(pkg, visitorClassName + ".java")
                .getResult()
                .get();

        final ClassOrInterfaceDeclaration visitorClass = compilationUnit
                .getInterfaceByName(visitorClassName)
                .orElseGet(() -> compilationUnit.getClassByName(visitorClassName).get());

        Set<String> extensionTypeNames = extensionNodes.stream()
                .filter(n -> !n.isAbstract())
                .map(BaseNodeMetaModel::getTypeName)
                .collect(Collectors.toSet());

        visitorClass.getMethods().stream()
                .filter(m -> "visit".equals(m.getNameAsString()))
                .filter(m -> extensionTypeNames.contains(
                        m.getParameter(0).getType().toString()))
                .forEach(m -> convertToDefault(m));
    }

    private void convertToDefault(MethodDeclaration method) {
        method.setDefault(true);
        BlockStmt body = new BlockStmt();
        body.addStatement(
            "throw new UnsupportedOperationException(\"Requires extension visitor\");");
        method.setBody(body);
        if ("void".equals(returnType)) {
            // void visitors: default body is throw
        } else {
            // generic visitors: default body is throw (return not needed after throw)
        }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-generators test -Dtest=ExtensionVisitorGeneratorTest -q`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: add ExtensionVisitorGenerator for default methods on base interfaces

Converts abstract visit methods for extension nodes into default methods
that throw UnsupportedOperationException. This allows base visitor
implementations to inherit the defaults without modification.

Refs mvel/mvel#511"
```

### Task 3: Create ExtensionClassVisitorGenerator for new extension visitor classes

**Files:**
- Create: `javaparser-core-generators/src/main/java/com/github/javaparser/generator/ExtensionClassVisitorGenerator.java`
- Test: `javaparser-core-generators/src/test/java/com/github/javaparser/generator/ExtensionClassVisitorGeneratorTest.java`

**Interfaces:**
- Consumes: `ExtensionConfig` from Task 1
- Produces: `ExtensionClassVisitorGenerator` — creates a new visitor class (e.g. `MvelCloneVisitor extends CloneVisitor`) with visit methods for extension nodes only. Each concrete visitor generator subclass (CloneVisitorGenerator, EqualsVisitorGenerator, etc.) can be used through this to produce the extension class.

This generator handles visitor IMPLEMENTATIONS (CloneVisitor, EqualsVisitor, HashCodeVisitor, ModifierVisitor, all adapters). It creates a NEW file containing a class that extends the base visitor and overrides visit methods for extension nodes.

- [ ] **Step 1: Write failing test**

```java
// ExtensionClassVisitorGeneratorTest.java
package com.github.javaparser.generator;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ExtensionClassVisitorGeneratorTest {

    @Test
    void generatorClassExists() {
        assertDoesNotThrow(() -> Class.forName(
            "com.github.javaparser.generator.ExtensionClassVisitorGenerator"));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-generators test -Dtest=ExtensionClassVisitorGeneratorTest -q`
Expected: FAIL

- [ ] **Step 3: Implement ExtensionClassVisitorGenerator**

This is the more complex generator. It needs to:
1. Create a new CompilationUnit for the extension class
2. Declare the class extending the base visitor
3. For each extension node, generate the visit method body (using the same logic as the original visitor generator — clone logic for CloneVisitor, equals logic for EqualsVisitor, etc.)
4. Save to the extension output package

The key design: each original `VisitorGenerator` subclass (CloneVisitorGenerator, EqualsVisitorGenerator, etc.) has a `generateVisitMethodBody()` method. The extension generator delegates to these for the method body logic, but writes to a new class instead of the existing one.

```java
package com.github.javaparser.generator;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.MarkerAnnotationExpr;
import com.github.javaparser.ast.expr.Name;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Log;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;
import java.util.function.BiConsumer;

public class ExtensionClassVisitorGenerator extends Generator {
    private final String outputPkg;
    private final String extensionClassName;
    private final String baseClassName;
    private final String basePkg;
    private final String returnType;
    private final String argumentType;
    private final List<BaseNodeMetaModel> extensionNodes;
    private final BiConsumer<MethodDeclaration, BaseNodeMetaModel> bodyGenerator;

    public ExtensionClassVisitorGenerator(
            SourceRoot sourceRoot,
            String outputPkg,
            String extensionClassName,
            String basePkg,
            String baseClassName,
            String returnType,
            String argumentType,
            List<BaseNodeMetaModel> extensionNodes,
            BiConsumer<MethodDeclaration, BaseNodeMetaModel> bodyGenerator) {
        super(sourceRoot);
        this.outputPkg = outputPkg;
        this.extensionClassName = extensionClassName;
        this.basePkg = basePkg;
        this.baseClassName = baseClassName;
        this.returnType = returnType;
        this.argumentType = argumentType;
        this.extensionNodes = extensionNodes;
        this.bodyGenerator = bodyGenerator;
    }

    @Override
    public void generate() throws Exception {
        Log.info("Generating extension class %s extends %s",
            () -> extensionClassName, () -> baseClassName);

        CompilationUnit cu = new CompilationUnit(outputPkg);
        cu.addImport(basePkg + "." + baseClassName);

        ClassOrInterfaceDeclaration extensionClass = cu.addClass(extensionClassName);
        extensionClass.addExtendedType(baseClassName);
        annotateGenerated(extensionClass);

        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;

            cu.addImport(node.getPackageName() + "." + node.getTypeName());

            MethodDeclaration visitMethod = extensionClass
                    .addMethod("visit")
                    .addModifier(Modifier.Keyword.PUBLIC)
                    .addAnnotation(new MarkerAnnotationExpr(new Name("Override")))
                    .addParameter(node.getTypeNameGenerified(), "n")
                    .addParameter(argumentType, "arg")
                    .setType(returnType);

            bodyGenerator.accept(visitMethod, node);
        }

        sourceRoot.add(outputPkg, extensionClassName + ".java", cu);
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-generators test -Dtest=ExtensionClassVisitorGeneratorTest -q`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: add ExtensionClassVisitorGenerator for extension visitor classes

Creates new visitor classes (e.g. MvelCloneVisitor extends CloneVisitor)
with visit methods for extension nodes only. Uses a body generator
function to delegate method body creation to the original visitor
generator logic.

Refs mvel/mvel#511"
```

---

## Batch 3: Wire Extension Generators into CoreGenerator

After this batch: `CoreGenerator` has an `--extension` mode. Running `run_core_generators.sh --extension mvel` produces MvelGenericVisitor, MvelCloneVisitor, etc. and converts base interface methods to defaults.

### Task 4: Add extension mode to CoreGenerator

**Files:**
- Modify: `javaparser-core-generators/src/main/java/com/github/javaparser/generator/core/CoreGenerator.java:50-103`

**Interfaces:**
- Consumes: `ExtensionVisitorGenerator` from Task 2
- Consumes: `ExtensionClassVisitorGenerator` from Task 3
- Consumes: `MetaModelGenerator.MVEL_NODE_CLASSES`, `MetaModelGenerator.DRL_NODE_CLASSES` from Task 1
- Produces: `CoreGenerator.runExtension(SourceRoot, ExtensionConfig)` — runs all visitor generators in extension mode for the given config

- [ ] **Step 1: Add `runExtension` method to CoreGenerator**

Add a new method `runExtension(SourceRoot sourceRoot, ExtensionConfig config)` that:
1. Calls `ExtensionVisitorGenerator` to convert GenericVisitor and VoidVisitor methods to defaults
2. Calls `ExtensionClassVisitorGenerator` for each of the 15 visitor implementations, creating the extension class

Use `ide_insert_member` to add the method.

The method body delegates to each existing visitor generator's body-generation logic. For example, to generate `MvelCloneVisitor`:

```java
new ExtensionClassVisitorGenerator(
    sourceRoot,
    config.outputPackage(),
    config.prefix() + "CloneVisitor",
    "com.github.javaparser.ast.visitor",
    "CloneVisitor",
    "Visitable", "Object",
    extensionNodeMetaModels,
    (method, node) -> new CloneVisitorGenerator(sourceRoot)
        .generateVisitMethodBodyPublic(node, method, null)
).generate();
```

This requires exposing `generateVisitMethodBody` from each VisitorGenerator subclass. Currently it's `protected`. Add a `public` delegating method `generateVisitMethodBodyPublic` to `VisitorGenerator` base.

- [ ] **Step 2: Expose generateVisitMethodBody via public delegate on VisitorGenerator**

Add to `VisitorGenerator.java`:

```java
public void generateVisitMethodBodyPublic(
        BaseNodeMetaModel node, MethodDeclaration visitMethod, CompilationUnit compilationUnit) {
    generateVisitMethodBody(node, visitMethod, compilationUnit);
}
```

Use `ide_insert_member`.

- [ ] **Step 3: Update CoreGenerator.main() to accept --extension flag**

Modify `main()` to accept an optional second argument `--extension mvel` or `--extension drl`. When present, call `runExtension()` after the standard `run()`.

```java
public static void main(String[] args) throws Exception {
    if (args.length < 1) {
        throw new RuntimeException("Need at least 1 parameter: the JavaParser source checkout root directory.");
    }
    // ... existing setup ...

    new CoreGenerator().run(sourceRoot, generatedJavaCcSourceRoot);

    if (args.length >= 3 && "--extension".equals(args[1])) {
        String extensionName = args[2];
        // resolve ExtensionConfig from name, run extension generators
    }

    sourceRoot.saveAll();
}
```

- [ ] **Step 4: Verify generator module compiles**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-generators compile -DskipTests -q`
Expected: Compiles successfully

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: wire extension generators into CoreGenerator

Add --extension flag to CoreGenerator.main(). When invoked, runs
ExtensionVisitorGenerator (defaults on base interfaces) and
ExtensionClassVisitorGenerator (new extension classes) for all 15
visitor types. Expose generateVisitMethodBody as public delegate.

Refs mvel/mvel#511"
```

### Task 5: Add extension mode to MetaModelGenerator

**Files:**
- Modify: `javaparser-core-metamodel-generator/src/main/java/com/github/javaparser/generator/metamodel/MetaModelGenerator.java:257-310`

**Interfaces:**
- Consumes: `ExtensionConfig` from Task 1
- Consumes: `MetaModelGenerator.MVEL_NODE_CLASSES`, `DRL_NODE_CLASSES` from Task 1
- Produces: `MetaModelGenerator.generateExtension(ExtensionConfig)` — generates `MvelMetaModel extends JavaParserMetaModel` with only MVEL node registrations

- [ ] **Step 1: Add generateExtension method**

Add a method that generates a new MetaModel class (e.g. `MvelMetaModel`) in the extension output package. It extends the parent MetaModel and registers only the extension nodes. Use the same `NodeMetaModelGenerator` for per-node metamodel class generation.

- [ ] **Step 2: Update MetaModelGenerator.main() to accept --extension flag**

Same pattern as CoreGenerator — accept `--extension mvel` to run extension generation after the base generation.

- [ ] **Step 3: Verify generator module compiles**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -pl javaparser-core-metamodel-generator compile -DskipTests -q`
Expected: Compiles successfully

- [ ] **Step 4: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: add extension mode to MetaModelGenerator

Generate MvelMetaModel extends JavaParserMetaModel with only MVEL node
registrations. Base JavaParserMetaModel stays unmodified.

Refs mvel/mvel#511"
```

---

## Batch 4: Run MVEL Extension Generation and Verify

After this batch: Running the generators in extension mode produces all MVEL extension files. Base visitor implementations (CloneVisitor, EqualsVisitor, etc.) have their MVEL visit methods removed. The full project compiles.

### Task 6: Run generators in extension mode and verify full compile

**Files:**
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/GenericVisitor.java` (MVEL methods become defaults)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/VoidVisitor.java` (MVEL methods become defaults)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/CloneVisitor.java` (MVEL visit methods removed — inherit defaults)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/EqualsVisitor.java` (same)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/HashCodeVisitor.java` (same)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/ModifierVisitor.java` (same)
- Modified by generator: all adapter classes (same)
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitor.java`
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitor.java`
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelCloneVisitor.java`
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelEqualsVisitor.java`
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelHashCodeVisitor.java`
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelModifierVisitor.java`
- Created by generator: all Mvel*Adapter classes

**Interfaces:**
- Consumes: All generator infrastructure from Tasks 1-5

- [ ] **Step 1: Run the metamodel generator (base only)**

```bash
/Users/mdproctor/dev/javaparser-mvel/run_core_metamodel_generator.sh
```

This regenerates JavaParserMetaModel WITHOUT MVEL nodes (since they're now in MVEL_NODE_CLASSES).

- [ ] **Step 2: Run the core generators (base only)**

```bash
/Users/mdproctor/dev/javaparser-mvel/run_core_generators.sh
```

This regenerates base visitors WITHOUT MVEL visit methods. CloneVisitor, EqualsVisitor, etc. will lose their MVEL implementations.

- [ ] **Step 3: Run the generators in MVEL extension mode**

Run the generators again with the `--extension mvel` flag. This:
1. Converts GenericVisitor/VoidVisitor MVEL methods to defaults
2. Generates all MvelXxxVisitor extension classes
3. Generates MvelMetaModel

- [ ] **Step 4: Verify full project compiles**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml compile -DskipTests -q`
Expected: Compiles successfully

If compilation fails, the most likely causes are:
- Missing imports in generated extension classes
- Node classes referencing the old visitor types
- Symbol solver depending on MVEL visit methods being abstract

Fix any issues before proceeding.

- [ ] **Step 5: Commit all generated output**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: generate MVEL extension visitors and clean base files

Run generators in extension mode. Base visitor implementations no longer
contain MVEL visit methods (inherit throwing defaults). All MVEL visitor
logic lives in generated extension classes:
- MvelGenericVisitor, MvelVoidVisitor (extension interfaces)
- MvelCloneVisitor, MvelEqualsVisitor, etc. (extension implementations)
- MvelMetaModel (extension metamodel)

Refs mvel/mvel#511"
```

---

## Batch 5: TypeCasting Extension and Base Class Cleanup

After this batch: Expression.java and Statement.java no longer contain MVEL isX()/asX() methods. A generated MvelExpressions utility class provides the same API as static methods.

### Task 7: Create ExtensionTypeCastingGenerator and generate MvelExpressions

**Files:**
- Create: `javaparser-core-generators/src/main/java/com/github/javaparser/generator/core/node/ExtensionTypeCastingGenerator.java`
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelExpressions.java`
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/expr/Expression.java` (MVEL isX/asX removed)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/stmt/Statement.java` (same)

**Interfaces:**
- Consumes: `ExtensionConfig`, `MetaModelGenerator.MVEL_NODE_CLASSES` from Task 1
- Produces: `ExtensionTypeCastingGenerator` — generates static utility class `MvelExpressions` with `isX(Expression)`, `asX(Expression)`, `toX(Expression)`, `ifX(Expression, Consumer)` for each MVEL expression node

- [ ] **Step 1: Implement ExtensionTypeCastingGenerator**

```java
package com.github.javaparser.generator.core.node;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.generator.Generator;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;

import static com.github.javaparser.utils.CodeGenerationUtils.f;
import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;

public class ExtensionTypeCastingGenerator extends Generator {
    private final String outputPkg;
    private final String className;
    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionTypeCastingGenerator(
            SourceRoot sourceRoot,
            String outputPkg,
            String className,
            List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.outputPkg = outputPkg;
        this.className = className;
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        CompilationUnit cu = new CompilationUnit(outputPkg);
        cu.addImport("com.github.javaparser.ast.expr.Expression");
        cu.addImport("java.util.Optional");
        cu.addImport("java.util.function.Consumer");
        cu.addImport("static com.github.javaparser.utils.CodeGenerationUtils.f");

        ClassOrInterfaceDeclaration clazz = cu.addClass(className);
        annotateGenerated(clazz);

        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            String typeName = node.getTypeName();
            cu.addImport(node.getPackageName() + "." + typeName);

            clazz.addMember(parseBodyDeclaration(f(
                "public static boolean is%s(Expression expr) { return expr instanceof %s; }",
                typeName, typeName)));
            clazz.addMember(parseBodyDeclaration(f(
                "public static %s as%s(Expression expr) { if (expr instanceof %s) return (%s) expr; throw new IllegalStateException(f(\"%%s is not %s\", expr.getClass().getSimpleName())); }",
                typeName, typeName, typeName, typeName, typeName)));
            clazz.addMember(parseBodyDeclaration(f(
                "public static Optional<%s> to%s(Expression expr) { return expr instanceof %s ? Optional.of((%s) expr) : Optional.empty(); }",
                typeName, typeName, typeName, typeName)));
            clazz.addMember(parseBodyDeclaration(f(
                "public static void if%s(Expression expr, Consumer<%s> action) { if (expr instanceof %s) action.accept((%s) expr); }",
                typeName, typeName, typeName, typeName)));
        }

        sourceRoot.add(outputPkg, className + ".java", cu);
    }
}
```

- [ ] **Step 2: Wire into CoreGenerator.runExtension()**

Add a call to `ExtensionTypeCastingGenerator` in the extension pipeline.

- [ ] **Step 3: Run generators to produce MvelExpressions and clean Expression.java**

The base `TypeCastingGenerator` still runs on `ALL_NODE_CLASSES` (which no longer has MVEL nodes), so it will remove the MVEL isX/asX methods from Expression.java automatically on the next generator run.

- [ ] **Step 4: Verify full project compiles**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml compile -DskipTests -q`

The symbol solver may reference `expr.isInlineCastExpr()` — these calls need updating to `MvelExpressions.isInlineCastExpr(expr)`. Fix any compilation errors.

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: generate MvelExpressions utility and clean base type casting

Expression.java and Statement.java no longer contain MVEL isX/asX methods.
MvelExpressions provides equivalent static methods.

Refs mvel/mvel#511"
```

---

## Batch 6: DRL Extension Layer

After this batch: The DRL extension layer (DrlGenericVisitor extends MvelGenericVisitor, DrlCloneVisitor extends MvelCloneVisitor, etc.) is generated. The three-layer architecture is complete.

### Task 8: Run generators in DRL extension mode

**Files:**
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/GenericVisitor.java` (DRL methods become defaults)
- Modified by generator: `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/VoidVisitor.java` (DRL methods become defaults)
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitor.java` (extends MvelGenericVisitor)
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitor.java` (extends MvelVoidVisitor)
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlCloneVisitor.java` (extends MvelCloneVisitor)
- Created by generator: remaining Drl*Visitor classes
- Created by generator: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlExpressions.java`
- Created by generator: `javaparser-core/src/main/java/com/github/javaparser/metamodel/DrlMetaModel.java` (extends MvelMetaModel)

**Interfaces:**
- Consumes: `MetaModelGenerator.DRL_NODE_CLASSES` from Task 1
- Consumes: MVEL extension layer from Batch 4

- [ ] **Step 1: Run generators in DRL extension mode**

Run generators with `--extension drl`. The DRL config uses:
- prefix: "Drl"
- parentVisitorClass: "MvelCloneVisitor" (not "CloneVisitor")
- parentMetaModel: "MvelMetaModel"

- [ ] **Step 2: Verify the DRL extension classes extend MVEL (not base)**

Check that:
- `DrlGenericVisitor extends MvelGenericVisitor` (not GenericVisitor)
- `DrlCloneVisitor extends MvelCloneVisitor` (not CloneVisitor)
- `DrlMetaModel extends MvelMetaModel` (not JavaParserMetaModel)

- [ ] **Step 3: Verify full project compiles**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml compile -DskipTests -q`
Expected: Compiles successfully

- [ ] **Step 4: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: generate DRL extension layer (DrlGenericVisitor extends MvelGenericVisitor)

Three-layer architecture complete:
- Base JavaParser (unmodified implementations)
- MVEL layer (MvelXxxVisitor extends XxxVisitor)
- DRL layer (DrlXxxVisitor extends MvelXxxVisitor)

Refs mvel/mvel#511"
```

---

## Batch 7: Cleanup and Verification

After this batch: Hand-written Drl visitor files are removed (replaced by generated ones). The fork diff against canonical JavaParser is minimal. Full test suite passes.

### Task 9: Remove hand-written Drl visitors and verify

**Files:**
- Delete: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitor.java` (replaced by generated)
- Delete: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitor.java` (replaced by generated)
- Delete: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlCloneVisitor.java` (replaced by generated)
- Delete: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorAdapter.java` (replaced by generated)
- Delete: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorWithDefaults.java` (replaced by generated)

**Interfaces:**
- Consumes: Generated Drl* visitors from Task 8 (should have identical or improved API)

- [ ] **Step 1: Verify generated Drl visitors have same visit methods as hand-written ones**

Compare the generated `DrlGenericVisitor` with the old hand-written version. The generated one should have all the same `visit()` method signatures. It may also extend `MvelGenericVisitor` instead of `GenericVisitor` directly — that's the improvement.

- [ ] **Step 2: Remove hand-written Drl visitor files**

Use `ide_refactor_safe_delete` for each file. If safe delete reports usages, they should point to the generated replacements (same class name, same package).

If the generated files have different names (MvelXxx vs DrlXxx for MVEL nodes), update consumers to use the new names.

- [ ] **Step 3: Verify full project compiles and tests pass**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml clean install -DskipTests -q`
Expected: Compiles and installs successfully

Then run the full test suite:
Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml test -q`

- [ ] **Step 4: Verify fork diff is minimal**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel diff --stat <upstream-tag>..HEAD -- javaparser-core/src/main/java/com/github/javaparser/
```

The diff for `com/github/javaparser/` files should be dramatically smaller than before. The bulk of changes should now be in `org/mvel3/` (new extension files).

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "chore: remove hand-written Drl visitors (replaced by generated)

Hand-written DrlGenericVisitor, DrlVoidVisitor, DrlCloneVisitor,
DrlVoidVisitorAdapter, DrlGenericVisitorWithDefaults are replaced by
generated extension classes. Fork diff against canonical JavaParser
is now minimal.

Refs mvel/mvel#511"
```

### Task 10: Rebuild MVEL3 against the updated javaparser-mvel fork

**Files:**
- No file changes in this task — just verification

- [ ] **Step 1: Install the updated javaparser-mvel fork**

Run: `/Users/mdproctor/dev/javaparser-mvel/mvnw -f /Users/mdproctor/dev/javaparser-mvel/pom.xml clean install -DskipTests -q`

- [ ] **Step 2: Build MVEL3 against the new fork**

Run: `/Users/mdproctor/dev/mvel/mvnw -f /Users/mdproctor/dev/mvel/pom.xml compile -DskipTests -q`

If MVEL3 fails to compile, the most likely causes are:
- `VariableAnalyser` extends `DrlVoidVisitorAdapter` → needs to extend `MvelVoidVisitorAdapter`
- `MVELPrintVisitor` implements `DrlVoidVisitor` → needs to implement `MvelVoidVisitor`
- Uses of `expr.isInlineCastExpr()` → needs `MvelExpressions.isInlineCastExpr(expr)`

These consumer updates are a follow-up issue, not part of the generator work.

- [ ] **Step 3: Commit (if any MVEL3 changes needed)**

```bash
git -C /Users/mdproctor/dev/mvel add -A
git -C /Users/mdproctor/dev/mvel commit -m "fix: update consumers for new Mvel visitor names

Switch from DrlVoidVisitorAdapter to MvelVoidVisitorAdapter and
DrlVoidVisitor to MvelVoidVisitor after generator extension mode.

Refs #511"
```

---

## References

- [2026-12-04-generator-extension-mode-design.md] — design spec this plan implements
- [decisions.md] — 9 design decisions captured during brainstorming
- [MetaModelGenerator.java:58-231] — ALL_NODE_CLASSES list, MVEL nodes at lines 199-229
- [CoreGenerator.java:72-102] — run() method orchestrating all generators
- [VisitorGenerator.java:42-112] — base class for visitor generation
- [Generator.java:41-131] — abstract base with utility methods
- [GenericVisitorAdapterGenerator.java] — example visitor generator pattern
- [CloneVisitorGenerator.java] — clone logic generation
- [TypeCastingGenerator.java] — isX/asX generation into base classes
- [AcceptGenerator.java] — accept() method generation (no changes needed)
- [DrlGenericVisitor.java] — existing hand-written extension pattern (proof of concept)
- [spike/511-extension-mode branch, commit 03c281ec3] — spike validating default methods approach
- GitHub #511 — focal issue
- GitHub #507 — investigation that established the extension model
- GitHub #510 — InfixOperatorExpr generator registration (prerequisite)
