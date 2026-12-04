# Remove MVEL/DRL from ALL_NODE_CLASSES — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #515 — Remove MVEL/DRL nodes from ALL_NODE_CLASSES — generate extension metamodels
**Issue group:** #515

**Goal:** Remove MVEL/DRL nodes from `ALL_NODE_CLASSES` so base JavaParser files have zero MVEL diff (except GenericVisitor/VoidVisitor defaults). Generate standalone `MvelMetaModel`/`DrlMetaModel` and `MvelExpressions`/`DrlExpressions` as replacements.

**Architecture:** Extend MetaModelGenerator with `generateExtensionMetaModel()` to produce standalone static-registry metamodel classes. Create `ExtensionTypeCastingGenerator` to produce static utility classes replacing instance `isX()/asX()` methods. Update CoreGenerator to resolve extension nodes from extension metamodels instead of base JavaParserMetaModel.

**Tech Stack:** Java 17, JavaParser (fork), ANTLR4, Maven

## Global Constraints

- All generator changes are in javaparser-mvel (`/Users/mdproctor/dev/javaparser-mvel`)
- Consumer migration is in mvel (`/Users/mdproctor/dev/mvel`)
- javaparser-mvel must be built and installed (`mvn clean install`) before mvel can compile against it
- Extension metamodel classes live in `com.github.javaparser.metamodel` (same package as base) for package-private access to per-node MetaModel constructors
- `JavaParserMetaModel` is `final` with `private` constructor — extension metamodels are standalone classes, NOT subclasses
- Build scripts: `run_core_metamodel_generator.sh` then `run_core_generators.sh`

---

## Batch 1: Generator Infrastructure (javaparser-mvel)

### Task 1: Update Node Lists in MetaModelGenerator

**Files:**
- Modify: `javaparser-core-metamodel-generator/src/main/java/com/github/javaparser/generator/metamodel/MetaModelGenerator.java:199-261`

**Interfaces:**
- Consumes: nothing
- Produces: `ALL_NODE_CLASSES` without MVEL/DRL entries; `MVEL_NODE_CLASSES` with InfixOperatorExpr and CompactWithExpression added

- [ ] **Step 1: Remove MVEL/DRL entries from ALL_NODE_CLASSES**

In `MetaModelGenerator.java`, delete lines 199-231 (the comment and all 30 `org.mvel3` `add()` calls). The list should end after the `ModuleUsesDirective` entry at line 197.

Remove this block:
```java
            // MVEL3 + DRL nodes — still in ALL_NODE_CLASSES for metamodel registration.
            // MVEL_NODE_CLASSES and DRL_NODE_CLASSES control extension visitor generation.
            add(org.mvel3.parser.ast.expr.InlineCastExpr.class);
            add(org.mvel3.parser.ast.expr.FullyQualifiedInlineCastExpr.class);
            add(org.mvel3.parser.ast.expr.BigDecimalLiteralExpr.class);
            add(org.mvel3.parser.ast.expr.BigIntegerLiteralExpr.class);
            add(org.mvel3.parser.ast.expr.DrlNameExpr.class);
            add(org.mvel3.parser.ast.expr.DrlxExpression.class);
            add(org.mvel3.parser.ast.expr.HalfBinaryExpr.class);
            add(org.mvel3.parser.ast.expr.PointFreeExpr.class);
            add(org.mvel3.parser.ast.expr.HalfPointFreeExpr.class);
            add(org.mvel3.parser.ast.expr.ListCreationLiteralExpression.class);
            add(org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement.class);
            add(org.mvel3.parser.ast.expr.MapCreationLiteralExpression.class);
            add(org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair.class);
            add(org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr.class);
            add(org.mvel3.parser.ast.expr.NullSafeMethodCallExpr.class);
            add(org.mvel3.parser.ast.expr.TemporalChunkExpr.class);
            add(org.mvel3.parser.ast.expr.TemporalLiteralChunkExpr.class);
            add(org.mvel3.parser.ast.expr.TemporalLiteralExpr.class);
            add(org.mvel3.parser.ast.expr.TemporalLiteralInfiniteChunkExpr.class);
            add(org.mvel3.parser.ast.expr.AbstractContextStatement.class);
            add(org.mvel3.parser.ast.expr.ModifyStatement.class);
            add(org.mvel3.parser.ast.expr.WithStatement.class);
            add(org.mvel3.parser.ast.expr.OOPathChunk.class);
            add(org.mvel3.parser.ast.expr.OOPathExpr.class);
            add(org.mvel3.parser.ast.expr.RuleItem.class);
            add(org.mvel3.parser.ast.expr.RulePattern.class);
            add(org.mvel3.parser.ast.expr.RuleJoinedPatterns.class);
            add(org.mvel3.parser.ast.expr.RuleConsequence.class);
            add(org.mvel3.parser.ast.expr.RuleBody.class);
            add(org.mvel3.parser.ast.expr.RuleDeclaration.class);
```

