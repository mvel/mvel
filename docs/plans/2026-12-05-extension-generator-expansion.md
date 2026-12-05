# Extension Generator Expansion — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #531 — Generate boilerplate for BigDecimalLiteralExpr and InfixOperatorExpr
**Issue group:** #531, #532, #522

**Goal:** Move extension generators from the fork to MVEL3, then expand them to produce
all boilerplate methods (accept, property, remove, replace) for extension nodes.

**Architecture:** Extension generators live in MVEL3's `org.mvel3.generator` package,
extending a local `ExtensionGenerator` base class with utility methods extracted from
the fork's `Generator`. No dependency on `javaparser-core-generators`. An
`ExtensionGeneratorRunner` replaces `CoreGenerator.runExtensionGenerators()`.

**Tech Stack:** Java 17, JavaParser (javaparser-core), JUnit 5, AssertJ

## Global Constraints

- Zero new dependencies — only `javaparser-core` (already present)
- Fork diff must decrease (remove extension generators) or stay neutral
- All generators follow the `ExtensionNodeMethodsGenerator` pattern: extend
  `ExtensionGenerator`, take `(SourceRoot, List<BaseNodeMetaModel>)`, iterate manually
- Use existing `ObservableProperty` constants where they match; skip
  `notifyPropertyChange` for extension-only properties without constants
- `@Generated` annotation on all generated methods

---

## Batch 1: Foundation — ExtensionGenerator base + move first generator

### Task 1: ExtensionGenerator base class, move ExtensionNodeMethodsGenerator, create runner

**Files:**
- Create: `src/main/java/org/mvel3/generator/ExtensionGenerator.java`
- Create: `src/main/java/org/mvel3/generator/ExtensionNodeMethodsGenerator.java`
- Create: `src/main/java/org/mvel3/generator/ExtensionGeneratorRunner.java`
- Test: `src/test/java/org/mvel3/generator/ExtensionNodeMethodsGeneratorTest.java`

**Interfaces:**
- Produces: `ExtensionGenerator` base class with `addOrReplaceWhenSameSignature(ClassOrInterfaceDeclaration, CallableDeclaration<?>)`, `annotateGenerated(BodyDeclaration)`, `annotateOverridden(MethodDeclaration)`, `removeMethodWithSameSignature(ClassOrInterfaceDeclaration, CallableDeclaration<?>)`, `resolveClass(BaseNodeMetaModel)` returning `Pair<CompilationUnit, ClassOrInterfaceDeclaration>`
- Produces: `ExtensionGeneratorRunner.main(String[])` taking fork source root path
- Produces: `ExtensionNodeMethodsGenerator.generate()` — identical to fork's version

- [ ] **Step 1: Write failing test for ExtensionNodeMethodsGenerator**

```java
package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExtensionNodeMethodsGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesCloneAndGetMetaModelForBigDecimalLiteralExpr() throws Exception {
        BaseNodeMetaModel bigDecimalMeta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeBigDecimalLiteralExprSource(tempDir, bigDecimalMeta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionNodeMethodsGenerator(sr, List.of(bigDecimalMeta), "MvelMetaModel").generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("getMetaModel()");
        assertThat(result).contains("clone()");
        assertThat(result).contains("MvelMetaModel");
        assertThat(result).contains("@Generated");
    }

    private Path writeBigDecimalLiteralExprSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path file = pkg.resolve("BigDecimalLiteralExpr.java");
        Files.writeString(file,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class BigDecimalLiteralExpr extends LiteralStringValueExpr {\n" +
                "    public BigDecimalLiteralExpr() { super(null); }\n" +
                "}\n");
        return file;
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=ExtensionNodeMethodsGeneratorTest -pl .`
Expected: FAIL — class `ExtensionNodeMethodsGenerator` does not exist

- [ ] **Step 3: Implement ExtensionGenerator base class**

Create `src/main/java/org/mvel3/generator/ExtensionGenerator.java`:

