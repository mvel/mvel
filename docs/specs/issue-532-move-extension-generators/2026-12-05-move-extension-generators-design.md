# Move Extension Generators from Fork to MVEL3 Build

**Issue:** #532
**Epic:** #526 (Minimise javaparser-mvel fork diff)
**Date:** 2026-12-05

## Goal

Move the remaining extension generator classes from javaparser-mvel fork to MVEL3 and wire them into Maven's `generate-sources` phase. Generated output goes to `target/generated-sources/` — no generated code committed to VCS. Hand-written visitor files are deleted.

## Scope

### Generators to move

| Generator | Source (fork) | Action |
|-----------|--------------|--------|
| `ExtensionTypeCastingGenerator` | `core/node/` | Move to MVEL3, adapt to `ExtensionGenerator` base |
| `ExtensionVisitorClassGenerator` | `core/visitor/` | Move to MVEL3, adapt to `ExtensionGenerator` base |
| `ExtensionNodeMethodsGenerator` | `core/node/` | Delete from fork (already in MVEL3) |
| `ExtensionDefaultMethodGenerator` | `core/visitor/` | **Excluded** — modifies fork source, stays in fork |

### Files deleted from MVEL3 src/main/java (replaced by generation)

Visitor files in `org.mvel3.parser.ast.visitor`:

- `MvelGenericVisitor.java`, `MvelVoidVisitor.java`
- `MvelCloneVisitor.java`, `MvelVoidVisitorAdapter.java`
- `MvelGenericVisitorAdapter.java`, `MvelGenericVisitorWithDefaults.java`
- `MvelVoidVisitorWithDefaults.java`, `MvelEqualsVisitor.java`
- `MvelHashCodeVisitor.java`, `MvelModifierVisitor.java`
- `DrlGenericVisitor.java`, `DrlVoidVisitor.java`
- `DrlCloneVisitor.java`, `DrlVoidVisitorAdapter.java`
- `DrlGenericVisitorAdapter.java`, `DrlGenericVisitorWithDefaults.java`
- `DrlVoidVisitorWithDefaults.java`, `DrlEqualsVisitor.java`
- `DrlHashCodeVisitor.java`, `DrlModifierVisitor.java`

## Architecture

### Generation pipeline

```
mvn generate-sources
  └─ exec-maven-plugin runs ExtensionGeneratorRunner
       ├─ args[0]: src/main/java          (input SourceRoot)
       ├─ args[1]: target/generated-sources/extension-generators  (output SourceRoot)
       │
       ├─ Up-to-date check:
       │   Read .generator-state from output dir
       │   Compute hash(MVEL_NODE_NAMES, DRL_NODE_NAMES, fork JAR version)
       │   If hash matches → skip, exit 0
       │
       ├─ Existing generators (write to input SourceRoot):
       │   ├─ ExtensionNodeMethodsGenerator  (clone, getMetaModel)
       │   ├─ ExtensionAcceptGenerator
       │   ├─ ExtensionPropertyGenerator
       │   ├─ ExtensionRemoveMethodGenerator
       │   └─ ExtensionReplaceMethodGenerator
       │
       ├─ New generators (write to output SourceRoot):
       │   ├─ ExtensionVisitorClassGenerator
       │   │   ├─ MVEL layer: prefix="Mvel", parentPrefix=""
       │   │   │   → 10 classes in org.mvel3.parser.ast.visitor
       │   │   └─ DRL layer: prefix="Drl", parentPrefix="Mvel"
       │   │       → 10 classes in org.mvel3.parser.ast.visitor
       │   │
       │   └─ ExtensionTypeCastingGenerator
       │       ├─ MvelTypeCasting in org.mvel3.parser.ast
       │       └─ DrlTypeCasting  in org.mvel3.parser.ast
       │
       └─ Write .generator-state with current hash

build-helper-maven-plugin
  └─ adds target/generated-sources/extension-generators to compile sources
```

### Base class adaptation

`ExtensionGenerator` gains an optional `outputSourceRoot` field:

```java
public abstract class ExtensionGenerator {
    protected final SourceRoot sourceRoot;
    protected final SourceRoot outputSourceRoot;  // new

    protected ExtensionGenerator(SourceRoot sourceRoot) {
        this(sourceRoot, sourceRoot);  // backward compatible
    }

    protected ExtensionGenerator(SourceRoot sourceRoot, SourceRoot outputSourceRoot) {
        this.sourceRoot = sourceRoot;
        this.outputSourceRoot = outputSourceRoot;
    }
}
```

Existing generators are unchanged (single-SourceRoot constructor). New generators use `outputSourceRoot` for file creation.

### Incremental generation

The `.generator-state` file in the output directory stores:
1. **Input hash** (SHA-256) computed from sorted `MVEL_NODE_NAMES`, sorted `DRL_NODE_NAMES`, and fork JAR version
2. **Generation timestamp** (epoch millis)
3. **List of generated output files** (one per line)