- [ ] **Step 2: Add InfixOperatorExpr and CompactWithExpression to MVEL_NODE_CLASSES**

Add two entries to `MVEL_NODE_CLASSES` after the `OOPathExpr` entry:

```java
            add(org.mvel3.parser.ast.expr.InfixOperatorExpr.class);
            add(org.mvel3.parser.ast.expr.CompactWithExpression.class);
```

- [ ] **Step 3: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add javaparser-core-metamodel-generator/src/main/java/com/github/javaparser/generator/metamodel/MetaModelGenerator.java
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "refactor: remove MVEL/DRL from ALL_NODE_CLASSES, add missing nodes to MVEL list

Refs mvel/mvel#515"
```

### Task 2: Add generateExtensionMetaModel to MetaModelGenerator

**Files:**
- Modify: `javaparser-core-metamodel-generator/src/main/java/com/github/javaparser/generator/metamodel/MetaModelGenerator.java`

**Interfaces:**
- Consumes: `MVEL_NODE_CLASSES`, `DRL_NODE_CLASSES`, `ExtensionConfig`, `NodeMetaModelGenerator`
- Produces: `generateExtensionMetaModel(ExtensionConfig)` method; `generate()` calls it for MVEL and DRL layers; generates `MvelMetaModel.java` and `DrlMetaModel.java` into `com.github.javaparser.metamodel`

- [ ] **Step 1: Update ExtensionConfig record**

The `parentMetaModelClass` field is unused for standalone metamodels. Remove it from `ExtensionConfig.java`:

```java
package com.github.javaparser.generator.metamodel;

import com.github.javaparser.ast.Node;
import java.util.List;