```java
package org.mvel3.generator;

import static com.github.javaparser.ast.NodeList.toNodeList;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithAnnotations;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;

public abstract class ExtensionGenerator {

    protected final SourceRoot sourceRoot;

    protected ExtensionGenerator(SourceRoot sourceRoot) {
        this.sourceRoot = sourceRoot;
    }

    public abstract void generate() throws Exception;

    protected Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolveClass(BaseNodeMetaModel nodeMetaModel) {
        CompilationUnit cu = sourceRoot.parse(nodeMetaModel.getPackageName(), nodeMetaModel.getTypeName() + ".java");
        ClassOrInterfaceDeclaration coid = cu.getClassByName(nodeMetaModel.getTypeName())
                .orElseThrow(() -> new AssertionError("Can't find class " + nodeMetaModel.getTypeName()));
        return new Pair<>(cu, coid);
    }

    protected <T extends Node & NodeWithAnnotations<?>> void annotateGenerated(T node) {
        annotate(node, Generated.class, new StringLiteralExpr(getClass().getName()));
    }

    protected void annotateOverridden(MethodDeclaration method) {
        annotate(method, Override.class, null);
    }

    protected void addOrReplaceWhenSameSignature(
            ClassOrInterfaceDeclaration containingClass, CallableDeclaration<?> callable) {
        List<CallableDeclaration<?>> existing = containingClass.getCallablesWithSignature(callable.getSignature());
        if (existing.isEmpty()) {
            containingClass.addMember(callable);
            return;
        }
        if (existing.size() > 1) {
            throw new AssertionError("Multiple methods with signature " + callable.getSignature());
        }
        CallableDeclaration<?> old = existing.get(0);
        callable.setJavadocComment(callable.getJavadocComment()
                .orElseGet(() -> old.getJavadocComment().orElse(null)));
        annotateGenerated(callable);
        containingClass.getMembers().replace(old, callable);
    }

    protected void removeMethodWithSameSignature(
            ClassOrInterfaceDeclaration containingClass, CallableDeclaration<?> callable) {
        for (CallableDeclaration<?> existing : containingClass.getCallablesWithSignature(callable.getSignature())) {
            containingClass.remove(existing);
        }
    }

    private <T extends Node & NodeWithAnnotations<?>> void annotate(T node, Class<?> annotation, Expression content) {
        node.setAnnotations(node.getAnnotations().stream()
                .filter(a -> !a.getNameAsString().equals(annotation.getSimpleName()))
                .collect(toNodeList()));
        if (content != null) {
            node.addSingleMemberAnnotation(annotation.getSimpleName(), content);
        } else {
            node.addMarkerAnnotation(annotation.getSimpleName());
        }
        node.tryAddImportToParentCompilationUnit(annotation);
    }
}
```

- [ ] **Step 4: Implement ExtensionNodeMethodsGenerator**

Create `src/main/java/org/mvel3/generator/ExtensionNodeMethodsGenerator.java`:

```java
package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Generated;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.visitor.CloneVisitor;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;

public class ExtensionNodeMethodsGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;
    private final String metaModelClassName;

    public ExtensionNodeMethodsGenerator(
            SourceRoot sourceRoot,
            List<BaseNodeMetaModel> extensionNodes,
            String metaModelClassName) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
        this.metaModelClassName = metaModelClassName;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            generateGetMetaModel(node, resolved.a, resolved.b);
            generateClone(node, resolved.a, resolved.b);
        }
    }

    private void generateGetMetaModel(BaseNodeMetaModel node, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        String metaModelFieldName = node.getMetaModelFieldName();
        String metaModelTypeName = node.getClass().getSimpleName();
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration(f(
                "@Override public %s getMetaModel() { return %s.%s; }",
                metaModelTypeName, metaModelClassName, metaModelFieldName));
        addOrReplaceWhenSameSignature(clazz, method);
        cu.addImport(Generated.class);
        cu.addImport(node.getClass().getName());
        cu.addImport("com.github.javaparser.metamodel." + metaModelClassName);
    }

    private void generateClone(BaseNodeMetaModel node, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        cu.addImport(CloneVisitor.class);
        cu.addImport(Generated.class);
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration(f(
                "@Override public %s clone() { return (%s) accept(CloneVisitor.create(), null); }",
                node.getTypeNameGenerified(), node.getTypeNameGenerified()));
        addOrReplaceWhenSameSignature(clazz, method);
    }
}
```

- [ ] **Step 5: Create ExtensionGeneratorRunner skeleton**

Create `src/main/java/org/mvel3/generator/ExtensionGeneratorRunner.java`:

