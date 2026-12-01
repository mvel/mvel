# Updating the javaparser-mvel Fork

MVEL3 uses a fork of [javaparser](https://github.com/javaparser/javaparser)
at [mvel/javaparser-mvel](https://github.com/mvel/javaparser-mvel). The fork
adds MVEL-specific AST nodes and integrates them into javaparser's code
generation pipeline.

## Architecture

### Why a fork is necessary

JavaParser uses a code generator (`CoreGenerator` / `MetaModelGenerator`)
driven by a master type list (`ALL_NODE_CLASSES` in `MetaModelGenerator.java`).
The generator produces:

- `accept()` methods in every Node class (calls `v.visit(this, arg)`)
- `visit()` methods in GenericVisitor/VoidVisitor interfaces
- CloneVisitor, HashCodeVisitor, EqualsVisitor, ModifierVisitor implementations
- Property accessors, remove/replace/clone boilerplate (20+ generators total)

MVEL nodes must be in this list to get correct visitor dispatch, clone/equals
support, and all the generated boilerplate. Hand-writing this for 32+ nodes is
impractical and error-prone.

### What MVEL adds (3 categories)

**Category A — Generated (regenerated automatically on update):**
- `visit()` methods in all visitor interfaces/implementations
- `accept()` methods in MVEL node classes
- MetaModel registrations
- Property, remove, replace, clone boilerplate
- ObservableProperty enum additions

**Category B — Hand-written changes in upstream files (must be manually re-applied):**
- `ConcreteSyntaxModel.java` — MVEL node syntax model registrations
- `DefaultPrettyPrinterVisitor.java` — MVEL node print implementations
- `PrettyPrintVisitor.java` — MVEL node print implementations
- `DefaultVisitorAdapter.java` (symbol solver) — MVEL node adapters
- `TypeExtractor.java` (symbol solver) — MVEL type resolution

**Category C — MVEL-only files (just copy):**
- 32 AST node classes in `org.mvel3.parser.ast.expr`
- 5 visitor classes in `org.mvel3.parser.ast.visitor`

## Update Procedure

### Step 1: Prepare the branch

```bash
cd /path/to/javaparser-mvel

# Add upstream if not already present
git remote add upstream https://github.com/javaparser/javaparser.git
git fetch upstream --tags

# Branch from new upstream tag
git checkout -b rebase/<version> javaparser-parent-<version>
```

### Step 2: Copy MVEL source files (Category C)

Copy from the current fork's main branch:
- All files under `javaparser-core/src/main/java/org/mvel3/` (AST nodes + visitors)
- These are MVEL-only files, not modifications of upstream code

### Step 3: Port hand-written changes (Category B)

Apply hand-written MVEL additions to upstream files. These are maintained
as patch files in the `patches/` directory (if available), or can be
identified by diffing the fork against its upstream base tag:

```bash
# Find hand-written changes (exclude generated files)
git diff javaparser-parent-<old-version>..origin/main \
  -- javaparser-core/src/main/java \
  ':!**/visitor/Generic*' ':!**/visitor/Void*' ':!**/visitor/Clone*' \
  ':!**/visitor/HashCode*' ':!**/visitor/Equals*' ':!**/visitor/Modifier*'
```

Key files to check:
- `ConcreteSyntaxModel.java`
- `DefaultPrettyPrinterVisitor.java`
- `PrettyPrintVisitor.java`
- `DefaultVisitorAdapter.java`
- `TypeExtractor.java`

### Step 4: Add MVEL types to ALL_NODE_CLASSES

In `javaparser-core-metamodel-generator/src/main/java/.../MetaModelGenerator.java`,
add all MVEL node classes to the `ALL_NODE_CLASSES` list.

### Step 5: Update pom.xml

- Set version to `<upstream-version>-mvel3-1-SNAPSHOT`
- Ensure groupId is `org.mvel.javaparser`

### Step 6: Run the code generators

```bash
# Step 1: Generate metamodel (introspects node classes)
./run_core_metamodel_generator.sh
# Or: mvnw -P run-generators (check which profile exists)

# Step 2: Generate visitors, accept(), clone, etc.
./run_core_generators.sh
```

This regenerates all Category A files — visitor interfaces, accept() methods,
clone/hash/equals implementations — producing correct output for the new
upstream version + MVEL types.

### Step 7: Handle new upstream node types

Check if upstream added new AST node types since the last update. MVEL's
visitor adapters and default implementations may need handling for these:

```bash
# Compare ALL_NODE_CLASSES between old and new upstream
git diff javaparser-parent-<old>..javaparser-parent-<new> \
  -- '**/MetaModelGenerator.java'
```

New upstream nodes typically need no MVEL-specific handling — the generated
visitor adapters provide defaults.

### Step 8: Build and test

```bash
mvn clean install -DskipTests   # Verify compilation
mvn test -pl javaparser-core    # Run core tests
```

Common compilation issues:
- MVEL node classes using deprecated/removed upstream APIs
- New required method overrides in base classes
- Import changes from upstream package reorganization

### Step 9: Release

```bash
# Update version for release
mvn versions:set -DnewVersion=<upstream-version>-mvel3-1

# Build, test, deploy
mvn clean deploy -P run-release
```

### Step 10: Update MVEL3 dependency

In `mvel/pom.xml`:
```xml
<javaparser.version><upstream-version>-mvel3-1</javaparser.version>
```

Build and test MVEL3:
```bash
cd /path/to/mvel
mvn clean test
```

## Future Improvements

### Patch-based Category B management

Maintain hand-written changes as individual patch files:
```
patches/
  concrete-syntax-model.patch
  pretty-printer.patch
  type-extractor.patch
  visitor-adapter.patch
```

Apply during rebase: `git apply patches/*.patch`. When a patch fails, the
conflict is scoped to exactly one concern.

### Separate MVEL source root

Move MVEL nodes to `javaparser-core/src/main/java-mvel/org/mvel3/`. Configure
Maven with `build-helper-maven-plugin` to include both source roots. Makes
Category C copying a single directory operation.

### CI canary

Weekly GitHub Action that checks whether MVEL nodes compile against the
latest upstream javaparser release. Early warning of breaking changes.

## Checklist

- [ ] Branch created from upstream tag
- [ ] MVEL source files copied (Category C)
- [ ] Hand-written changes ported (Category B)
- [ ] MVEL types added to ALL_NODE_CLASSES
- [ ] pom.xml version/groupId updated
- [ ] Metamodel generator run
- [ ] Core generators run
- [ ] New upstream node types checked
- [ ] `mvn clean install` succeeds
- [ ] `mvn test -pl javaparser-core` passes
- [ ] Release deployed
- [ ] MVEL3 dependency updated
- [ ] MVEL3 tests pass

## History

| Date | From | To | Notes |
|------|------|----|-------|
| | 3.25.5-mvel3-2 | | Current version |