public record ExtensionConfig(
    String prefix,
    List<Class<? extends Node>> nodeClasses,
    String outputPackage
) {}
```

- [ ] **Step 2: Add generateExtensionMetaModel method**

Add this method to `MetaModelGenerator` after `generateNodeMetaModels`:

```java
    private void generateExtensionMetaModel(ExtensionConfig config) throws NoSuchMethodException {
        String className = config.prefix() + "MetaModel";

        CompilationUnit cu = new CompilationUnit(config.outputPackage());
        cu.setBlockComment(COPYRIGHT_NOTICE_JP_CORE);
        cu.addImport("java.util.ArrayList");
        cu.addImport("java.util.List");
        cu.addImport("java.util.Optional");
        cu.addImport("javax.annotation.processing.Generated");
        cu.addImport(com.github.javaparser.metamodel.BaseNodeMetaModel.class);

        ClassOrInterfaceDeclaration metaModelCoid = cu.addClass(className).setPublic(true).setFinal(true);

        // Private constructor
        metaModelCoid.addConstructor().setPrivate(true);

        // nodeMetaModels list field
        metaModelCoid.addFieldWithInitializer(
                "List<BaseNodeMetaModel>",
                "nodeMetaModels",
                StaticJavaParser.parseExpression("new ArrayList<>()"),
                com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                com.github.javaparser.ast.Modifier.Keyword.STATIC,
                com.github.javaparser.ast.Modifier.Keyword.FINAL);

        // Create empty initializer methods
        MethodDeclaration initNodeMM = metaModelCoid.addMethod("initializeNodeMetaModels",
                com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                com.github.javaparser.ast.Modifier.Keyword.STATIC);
        initNodeMM.setType("void");
        initNodeMM.setBody(new com.github.javaparser.ast.stmt.BlockStmt());
        annotateGenerated(initNodeMM);

        MethodDeclaration initPropMM = metaModelCoid.addMethod("initializePropertyMetaModels",
                com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                com.github.javaparser.ast.Modifier.Keyword.STATIC);
        initPropMM.setType("void");
        initPropMM.setBody(new com.github.javaparser.ast.stmt.BlockStmt());
        annotateGenerated(initPropMM);

        MethodDeclaration initCtorParams = metaModelCoid.addMethod("initializeConstructorParameters",
                com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                com.github.javaparser.ast.Modifier.Keyword.STATIC);
        initCtorParams.setType("void");
        initCtorParams.setBody(new com.github.javaparser.ast.stmt.BlockStmt());
        annotateGenerated(initCtorParams);

        // getNodeMetaModels accessor
        MethodDeclaration getNodeMMs = metaModelCoid.addMethod("getNodeMetaModels",
                com.github.javaparser.ast.Modifier.Keyword.PUBLIC,
                com.github.javaparser.ast.Modifier.Keyword.STATIC);
        getNodeMMs.setType("List<BaseNodeMetaModel>");
        getNodeMMs.setBody(new com.github.javaparser.ast.stmt.BlockStmt()
                .addStatement("return nodeMetaModels;"));

        // Collect statement lists for NodeMetaModelGenerator
        NodeList<Statement> initNodeStatements = initNodeMM.getBody().get().getStatements();
        NodeList<Statement> initPropStatements = initPropMM.getBody().get().getStatements();
        NodeList<Statement> initCtorStatements = initCtorParams.getBody().get().getStatements();

        // Generate each node's metamodel
        final NodeMetaModelGenerator nodeMetaModelGenerator = new NodeMetaModelGenerator(sourceRoot);
        for (Class<? extends Node> nodeClass : config.nodeClasses()) {
            nodeMetaModelGenerator.generate(
                    nodeClass,
                    metaModelCoid,
                    initNodeStatements,
                    initPropStatements,
                    initCtorStatements,
                    sourceRoot);
        }

        initNodeStatements.sort(Comparator.comparing(Node::toString));

        // Static initializer block to call init methods
        com.github.javaparser.ast.stmt.BlockStmt staticInit = new com.github.javaparser.ast.stmt.BlockStmt();
        staticInit.addStatement("initializeNodeMetaModels();");
        staticInit.addStatement("initializePropertyMetaModels();");
        staticInit.addStatement("initializeConstructorParameters();");
        metaModelCoid.addMember(new com.github.javaparser.ast.body.InitializerDeclaration(true, staticInit));

        sourceRoot.add(config.outputPackage(), className + ".java", cu);
    }
```

- [ ] **Step 3: Update generate() to call generateExtensionMetaModel**

Replace the existing `generate()` method body:

```java
    public void generate() throws Exception {
        final CompilationUnit javaParserMetaModelCu = sourceRoot.parse(METAMODEL_PACKAGE, "JavaParserMetaModel.java");
        javaParserMetaModelCu.setBlockComment(COPYRIGHT_NOTICE_JP_CORE);

        generateNodeMetaModels(javaParserMetaModelCu, sourceRoot);

        generateExtensionMetaModel(new ExtensionConfig("Mvel", MVEL_NODE_CLASSES, METAMODEL_PACKAGE));
        generateExtensionMetaModel(new ExtensionConfig("Drl", DRL_NODE_CLASSES, METAMODEL_PACKAGE));
    }
```

- [ ] **Step 4: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add javaparser-core-metamodel-generator/
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: generate extension metamodels (MvelMetaModel, DrlMetaModel)

MetaModelGenerator now produces standalone static-registry metamodel
classes for MVEL and DRL node layers.

Refs mvel/mvel#515"
```

### Task 3: Create ExtensionTypeCastingGenerator and Wire into CoreGenerator

**ORDERING DEPENDENCY:** Steps 2-4 of this task (CoreGenerator wiring) reference `MvelMetaModel`/`DrlMetaModel` which only exist after the metamodel generator runs (Task 4). Execute this task in two phases: Step 1 (create ExtensionTypeCastingGenerator) before Task 4, Steps 2-5 after Task 4.