```java
package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.metamodel.DrlMetaModel;
import com.github.javaparser.utils.SourceRoot;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

public class ExtensionGeneratorRunner {

    static final Set<String> MVEL_NODE_NAMES = Set.of(
            "InlineCastExpr", "FullyQualifiedInlineCastExpr", "BigDecimalLiteralExpr", "BigIntegerLiteralExpr",
            "DrlNameExpr", "DrlxExpression", "HalfBinaryExpr", "PointFreeExpr", "HalfPointFreeExpr",
            "InfixOperatorExpr", "CompactWithExpression",
            "ListCreationLiteralExpression", "ListCreationLiteralExpressionElement",
            "MapCreationLiteralExpression", "MapCreationLiteralExpressionKeyValuePair",
            "NullSafeFieldAccessExpr", "NullSafeMethodCallExpr",
            "TemporalChunkExpr", "TemporalLiteralChunkExpr", "TemporalLiteralExpr", "TemporalLiteralInfiniteChunkExpr",
            "AbstractContextStatement", "ModifyStatement", "WithStatement",
            "OOPathChunk", "OOPathExpr");

    static final Set<String> DRL_NODE_NAMES = Set.of(
            "RuleItem", "RulePattern", "RuleJoinedPatterns", "RuleConsequence", "RuleBody", "RuleDeclaration");

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: ExtensionGeneratorRunner <fork-source-root>");
            System.exit(1);
        }
        Path forkSourceRoot = Path.of(args[0]);
        run(new SourceRoot(forkSourceRoot));
    }

    public static void run(SourceRoot sourceRoot) throws Exception {
        List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(MvelMetaModel.getNodeMetaModels(), MVEL_NODE_NAMES);
        List<BaseNodeMetaModel> drlNodes = resolveMetaModels(DrlMetaModel.getNodeMetaModels(), DRL_NODE_NAMES);

        new ExtensionNodeMethodsGenerator(sourceRoot, mvelNodes, "MvelMetaModel").generate();
        new ExtensionNodeMethodsGenerator(sourceRoot, drlNodes, "DrlMetaModel").generate();

        sourceRoot.saveAll();
    }

    static List<BaseNodeMetaModel> resolveMetaModels(List<BaseNodeMetaModel> metaModels, Set<String> names) {
        return metaModels.stream()
                .filter(m -> names.contains(m.getTypeName()))
                .toList();
    }
}
```

- [ ] **Step 6: Run test to verify it passes**

Run: `mvn test -Dtest=ExtensionNodeMethodsGeneratorTest -pl .`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add src/main/java/org/mvel3/generator/ src/test/java/org/mvel3/generator/
git commit -m "feat: ExtensionGenerator base + move ExtensionNodeMethodsGenerator to MVEL3

Extracts Generator utility methods into MVEL3's ExtensionGenerator base class.
Moves ExtensionNodeMethodsGenerator from the fork, adapting it to extend
ExtensionGenerator. Creates ExtensionGeneratorRunner skeleton.