Up-to-date check (in order):
1. `.generator-state` missing → regenerate
2. Any listed output file missing → regenerate
3. Input hash mismatch → regenerate (node names or fork version changed)
4. **Timestamp fallback:** if any input source is newer than the generation timestamp, regenerate. Inputs checked:
   - Generator `.class` files (covers logic changes not reflected in hash)
   - Fork JAR file on the classpath (covers metamodel changes)
5. All checks pass → skip

This two-layer approach means: hash catches node-set and version changes fast; timestamp comparison catches generator logic changes and JAR rebuilds that the hash doesn't cover. `mvn clean` always forces regeneration.

### ExtensionGeneratorRunner changes

```java
public static void main(String[] args) throws Exception {
    if (args.length < 2) {
        System.err.println("Usage: ExtensionGeneratorRunner <source-root> <output-root>");
        System.exit(1);
    }
    SourceRoot sourceRoot = new SourceRoot(Path.of(args[0]));
    SourceRoot outputRoot = new SourceRoot(Path.of(args[1]));

    if (isUpToDate(Path.of(args[1]))) {
        System.out.println("Extension generators: up to date, skipping.");
        return;
    }

    run(sourceRoot, outputRoot);
    writeGeneratorState(Path.of(args[1]));
}

public static void run(SourceRoot sourceRoot, SourceRoot outputRoot) throws Exception {
    List<BaseNodeMetaModel> mvelNodes = resolveMetaModels(MvelMetaModel.getNodeMetaModels(), MVEL_NODE_NAMES);
    List<BaseNodeMetaModel> drlNodes  = resolveMetaModels(DrlMetaModel.getNodeMetaModels(), DRL_NODE_NAMES);

    // Existing generators (modify src/main/java)
    new ExtensionNodeMethodsGenerator(sourceRoot, mvelNodes, "MvelMetaModel").generate();
    new ExtensionNodeMethodsGenerator(sourceRoot, drlNodes, "DrlMetaModel").generate();
    new ExtensionAcceptGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionAcceptGenerator(sourceRoot, drlNodes).generate();
    new ExtensionPropertyGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionPropertyGenerator(sourceRoot, drlNodes).generate();
    new ExtensionRemoveMethodGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionRemoveMethodGenerator(sourceRoot, drlNodes).generate();
    new ExtensionReplaceMethodGenerator(sourceRoot, mvelNodes).generate();
    new ExtensionReplaceMethodGenerator(sourceRoot, drlNodes).generate();

    // New generators (create files in target/generated-sources/)
    String mvelVisitorPkg = "org.mvel3.parser.ast.visitor";
    String mvelAstPkg     = "org.mvel3.parser.ast";

    new ExtensionVisitorClassGenerator(sourceRoot, outputRoot, mvelVisitorPkg,
            "Mvel", "", mvelNodes).generate();
    new ExtensionVisitorClassGenerator(sourceRoot, outputRoot, mvelVisitorPkg,
            "Drl", "Mvel", drlNodes).generate();

    new ExtensionTypeCastingGenerator(sourceRoot, outputRoot, mvelAstPkg,
            "MvelTypeCasting", mvelNodes).generate();
    new ExtensionTypeCastingGenerator(sourceRoot, outputRoot, mvelAstPkg,
            "DrlTypeCasting", drlNodes).generate();

    sourceRoot.saveAll();
    outputRoot.saveAll();
}
```

### Maven configuration (pom.xml)

```xml
<plugin>
    <groupId>org.codehaus.mojo</groupId>
    <artifactId>exec-maven-plugin</artifactId>
    <version>${exec-maven-plugin.version}</version>
    <executions>
        <execution>
            <id>generate-extension-sources</id>
            <phase>generate-sources</phase>
            <goals>
                <goal>java</goal>
            </goals>
            <configuration>
                <mainClass>org.mvel3.generator.ExtensionGeneratorRunner</mainClass>
                <arguments>
                    <argument>${project.basedir}/src/main/java</argument>
                    <argument>${project.build.directory}/generated-sources/extension-generators</argument>
                </arguments>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Build-helper addition:
```xml
<source>target/generated-sources/extension-generators</source>
```

## Testing

1. **Compilation validation:** `mvn clean compile` — generated visitors compile with correct signatures
2. **Behavioral equivalence:** `mvn clean test` — existing tests that use Mvel/Drl visitors pass unchanged
3. **Pre-deletion diff:** Before deleting hand-written files, diff generated output against them to confirm semantic equivalence
4. **Incremental check:** Run `mvn compile` twice — second run skips generation (verify via console output)
5. **Clean build:** `mvn clean compile` — regenerates everything from scratch

## References

- `ExtensionTypeCastingGenerator.java` (fork: `javaparser-core-generators/.../core/node/`)
- `ExtensionVisitorClassGenerator.java` (fork: `javaparser-core-generators/.../core/visitor/`)
- `ExtensionGenerator.java` (MVEL3: `org.mvel3.generator`)
- `ExtensionGeneratorRunner.java` (MVEL3: `org.mvel3.generator`)
- #526 — Epic: Minimise javaparser-mvel fork diff
- #511 — Generator extension mode (design reference)
- #519 — ExtensionNodeMethodsGenerator (prior move)