**Files:**
- Create: `javaparser-core-generators/src/main/java/com/github/javaparser/generator/core/node/ExtensionTypeCastingGenerator.java`
- Modify: `javaparser-core-generators/src/main/java/com/github/javaparser/generator/core/CoreGenerator.java`

**Interfaces:**
- Consumes: `BaseNodeMetaModel` list of extension nodes, `JavaParserMetaModel.expressionMetaModel`, `JavaParserMetaModel.statementMetaModel`
- Produces: `MvelExpressions.java` and `DrlExpressions.java` utility classes in `org.mvel3.parser.ast.visitor`; CoreGenerator wired to resolve from `MvelMetaModel`/`DrlMetaModel`

- [ ] **Step 1: Create ExtensionTypeCastingGenerator**

Create `javaparser-core-generators/src/main/java/com/github/javaparser/generator/core/node/ExtensionTypeCastingGenerator.java`:

```java
package com.github.javaparser.generator.core.node;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.generator.Generator;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.JavaParserMetaModel;
import com.github.javaparser.utils.SourceRoot;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

public class ExtensionTypeCastingGenerator extends Generator {

    private final SourceRoot outputSourceRoot;
    private final String outputPackage;
    private final String className;
    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionTypeCastingGenerator(
            SourceRoot sourceRoot,
            SourceRoot outputSourceRoot,
            String outputPackage,
            String className,
            List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.outputSourceRoot = outputSourceRoot;
        this.outputPackage = outputPackage;
        this.className = className;
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        CompilationUnit cu = new CompilationUnit(outputPackage);
        cu.addImport(Optional.class);
        cu.addImport(Consumer.class);
        cu.addImport("com.github.javaparser.utils.CodeGenerationUtils.f", true, false);

        ClassOrInterfaceDeclaration clazz = cu.addClass(className).setPublic(true).setFinal(true);
        clazz.addConstructor().setPrivate(true);

        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;

            String baseType = resolveBaseType(node);
            if (baseType == null) continue;

            String typeName = node.getTypeName();
            cu.addImport(node.getPackageName() + "." + typeName);
            cu.addImport("com.github.javaparser.ast.expr.Expression");
            cu.addImport("com.github.javaparser.ast.stmt.Statement");

            clazz.addMember(parseBodyDeclaration(f(
                    "public static boolean is%s(%s e) { return e instanceof %s; }",
                    typeName, baseType, typeName)));

            clazz.addMember(parseBodyDeclaration(f(
                    "public static %s as%s(%s e) { if (!(e instanceof %s)) { throw new IllegalStateException(f(\"%%s is not %s, it is %%s\", e, e.getClass().getSimpleName())); } return (%s) e; }",
                    typeName, typeName, baseType, typeName, typeName, typeName)));

            clazz.addMember(parseBodyDeclaration(f(
                    "public static Optional<%s> to%s(%s e) { return e instanceof %s ? Optional.of((%s) e) : Optional.empty(); }",
                    typeName, typeName, baseType, typeName, typeName)));

            clazz.addMember(parseBodyDeclaration(f(
                    "public static void if%s(%s e, Consumer<%s> action) { if (e instanceof %s) action.accept((%s) e); }",
                    typeName, baseType, typeName, typeName, typeName)));
        }

        outputSourceRoot.add(outputPackage, className + ".java", cu);
    }

    private String resolveBaseType(BaseNodeMetaModel node) {
        if (node.isInstanceOfMetaModel(JavaParserMetaModel.expressionMetaModel)) {
            return "Expression";
        }
        if (node.isInstanceOfMetaModel(JavaParserMetaModel.statementMetaModel)) {
            return "Statement";
        }
        if (node.isInstanceOfMetaModel(JavaParserMetaModel.bodyDeclarationMetaModel)) {
            return "BodyDeclaration";
        }
        return null;
    }
}
```

- [ ] **Step 2: Update CoreGenerator — add imports and update MVEL_NODE_NAMES**

Add the new imports at the top of `CoreGenerator.java`:

```java
import com.github.javaparser.generator.core.node.ExtensionTypeCastingGenerator;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.metamodel.DrlMetaModel;
```