Refs #532 #531"
```

---

## Batch 2: New extension generators — accept, property, remove, replace

### Task 2: ExtensionAcceptGenerator and ExtensionPropertyGenerator

**Files:**
- Create: `src/main/java/org/mvel3/generator/ExtensionAcceptGenerator.java`
- Create: `src/main/java/org/mvel3/generator/ExtensionPropertyGenerator.java`
- Modify: `src/main/java/org/mvel3/generator/ExtensionGeneratorRunner.java`
- Test: `src/test/java/org/mvel3/generator/ExtensionAcceptGeneratorTest.java`
- Test: `src/test/java/org/mvel3/generator/ExtensionPropertyGeneratorTest.java`

**Interfaces:**
- Consumes: `ExtensionGenerator` base class, `resolveClass()`, `addOrReplaceWhenSameSignature()`
- Produces: `ExtensionAcceptGenerator(SourceRoot, List<BaseNodeMetaModel>)` with `generate()`
- Produces: `ExtensionPropertyGenerator(SourceRoot, List<BaseNodeMetaModel>)` with `generate()`

- [ ] **Step 1: Write failing test for ExtensionAcceptGenerator**

```java
package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExtensionAcceptGeneratorTest {

    @TempDir Path tempDir;

    @Test
    void generatesAcceptWithVisitExtensionNode() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeMinimalNodeSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionAcceptGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("visitExtensionNode(this, arg)");
        assertThat(result).contains("GenericVisitor");
        assertThat(result).contains("VoidVisitor");
        assertThat(result).doesNotContain("v.visit(this, arg)");
    }

    private Path writeMinimalNodeSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path file = pkg.resolve(meta.getTypeName() + ".java");
        Files.writeString(file,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class " + meta.getTypeName() + " extends LiteralStringValueExpr {\n" +
                "    public " + meta.getTypeName() + "() { super(null); }\n" +
                "}\n");
        return file;
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=ExtensionAcceptGeneratorTest -pl .`
Expected: FAIL — `ExtensionAcceptGenerator` does not exist

- [ ] **Step 3: Implement ExtensionAcceptGenerator**

```java
package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.visitor.GenericVisitor;
import com.github.javaparser.ast.visitor.VoidVisitor;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;

public class ExtensionAcceptGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;

    private static final MethodDeclaration GENERIC_ACCEPT = parseBodyDeclaration(
            "@Override public <R, A> R accept(final GenericVisitor<R, A> v, final A arg) { return v.visitExtensionNode(this, arg); }")
            .asMethodDeclaration();

    private static final MethodDeclaration VOID_ACCEPT = parseBodyDeclaration(
            "@Override public <A> void accept(final VoidVisitor<A> v, final A arg) { v.visitExtensionNode(this, arg); }")
            .asMethodDeclaration();

    public ExtensionAcceptGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            resolved.a.addImport(GenericVisitor.class);
            resolved.a.addImport(VoidVisitor.class);
            addOrReplaceWhenSameSignature(resolved.b, GENERIC_ACCEPT.clone());
            addOrReplaceWhenSameSignature(resolved.b, VOID_ACCEPT.clone());
        }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -Dtest=ExtensionAcceptGeneratorTest -pl .`
Expected: PASS

- [ ] **Step 5: Write failing test for ExtensionPropertyGenerator**

```java
package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExtensionPropertyGeneratorTest {

    @TempDir Path tempDir;

    @Test
    void generatesGettersAndSettersForInfixOperatorExpr() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("getLeft()");
        assertThat(result).contains("setLeft(");
        assertThat(result).contains("getRight()");
        assertThat(result).contains("setRight(");
        assertThat(result).contains("getOperator()");
        assertThat(result).contains("setOperator(");
        assertThat(result).contains("getArguments()");
        assertThat(result).contains("setArguments(");
        assertThat(result).contains("isImperfect()");
        assertThat(result).contains("setImperfect(");
        assertThat(result).contains("notifyPropertyChange");
        assertThat(result).contains("setAsParentNodeOf");
    }

    @Test
    void skipsNotifyPropertyChangeForExtensionOnlyProperties() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("ObservableProperty.LEFT");
        assertThat(result).contains("ObservableProperty.RIGHT");
        assertThat(result).contains("ObservableProperty.OPERATOR");
        assertThat(result).contains("ObservableProperty.ARGUMENTS");
        assertThat(result).doesNotContain("ObservableProperty.IMPERFECT");
    }

    @Test
    void generatesNothingForNodeWithoutDeclaredProperties() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path pkg = tempDir.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path sourceFile = pkg.resolve("BigDecimalLiteralExpr.java");
        Files.writeString(sourceFile,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class BigDecimalLiteralExpr extends LiteralStringValueExpr {\n" +
                "    public BigDecimalLiteralExpr() { super(null); }\n" +
                "}\n");

        SourceRoot sr = new SourceRoot(tempDir);
        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).doesNotContain("notifyPropertyChange");
    }

    private Path writeInfixOperatorExprSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path file = pkg.resolve("InfixOperatorExpr.java");
        Files.writeString(file,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.Expression;\n" +
                "import com.github.javaparser.ast.NodeList;\n" +
                "public class InfixOperatorExpr extends Expression {\n" +
                "    private Expression left;\n" +
                "    private Expression right;\n" +
                "    private Operator operator;\n" +
                "    private NodeList<Expression> arguments;\n" +
                "    private boolean imperfect;\n" +
                "    public enum Operator { AFTER, BEFORE }\n" +
                "}\n");
        return file;
    }
}
```

- [ ] **Step 6: Run test to verify it fails**

Run: `mvn test -Dtest=ExtensionPropertyGeneratorTest -pl .`
Expected: FAIL — `ExtensionPropertyGenerator` does not exist

- [ ] **Step 7: Implement ExtensionPropertyGenerator**

```java
package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseType;
import static com.github.javaparser.ast.Modifier.Keyword.FINAL;
import static com.github.javaparser.ast.Modifier.Keyword.PUBLIC;
import static com.github.javaparser.ast.Modifier.createModifierList;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.observer.ObservableProperty;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class ExtensionPropertyGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;
    private final Set<String> knownObservableProperties;

    public ExtensionPropertyGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
        this.knownObservableProperties = Arrays.stream(ObservableProperty.values())
                .map(Enum::name)
                .collect(Collectors.toSet());
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            for (PropertyMetaModel property : node.getDeclaredPropertyMetaModels()) {
                generateGetter(node, resolved.b, property);
                generateSetter(node, resolved.a, resolved.b, property);
            }
        }
    }

    private void generateGetter(
            BaseNodeMetaModel nodeMetaModel, ClassOrInterfaceDeclaration clazz, PropertyMetaModel property) {
        MethodDeclaration getter = new MethodDeclaration(
                createModifierList(PUBLIC), parseType(property.getTypeNameForGetter()), property.getGetterMethodName());
        BlockStmt body = getter.getBody().get();
        body.getStatements().clear();
        if (property.isOptional()) {
            clazz.findCompilationUnit().ifPresent(cu -> cu.addImport(Optional.class));
            body.addStatement(f("return Optional.ofNullable(%s);", property.getName()));
        } else {
            body.addStatement(f("return %s;", property.getName()));
        }
        addOrReplaceWhenSameSignature(clazz, getter);
    }

    private void generateSetter(
            BaseNodeMetaModel nodeMetaModel, CompilationUnit cu, ClassOrInterfaceDeclaration clazz,
            PropertyMetaModel property) {
        String name = property.getName();
        String returnType = nodeMetaModel.getTypeNameGenerified();

        MethodDeclaration setter = new MethodDeclaration(
                createModifierList(PUBLIC), parseType(returnType), property.getSetterMethodName());
        setter.addAndGetParameter(property.getTypeNameForSetter(), name).addModifier(FINAL);

        BlockStmt body = setter.getBody().get();
        body.getStatements().clear();

        Class<?> type = property.getType();
        if (property.isRequired()) {
            if (property.isNonEmpty() && property.isSingular()) {
                cu.addImport("com.github.javaparser.utils.Utils.assertNonEmpty", true, false);
                body.addStatement(f("assertNonEmpty(%s);", name));
            } else if (type != boolean.class && type != int.class) {
                cu.addImport("com.github.javaparser.utils.Utils.assertNotNull", true, false);
                body.addStatement(f("assertNotNull(%s);", name));
            }
        }

        if (type.equals(String.class)) {
            body.addStatement(f("if (%s.equals(this.%s)) { return this; }", name, name));
        } else {
            body.addStatement(f("if (%s == this.%s) { return this; }", name, name));
        }

        String observableName = camelCaseToScreaming(name.startsWith("is") ? name.substring(2) : name);
        if (knownObservableProperties.contains(observableName)) {
            cu.addImport(ObservableProperty.class);
            body.addStatement(f("notifyPropertyChange(ObservableProperty.%s, this.%s, %s);", observableName, name, name));
        }

        if (property.isNode()) {
            body.addStatement(f("if (this.%s != null) this.%s.setParentNode(null);", name, name));
        }
        body.addStatement(f("this.%s = %s;", name, name));
        if (property.isNode()) {
            body.addStatement(f("setAsParentNodeOf(%s);", name));
        }
        body.addStatement("return this;");

        addOrReplaceWhenSameSignature(clazz, setter);
    }

    static String camelCaseToScreaming(String s) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c) && i > 0) {
                result.append('_');
            }
            result.append(Character.toUpperCase(c));
        }
        return result.toString();
    }
}
```

- [ ] **Step 8: Run tests to verify they pass**

Run: `mvn test -Dtest=ExtensionAcceptGeneratorTest,ExtensionPropertyGeneratorTest -pl .`
Expected: PASS

- [ ] **Step 9: Commit**

```bash
git add src/main/java/org/mvel3/generator/ src/test/java/org/mvel3/generator/
git commit -m "feat: ExtensionAcceptGenerator + ExtensionPropertyGenerator

