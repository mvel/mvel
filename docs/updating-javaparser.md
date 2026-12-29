# Updating the javaparser-mvel Fork

MVEL3 uses a fork of [javaparser](https://github.com/javaparser/javaparser)
at [mvel/javaparser-mvel](https://github.com/mvel/javaparser-mvel). This page
describes how to move the fork to a new JavaParser release, and MVEL3 to the
new fork.

## Architecture

**The fork contains nothing of MVEL or DRL.** It holds places where an AST can
be extended, and corrections and improvements of the symbol solver. All of it
is meant to be offered to JavaParser. The nodes and everything that knows them
are here:

| What | Where |
|------|-------|
| Nodes, `MvelMetaModel`, `DrlMetaModel` | `mvel3-ast` |
| Generators for the nodes and their visitors | `mvel3-generators` |
| Generated visitors (`MvelCloneVisitor`, `DrlVoidVisitor`, ...) | `mvel3-core/target/generated-sources/extension-generators`, written by each build |
| Types of the nodes for the symbol solver | `MvelTypeExtractor` in `mvel3-core` |
| Printing | `MVELPrintVisitor` in `mvel3-core` |
| Registration of the visitors and of the type extractor | static initializer of `MVELCompiler` in `mvel3-core` |

Do not add a node to the fork, nor to `ALL_NODE_CLASSES` in its
`MetaModelGenerator`, and do not add a class to a `com.github.javaparser`
package from here: a package in two jars does not work on the module path.

### What MVEL3 uses of the fork

- `visitExtensionNode` of `GenericVisitor` and `VoidVisitor`, which the nodes
  call in `accept`
- `MetaModelRegistry`, where `MvelMetaModel` and `DrlMetaModel` register
- `setFactory` of `CloneVisitor`, `EqualsVisitor`, `HashCodeVisitor` and
  `TypeExtractor`
- `protected` constructors of the metamodel classes and of `SourcePrinter`, and
  `protected` methods of the visitors

### What the fork changes

| Kind | How to carry it over |
|------|----------------------|
| Generated: a constructor in the metamodel classes, one line in `clone()` of the nodes. More than 200 files | Never by hand: run the generators |
| Written by hand: the extension points above, `CloneGenerator` and `NodeMetaModelGenerator`, the symbol solver, the cache of resolved types, their tests | Port, and drop what upstream has fixed itself |
| Of the fork only: groupId, version, Java version, publishing, workflows, `README_fork.md` | Port |

See also `README_fork.md` and `doc/resolved-types-cache.md` in the fork.

## Update Procedure

### Step 1: Prepare the branch

```bash
cd /path/to/javaparser-mvel
git remote add upstream https://github.com/javaparser/javaparser.git   # once
git fetch upstream --tags

git checkout -b update/<new> javaparser-parent-<new>
```

`<old>` below is the JavaParser version that the fork is based on now.

### Step 2: Apply the changes of the fork

Apply the difference between the fork and its base, not its commits one by one:
the older ones add the MVEL nodes, and later ones remove them again.

```bash
git diff --binary javaparser-parent-<old> origin/main | git apply --3way
```

`git merge --no-commit --no-ff javaparser-parent-<new>` on a branch from
`origin/main` gives the same conflicts, and keeps the history. In a merge the
fork is `--ours` and upstream `--theirs`, the other way round than below.

Resolve the conflicts:

- **generated files** (`*MetaModel.java`, and nodes where only `clone()`
  conflicts): take the version of upstream, the generators add the rest
  ```bash
  git checkout --ours -- <file>
  ```
- **anything else**: look first whether upstream fixed the same problem. If so,
  prefer its solution and keep our test.

Read what merges without a conflict too, above all in `MethodResolutionLogic` and
in the methods that code of the fork calls: a method can return something else
than before. In 3.29.0 `ReferenceTypeImpl.getDeclaredMethods()` began to replace
the type parameters, which the fork did itself after calling it.

Look at the deleted files too. The update to 3.28.2 lost workflows, the
publishing configuration and test binaries, which had to be restored later.

### Step 3: Update the version

Set it to `<new>-mvel3-1-SNAPSHOT` in all modules. The groupId stays
`org.mvel.javaparser`.

```bash
./mvnw versions:set -DnewVersion=<new>-mvel3-1-SNAPSHOT -DgenerateBackupPoms=false
```

### Step 4: Run the code generators

```bash
./run_core_metamodel_generator.sh
./run_core_generators.sh            # also formats the code
```

Use JDK 17, as CI does: with JDK 21 the generators also change
`TokenTypes.java`, which must not be committed. CI runs them again and fails if
they change a file.

### Step 5: Build and test

```bash
./mvnw clean verify -PAlsoSlowTests
```

Run them with JDK 17 and with JDK 21, as CI does.

Then check that nothing of MVEL came back. Only the poms, the workflows,
`README_fork.md` and `doc/resolved-types-cache.md` may be listed:

```bash
git grep -IilE "mvel|drools|\bdrl"
```

### Step 6: Build MVEL3 with it

```bash
cd /path/to/javaparser-mvel && ./mvnw clean install -DskipTests
```

In the `pom.xml` of MVEL3:

```xml
<javaparser.version><new>-mvel3-1-SNAPSHOT</javaparser.version>
```

Run the tests in both modes, as CI does:

```bash
cd /path/to/mvel
mvn clean verify -Dmvel3.bytecode=off
mvn clean verify -Dmvel3.bytecode=prefer
```

What can break here:

- **a new kind of node or a new property in JavaParser**: check
  `Mvel3ToJavaParserVisitor` and its converters, `MVELPrintVisitor` and
  `MVELToJavaRewriter`
- **a changed constructor or method of `Node`, `Expression` or `Statement`**:
  the nodes in `mvel3-ast` have to follow
- **a changed base visitor**: the visitors generated by `mvel3-generators`
  extend those of JavaParser

### Step 7: Merge and publish

CI of MVEL3 builds `main` of the fork, so the fork has to be merged first. Each
push to `main` of the fork publishes a snapshot (`snapshot-deploy.yml`).

A release of the fork has a version without `-SNAPSHOT` and a tag of the same
name, e.g. `3.25.5-mvel3-2`; pushing the tag creates a draft of the GitHub
release. Afterwards set `javaparser.version` in MVEL3 to the released version.

## Changing the nodes of MVEL or DRL

This does not need a change of the fork.

1. Write the node in `mvel3-ast`, with its `*MetaModel` class, and add it to
   `MvelMetaModel` or `DrlMetaModel`. The metamodel classes say that they are
   generated, but no generator writes them any more: edit them by hand.
2. Add its name to `MVEL_NODE_NAMES` or `DRL_NODE_NAMES` in
   `ExtensionGeneratorRunner`.
3. Add it to `MvelTypeExtractor` and `MVELPrintVisitor`.
4. Build. The visitors are generated from the metamodel.

`ExtensionGeneratorRunner` can also write `accept`, `clone`, getters, setters,
`remove` and `replace` into the nodes, if it gets the source directory of
`mvel3-ast` as its second argument:

```bash
mvn install -pl mvel3-generators -am -DskipTests
mkdir -p mvel3-generators/target/visitors
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java -pl mvel3-generators \
    -Dexec.mainClass=org.mvel3.generator.ExtensionGeneratorRunner \
    -Dexec.args="mvel3-generators/target/visitors mvel3-ast/src/main/java"
```

- It replaces the methods with `@Generated` only. **A method that you edit by
  hand must lose its `@Generated`**, or the next run undoes the edit.
  `GeneratedNodesTest` fails if the nodes differ from what is generated.
- Each setter has to call `notifyPropertyChange`: without it, observers do not
  see the change, and for a property that is not a node, neither does the cache
  of resolved types. If JavaParser's `ObservableProperty` has no constant with
  the name of a property, the generator fails until the closest one is added to
  `CLOSEST_PROPERTIES` in `ExtensionPropertyGenerator`.

## Checklist

- [ ] Branch created from the tag of upstream
- [ ] Changes of the fork applied, and what upstream has fixed itself dropped
- [ ] Workflows, publishing configuration and test binaries still there
- [ ] Version updated, groupId unchanged
- [ ] Both generators run with JDK 17, and a second run changes nothing
- [ ] `./mvnw clean verify -PAlsoSlowTests` passes with JDK 17
- [ ] No MVEL or DRL in the fork
- [ ] MVEL3 tests pass with `-Dmvel3.bytecode=off` and `prefer`
- [ ] Fork merged, then `javaparser.version` updated in MVEL3

## History

| Date | From | To | Notes |
|------|------|----|-------|
| 2026-12-01 | 3.25.5-mvel3-2 | 3.28.2-mvel3-1-SNAPSHOT | The nodes of MVEL and DRL moved to MVEL3 in the weeks after |
| 2026-12-29 | 3.28.2-mvel3-1-SNAPSHOT | 3.29.0-mvel3-1-SNAPSHOT | A merge. `NameExpr.resolve()` also returns types now: use `IrBuilder.variableOf` where only a variable is meant. JavaParser has its own `LocalEnumDeclarationStmt`, which replaced the one of MVEL and `LocalEnumSolver` |