Update `MVEL_NODE_NAMES` to include the two missing nodes:

```java
    private static final Set<String> MVEL_NODE_NAMES = Set.of(
            "InlineCastExpr", "FullyQualifiedInlineCastExpr", "BigDecimalLiteralExpr", "BigIntegerLiteralExpr",
            "DrlNameExpr", "DrlxExpression", "HalfBinaryExpr", "PointFreeExpr", "HalfPointFreeExpr",
            "InfixOperatorExpr", "CompactWithExpression",
            "ListCreationLiteralExpression", "ListCreationLiteralExpressionElement",
            "MapCreationLiteralExpression", "MapCreationLiteralExpressionKeyValuePair",
            "NullSafeFieldAccessExpr", "NullSafeMethodCallExpr",
            "TemporalChunkExpr", "TemporalLiteralChunkExpr", "TemporalLiteralExpr", "TemporalLiteralInfiniteChunkExpr",
            "AbstractContextStatement", "ModifyStatement", "WithStatement",
            "OOPathChunk", "OOPathExpr");
```

- [ ] **Step 3: Update CoreGenerator.resolveMetaModels to accept a metamodel**

Replace the existing `resolveMetaModels` method:

```java
    private static List<BaseNodeMetaModel> resolveMetaModels(List<BaseNodeMetaModel> metaModels, Set<String> names) {
        return metaModels.stream()
                .filter(m -> names.contains(m.getTypeName()))
                .toList();
    }
```

- [ ] **Step 4: Update CoreGenerator.runExtensionGenerators**

Replace the existing `runExtensionGenerators` method:

```java
    private static void runExtensionGenerators(SourceRoot sourceRoot) throws Exception {
        String visitorPkg = "com.github.javaparser.ast.visitor";
        String extensionPkg = "org.mvel3.parser.ast.visitor";

        List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(MvelMetaModel.getNodeMetaModels(), MVEL_NODE_NAMES);
        List<BaseNodeMetaModel> drlNodes = resolveMetaModels(DrlMetaModel.getNodeMetaModels(), DRL_NODE_NAMES);
        List<BaseNodeMetaModel> allExtensionNodes = new java.util.ArrayList<>(mvelNodes);
        allExtensionNodes.addAll(drlNodes);

        new ExtensionDefaultMethodGenerator(sourceRoot, visitorPkg, "GenericVisitor", allExtensionNodes, false).generate();
        new ExtensionDefaultMethodGenerator(sourceRoot, visitorPkg, "VoidVisitor", allExtensionNodes, true).generate();

        new ExtensionVisitorClassGenerator(sourceRoot, sourceRoot, extensionPkg, "Mvel", "", mvelNodes).generate();
        new ExtensionVisitorClassGenerator(sourceRoot, sourceRoot, extensionPkg, "Drl", "Mvel", drlNodes).generate();

        new ExtensionTypeCastingGenerator(sourceRoot, sourceRoot, extensionPkg, "MvelExpressions", mvelNodes).generate();
        new ExtensionTypeCastingGenerator(sourceRoot, sourceRoot, extensionPkg, "DrlExpressions", drlNodes).generate();

        sourceRoot.saveAll();
    }
```

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add javaparser-core-generators/
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: add ExtensionTypeCastingGenerator, wire CoreGenerator to extension metamodels

CoreGenerator now resolves MVEL/DRL nodes from MvelMetaModel/DrlMetaModel
instead of JavaParserMetaModel. Generates MvelExpressions/DrlExpressions
utility classes for type casting.