AcceptGenerator emits visitExtensionNode(this, arg) instead of visit(this, arg).
PropertyGenerator produces getters/setters matching core pattern, skips
notifyPropertyChange for extension-only properties without ObservableProperty constants.

Refs #531 #522"
```

### Task 3: ExtensionRemoveMethodGenerator and ExtensionReplaceMethodGenerator

**Files:**
- Create: `src/main/java/org/mvel3/generator/ExtensionRemoveMethodGenerator.java`
- Create: `src/main/java/org/mvel3/generator/ExtensionReplaceMethodGenerator.java`
- Modify: `src/main/java/org/mvel3/generator/ExtensionGeneratorRunner.java`
- Test: `src/test/java/org/mvel3/generator/ExtensionRemoveMethodGeneratorTest.java`
- Test: `src/test/java/org/mvel3/generator/ExtensionReplaceMethodGeneratorTest.java`

**Interfaces:**
- Consumes: `ExtensionGenerator` base class
- Produces: `ExtensionRemoveMethodGenerator(SourceRoot, List<BaseNodeMetaModel>)` with `generate()`
- Produces: `ExtensionReplaceMethodGenerator(SourceRoot, List<BaseNodeMetaModel>)` with `generate()`

- [ ] **Step 1: Write failing test for ExtensionRemoveMethodGenerator**

```java
package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExtensionRemoveMethodGeneratorTest {

    @TempDir Path tempDir;

    @Test
    void generatesRemoveForInfixOperatorExpr() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionRemoveMethodGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(tempDir.resolve(
                meta.getPackageName().replace('.', '/') + "/InfixOperatorExpr.java"));
        assertThat(result).contains("boolean remove(Node node)");
        assertThat(result).contains("arguments");
        assertThat(result).contains("super.remove(node)");
    }

    private void writeInfixOperatorExprSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Files.writeString(pkg.resolve("InfixOperatorExpr.java"),
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.Expression;\n" +
                "import com.github.javaparser.ast.NodeList;\n" +
                "public class InfixOperatorExpr extends Expression {\n" +
                "    private Expression left;\n" +
                "    private Expression right;\n" +
                "    private Operator operator;\n" +
                "    private NodeList<Expression> arguments;\n" +
                "    private boolean imperfect;\n" +
                "    public enum Operator { AFTER, BEFORE }\n" +
                "}\n");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=ExtensionRemoveMethodGeneratorTest -pl .`
Expected: FAIL — `ExtensionRemoveMethodGenerator` does not exist

- [ ] **Step 3: Implement ExtensionRemoveMethodGenerator**

```java
package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;

public class ExtensionRemoveMethodGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionRemoveMethodGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            generateRemove(node, resolved.a, resolved.b);
        }
    }

    private void generateRemove(BaseNodeMetaModel nodeMetaModel, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration("public boolean remove(Node node) {}");
        cu.addImport(Node.class);

        BlockStmt body = method.getBody().get();
        body.addStatement("if (node == null) { return false; }");

        int nodePropertyCount = 0;
        for (PropertyMetaModel property : nodeMetaModel.getDeclaredPropertyMetaModels()) {
            if (!property.isNode()) continue;

            String check;
            if (property.isNodeList()) {
                check = f("for (int i = 0; i < %s.size(); i++) { if (%s.get(i) == node) { %s.remove(i); return true; } }",
                        property.getName(), property.getName(), property.getName());
            } else {
                if (property.isRequired()) continue;
                check = f("if (node == %s) { %s(null); return true; }",
                        property.getName(), property.getSetterMethodName());
            }

            if (property.isOptional()) {
                check = f("if (%s != null) { %s }", property.getName(), check);
            }
            body.addStatement(check);
            nodePropertyCount++;
        }

        body.addStatement("return super.remove(node);");

        if (nodePropertyCount == 0) {
            removeMethodWithSameSignature(clazz, method);
        } else {
            addOrReplaceWhenSameSignature(clazz, method);
        }
    }
}
```

- [ ] **Step 4: Write failing test for ExtensionReplaceMethodGenerator**

```java
package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExtensionReplaceMethodGeneratorTest {

    @TempDir Path tempDir;

    @Test
    void generatesReplaceForInfixOperatorExpr() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionReplaceMethodGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(tempDir.resolve(
                meta.getPackageName().replace('.', '/') + "/InfixOperatorExpr.java"));
        assertThat(result).contains("boolean replace(Node node, Node replacementNode)");
        assertThat(result).contains("setLeft(");
        assertThat(result).contains("setRight(");
        assertThat(result).contains("arguments");
        assertThat(result).contains("super.replace(node, replacementNode)");
    }

    private void writeInfixOperatorExprSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Files.writeString(pkg.resolve("InfixOperatorExpr.java"),
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.Expression;\n" +
                "import com.github.javaparser.ast.NodeList;\n" +
                "public class InfixOperatorExpr extends Expression {\n" +
                "    private Expression left;\n" +
                "    private Expression right;\n" +
                "    private Operator operator;\n" +
                "    private NodeList<Expression> arguments;\n" +
                "    private boolean imperfect;\n" +
                "    public enum Operator { AFTER, BEFORE }\n" +
                "}\n");
    }
}
```

- [ ] **Step 5: Implement ExtensionReplaceMethodGenerator**

```java
package org.mvel3.generator;