Refs mvel/mvel#515"
```

## Batch 2: Run MetaModel Generator (javaparser-mvel)

**Note:** This batch MUST run before Task 3 (CoreGenerator wiring) because CoreGenerator imports `MvelMetaModel`/`DrlMetaModel` which only exist after the metamodel generator runs. The sequence is: generate metamodels → compile → wire CoreGenerator → run core generators.

### Task 4: Run MetaModel Generator

**Files:**
- Generated output in `javaparser-core/src/main/java/com/github/javaparser/metamodel/`

**Interfaces:**
- Consumes: Task 1-2 changes (MetaModelGenerator with extension support)
- Produces: `MvelMetaModel.java`, `DrlMetaModel.java`, `InfixOperatorExprMetaModel.java`, `CompactWithExpressionMetaModel.java` (if not already present), cleaned `JavaParserMetaModel.java`

- [ ] **Step 1: Run the metamodel generator**

```bash
cd /Users/mdproctor/dev/javaparser-mvel && ./run_core_metamodel_generator.sh
```

This builds the project (compiling the updated MetaModelGenerator), runs it (generating metamodel files), and rebuilds.

- [ ] **Step 2: Verify MvelMetaModel.java was generated**

Check that `javaparser-core/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java` exists and contains fields for each MVEL node (e.g., `inlineCastExprMetaModel`).

- [ ] **Step 3: Verify DrlMetaModel.java was generated**

Check that `javaparser-core/src/main/java/com/github/javaparser/metamodel/DrlMetaModel.java` exists and contains fields for each DRL node.

- [ ] **Step 4: Verify JavaParserMetaModel.java is clean**

Verify that `JavaParserMetaModel.java` contains zero `org.mvel3` imports and no MVEL/DRL node fields (e.g., no `inlineCastExprMetaModel`).

- [ ] **Step 5: Verify InfixOperatorExprMetaModel was generated**

Check that `javaparser-core/src/main/java/com/github/javaparser/metamodel/InfixOperatorExprMetaModel.java` exists.

- [ ] **Step 6: Fix any compilation errors**

If the build fails, read the error output and fix. Common issues:
- Missing imports in generated code
- Package-private access violations (should not happen if output is in `com.github.javaparser.metamodel`)
- Static initializer ordering (fields must be declared before the static init block references them)

- [ ] **Step 7: Commit generated output**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add javaparser-core/src/main/java/com/github/javaparser/metamodel/
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: generated MvelMetaModel and DrlMetaModel, cleaned JavaParserMetaModel

Refs mvel/mvel#515"
```

### Task 5: Run Core Generators and Verify Clean Output

**Files:**
- Generated output across `javaparser-core/src/main/java/`

**Interfaces:**
- Consumes: Task 3-4 changes (CoreGenerator wired to extension metamodels, metamodels generated)
- Produces: Clean base visitors, generated `MvelExpressions.java`, `DrlExpressions.java`

- [ ] **Step 1: Run the core generators**

```bash
cd /Users/mdproctor/dev/javaparser-mvel && ./run_core_generators.sh
```

- [ ] **Step 2: Verify base CloneVisitor is clean**

Check that `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/CloneVisitor.java` contains zero `org.mvel3` imports.

- [ ] **Step 3: Verify base EqualsVisitor is clean**

Check that `javaparser-core/src/main/java/com/github/javaparser/ast/visitor/EqualsVisitor.java` contains zero `org.mvel3` imports.

- [ ] **Step 4: Verify base Expression.java is clean**

Check that `javaparser-core/src/main/java/com/github/javaparser/ast/expr/Expression.java` contains zero `org.mvel3` imports and no `isInlineCastExpr`, `asDrlNameExpr`, or similar MVEL type-casting methods.

- [ ] **Step 5: Verify GenericVisitor/VoidVisitor retain defaults**

Confirm that `GenericVisitor.java` and `VoidVisitor.java` still have `default` methods for MVEL/DRL nodes (these are generated by `ExtensionDefaultMethodGenerator` and should still be present).

- [ ] **Step 6: Verify MvelExpressions.java was generated**

Check that `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelExpressions.java` exists and contains `isInlineCastExpr(Expression)`, `asInlineCastExpr(Expression)`, etc.

- [ ] **Step 7: Verify DrlExpressions.java was generated**

Check that `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlExpressions.java` exists and contains `isRuleDeclaration(Expression)`, etc.

- [ ] **Step 8: Verify extension visitors still compile**

Check that `MvelCloneVisitor.java`, `DrlCloneVisitor.java`, etc. still exist and are correct.

- [ ] **Step 9: Full build**

```bash
cd /Users/mdproctor/dev/javaparser-mvel && ./mvnw clean install -DskipTests
```

- [ ] **Step 10: Fix any compilation errors**

If the build fails, read errors and fix. Common issues:
- MVEL node classes still have generated `isX()/asX()` overrides from the old TypeCastingGenerator run. These need to be manually removed from each node class — the TypeCastingGenerator no longer processes them, but the old methods linger in the source files. Remove any `@Generated` `isX()`, `asX()`, `toX()`, `ifX()` methods from each MVEL/DRL node class that reference a base type (Expression/Statement).
- Extension visitors may need re-ordering of import statements after `spotless:apply`.

- [ ] **Step 11: Commit all generated output**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: generated clean base visitors, MvelExpressions, DrlExpressions

Base visitor files now have zero MVEL/DRL methods.
Expression.java/Statement.java have zero MVEL isX/asX methods.
MvelExpressions and DrlExpressions provide static type-casting utilities.

Refs mvel/mvel#515"
```

### Task 6: Install javaparser-mvel for MVEL3

**Files:**
- No file changes — build and install artifact

**Interfaces:**
- Consumes: Task 4-5 changes (all generated output)
- Produces: Updated javaparser-mvel in local Maven repository

- [ ] **Step 1: Install to local Maven repo**

```bash
cd /Users/mdproctor/dev/javaparser-mvel && ./mvnw clean install -DskipTests
```

- [ ] **Step 2: Verify install succeeded**

Check exit code is 0. The MVEL3 project depends on `org.mvel.javaparser:javaparser-core:3.25.5-mvel3-1`.

## Batch 3: MVEL3 Consumer Migration (mvel)

### Task 7: Migrate MVEL3 TypeResolveTest and Verify

**Files:**
- Modify: `src/test/java/org/mvel3/TypeResolveTest.java:163`

**Interfaces:**
- Consumes: `MvelExpressions.asInlineCastExpr(Expression)` from javaparser-mvel
- Produces: Updated test that uses static utility instead of instance method

- [ ] **Step 1: Update the import in TypeResolveTest.java**

Add import for `MvelExpressions`:

```java
import org.mvel3.parser.ast.visitor.MvelExpressions;
```

- [ ] **Step 2: Replace the instance method call**

Change line 163 from:

```java
        InlineCastExpr inlineCastExpr = body.getStatement(1).asBlockStmt().getStatement(0).asExpressionStmt().getExpression()
                .asMethodCallExpr().getScope().get().asInlineCastExpr();
```

to:

```java
        InlineCastExpr inlineCastExpr = MvelExpressions.asInlineCastExpr(body.getStatement(1).asBlockStmt().getStatement(0).asExpressionStmt().getExpression()
                .asMethodCallExpr().getScope().get());
```

- [ ] **Step 3: Build and run tests**

```bash
cd /Users/mdproctor/dev/mvel && mvn clean test
```

- [ ] **Step 4: Verify test passes**

Expected: all tests pass, including `TypeResolveTest.testInlineCast`.

- [ ] **Step 5: Commit**

```bash
git -C /Users/mdproctor/dev/mvel add src/test/java/org/mvel3/TypeResolveTest.java
git -C /Users/mdproctor/dev/mvel commit -m "refactor: migrate to MvelExpressions static type casting

Replace instance asInlineCastExpr() with MvelExpressions.asInlineCastExpr()
after MVEL nodes were removed from base JavaParser type casting.

Refs #515"
```

## References

- [2026-12-04-remove-mvel-drl-all-node-classes-design.md] — design spec this plan implements
- [MetaModelGenerator.java:58-371] — node lists and generation logic
- [CoreGenerator.java:80-148] — extension generator wiring and node resolution
- [TypeCastingGenerator.java:41-165] — base type casting generator (reference for ExtensionTypeCastingGenerator)
- [NodeGenerator.java:44-51] — iterates JavaParserMetaModel.getNodeMetaModels()
- [NodeMetaModelGenerator.java:68-173] — per-node MetaModel generation
- [TypeResolveTest.java:163] — sole MVEL3 caller of instance isX/asX
- [ExtensionConfig.java] — configuration record for extension generators
- [GitHub #515] — focal issue
- [GitHub #511] — generator extension mode (prerequisite, done)
- [GitHub #513] — base generator bugs (prerequisite, done)