import static com.github.javaparser.StaticJavaParser.parseBodyDeclaration;
import static com.github.javaparser.utils.CodeGenerationUtils.f;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.PropertyMetaModel;
import com.github.javaparser.utils.Pair;
import com.github.javaparser.utils.SourceRoot;
import java.util.List;

public class ExtensionReplaceMethodGenerator extends ExtensionGenerator {

    private final List<BaseNodeMetaModel> extensionNodes;

    public ExtensionReplaceMethodGenerator(SourceRoot sourceRoot, List<BaseNodeMetaModel> extensionNodes) {
        super(sourceRoot);
        this.extensionNodes = extensionNodes;
    }

    @Override
    public void generate() throws Exception {
        for (BaseNodeMetaModel node : extensionNodes) {
            if (node.isAbstract()) continue;
            Pair<CompilationUnit, ClassOrInterfaceDeclaration> resolved = resolveClass(node);
            generateReplace(node, resolved.a, resolved.b);
        }
    }

    private void generateReplace(BaseNodeMetaModel nodeMetaModel, CompilationUnit cu, ClassOrInterfaceDeclaration clazz) {
        MethodDeclaration method = (MethodDeclaration) parseBodyDeclaration(
                "public boolean replace(Node node, Node replacementNode) {}");
        cu.addImport(Node.class);

        BlockStmt body = method.getBody().get();
        body.addStatement("if (node == null) { return false; }");

        int nodePropertyCount = 0;
        for (PropertyMetaModel property : nodeMetaModel.getDeclaredPropertyMetaModels()) {
            if (!property.isNode()) continue;

            String check;
            if (property.isNodeList()) {
                check = f("for (int i = 0; i < %s.size(); i++) { if (%s.get(i) == node) { %s.set(i, (%s) replacementNode); return true; } }",
                        property.getName(), property.getName(), property.getName(), property.getTypeNameGenerified());
            } else {
                check = f("if (node == %s) { %s((%s) replacementNode); return true; }",
                        property.getName(), property.getSetterMethodName(), property.getTypeNameGenerified());
            }

            if (property.isOptional()) {
                check = f("if (%s != null) { %s }", property.getName(), check);
            }
            body.addStatement(check);
            nodePropertyCount++;
        }

        body.addStatement("return super.replace(node, replacementNode);");

        if (nodePropertyCount == 0) {
            removeMethodWithSameSignature(clazz, method);
        } else {
            addOrReplaceWhenSameSignature(clazz, method);
        }
    }
}
```

- [ ] **Step 6: Run all generator tests**

Run: `mvn test -Dtest=ExtensionRemoveMethodGeneratorTest,ExtensionReplaceMethodGeneratorTest -pl .`
Expected: PASS

- [ ] **Step 7: Wire all generators into ExtensionGeneratorRunner**

Update `ExtensionGeneratorRunner.run()`:

```java
public static void run(SourceRoot sourceRoot) throws Exception {
    List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(MvelMetaModel.getNodeMetaModels(), MVEL_NODE_NAMES);
    List<BaseNodeMetaModel> drlNodes = resolveMetaModels(DrlMetaModel.getNodeMetaModels(), DRL_NODE_NAMES);

    // existing: clone + getMetaModel
    new ExtensionNodeMethodsGenerator(sourceRoot, mvelNodes, "MvelMetaModel").generate();
    new ExtensionNodeMethodsGenerator(sourceRoot, drlNodes, "DrlMetaModel").generate();

    // new: accept
    new ExtensionAcceptGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionAcceptGenerator(sourceRoot, drlNodes).generate();

    // new: property (getters/setters)
    new ExtensionPropertyGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionPropertyGenerator(sourceRoot, drlNodes).generate();

    // new: remove
    new ExtensionRemoveMethodGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionRemoveMethodGenerator(sourceRoot, drlNodes).generate();

    // new: replace
    new ExtensionReplaceMethodGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionReplaceMethodGenerator(sourceRoot, drlNodes).generate();

    sourceRoot.saveAll();
}
```

- [ ] **Step 8: Run all generator tests**

Run: `mvn test -Dtest="org.mvel3.generator.*" -pl .`
Expected: ALL PASS

- [ ] **Step 9: Commit**

```bash
git add src/main/java/org/mvel3/generator/ src/test/java/org/mvel3/generator/
git commit -m "feat: ExtensionRemove + ExtensionReplace generators, wire runner

All extension generators complete: accept, property, remove, replace.
ExtensionGeneratorRunner wired to run all generators against MVEL and DRL nodes.

Refs #531"
```

---

## Batch 3: Proof-of-concept validation

### Task 4: Run generators against fork, validate BigDecimalLiteralExpr and InfixOperatorExpr

**Files:**
- Modify: (fork) `javaparser-core/.../BigDecimalLiteralExpr.java` — generated output replaces hand-written
- Modify: (fork) `javaparser-core/.../InfixOperatorExpr.java` — generated output replaces hand-written

**Interfaces:**
- Consumes: `ExtensionGeneratorRunner.main(String[])` with fork source root path
- Produces: Validated generated boilerplate on two proof-of-concept nodes

- [ ] **Step 1: Snapshot current fork state**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel stash
git -C /Users/mdproctor/dev/javaparser-mvel log --oneline -3
```

Verify the fork is on `spike/511-extension-mode` with clean working tree.

- [ ] **Step 2: Run ExtensionGeneratorRunner against the fork**

Build MVEL3 first (to get the generator classes on the classpath):

```bash
mvn clean compile -pl .
```

Then run the generator (exact command depends on classpath — use Maven exec plugin or
direct java invocation):

```bash
mvn exec:java -Dexec.mainClass="org.mvel3.generator.ExtensionGeneratorRunner" \
    -Dexec.args="/Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java" \
    -pl .
```

- [ ] **Step 3: Diff the generated output against previous state**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel diff -- \
    "*/BigDecimalLiteralExpr.java" \
    "*/InfixOperatorExpr.java"
```

Review the diff carefully:
- **BigDecimalLiteralExpr:** should gain `accept()` with `visitExtensionNode`. No property/remove/replace changes (no declared properties). clone/getMetaModel should be unchanged (already generated).
- **InfixOperatorExpr:** should gain/update `accept()`, 5 getters, 5 setters, `remove()`, `replace()`. clone/getMetaModel should be unchanged.

- [ ] **Step 4: Compare generated setters with hand-written semantics**

For each setter on InfixOperatorExpr, verify the generated version:
1. Has `assertNotNull` where the hand-written version does (left, right, operator, arguments — yes; imperfect — no, it's boolean)
2. Has same-value short-circuit check
3. Has `notifyPropertyChange` for LEFT, RIGHT, OPERATOR, ARGUMENTS (not IMPERFECT)
4. Has parent node management for Node-typed properties (left, right, arguments)
5. Returns `this`

If the generated output differs from hand-written in semantics (not just formatting),
fix the generator before proceeding.

- [ ] **Step 5: Build the fork to verify generated code compiles**

```bash
mvn -C /Users/mdproctor/dev/javaparser-mvel clean install -DskipTests
```

Expected: BUILD SUCCESS

- [ ] **Step 6: Build and test MVEL3 to verify no regressions**

```bash
mvn clean test -pl .
```

Expected: 2298+ tests pass

- [ ] **Step 7: Commit validated generator output in the fork**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "chore: replace hand-written boilerplate with generated output

BigDecimalLiteralExpr and InfixOperatorExpr boilerplate methods are now produced
by MVEL3's extension generator pipeline instead of being hand-written.

Refs mvel/mvel#531"
```

- [ ] **Step 8: Commit in MVEL3**

```bash
git add -A
git commit -m "feat: validated extension generator pipeline — BigDecimalLiteralExpr + InfixOperatorExpr

All extension generators (accept, property, remove, replace) produce correct output
for the two proof-of-concept nodes. Generated code replaces hand-written boilerplate
in the fork. 2298 MVEL3 tests pass.

Closes #531
Refs #532 #522"
```

---

## References

- [2026-12-05-extension-generator-expansion-design.md] — design spec this plan implements
- Generator.java (fork: javaparser-core-generators) — utility methods extracted to ExtensionGenerator
- ExtensionNodeMethodsGenerator.java (fork) — pattern for all extension generators
- CoreGenerator.java:138-147 (fork) — MVEL_NODE_NAMES/DRL_NODE_NAMES
- PropertyGenerator.java (fork) — setter generation logic replicated in ExtensionPropertyGenerator
- RemoveMethodGenerator.java (fork) — remove logic replicated in ExtensionRemoveMethodGenerator
- ReplaceMethodGenerator.java (fork) — replace logic replicated in ExtensionReplaceMethodGenerator
- AcceptGenerator.java (fork) — accept pattern adapted for visitExtensionNode
- InfixOperatorExpr.java (fork) — validation target with 5 fields
- BigDecimalLiteralExpr.java (fork) — validation target with no own fields
- GitHub #531, #532, #522, #526
