# Move Extension Visitors Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #528 — Move extension visitors from fork to MVEL3
**Issue group:** #528

**Goal:** Move 21 MVEL visitor/utility files from javaparser-mvel fork
to MVEL3, reducing the fork's diff against upstream JavaParser.

**Architecture:** Copy files verbatim (same package, no import changes),
delete from fork, rebuild both projects. The visitors import from
`com.github.javaparser.ast.visitor.*` and `org.mvel3.parser.ast.expr.*`,
both provided by the fork's Maven artifact which MVEL3 depends on.

**Tech Stack:** Java 17, Maven, JavaParser (custom fork)

## Global Constraints

- Package: `org.mvel3.parser.ast.visitor` — same in both source and target
- No import changes — all dependencies come from the fork JAR
- Fork location: `/Users/mdproctor/dev/javaparser-mvel`
- MVEL3 location: `/Users/mdproctor/dev/mvel`
- Fork must be rebuilt and installed before MVEL3 can be rebuilt

---

## Batch 1: Copy visitors to MVEL3 and verify compilation

### Task 1: Copy all 21 files from fork to MVEL3

**Files:**
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitorAdapter.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitorAdapter.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorAdapter.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorAdapter.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitorWithDefaults.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitorWithDefaults.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorWithDefaults.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorWithDefaults.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelCloneVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelEqualsVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelHashCodeVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelModifierVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlCloneVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlEqualsVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlHashCodeVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/DrlModifierVisitor.java`
- Create: `src/main/java/org/mvel3/parser/ast/visitor/MvelExpressions.java`

**Interfaces:**
- Produces: All 21 visitor/utility classes in MVEL3's source tree

- [ ] **Step 1: Create target directory**

```bash
mkdir -p src/main/java/org/mvel3/parser/ast/visitor
```

- [ ] **Step 2: Copy all 21 files**

Copy each file from the fork to MVEL3. No modifications needed — same
package declaration, same imports. Use bash `cp` here because these are
new files being created (not moving existing source files within a
project — the fork and MVEL3 are separate Maven projects, so
`ide_move_file` does not apply cross-project).

```bash
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitorAdapter.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitorAdapter.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorAdapter.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorAdapter.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitorWithDefaults.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitorWithDefaults.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorWithDefaults.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorWithDefaults.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelCloneVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelEqualsVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelHashCodeVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelModifierVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlCloneVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlEqualsVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlHashCodeVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlModifierVisitor.java src/main/java/org/mvel3/parser/ast/visitor/
cp /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelExpressions.java src/main/java/org/mvel3/parser/ast/visitor/
```

- [ ] **Step 3: Verify MVEL3 compiles with duplicate classes**

At this point both the fork JAR and MVEL3 source contain the same
classes. Java compilation should succeed — the local source takes
precedence over the JAR dependency.

```bash
mvn compile -f /Users/mdproctor/dev/mvel/pom.xml
```

Expected: BUILD SUCCESS

- [ ] **Step 4: Run MVEL3 tests**

```bash
mvn test -f /Users/mdproctor/dev/mvel/pom.xml
```

Expected: BUILD SUCCESS, all tests pass

- [ ] **Step 5: Commit MVEL3 changes**

```bash
git -C /Users/mdproctor/dev/mvel add src/main/java/org/mvel3/parser/ast/visitor/
git -C /Users/mdproctor/dev/mvel commit -m "feat: copy extension visitors from fork to MVEL3

Move 21 files (20 visitors + MvelExpressions utility) from
javaparser-mvel fork to MVEL3. Same package, no import changes.

Refs #528"
```

## Batch 2: Remove from fork and verify end-to-end

### Task 2: Delete files from fork and rebuild

**Files:**
- Delete from fork: all 21 files copied in Task 1
- Delete from fork: `VoidVisitorBridge.java` (dead code)

**Interfaces:**
- Consumes: Task 1's copied files in MVEL3
- Produces: Clean fork without extension visitors

- [ ] **Step 1: Delete 22 files from fork**

```bash
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitorAdapter.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitorAdapter.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorAdapter.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorAdapter.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelGenericVisitorWithDefaults.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelVoidVisitorWithDefaults.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorWithDefaults.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorWithDefaults.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelCloneVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelEqualsVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelHashCodeVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelModifierVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlCloneVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlEqualsVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlHashCodeVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlModifierVisitor.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/MvelExpressions.java
rm /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/VoidVisitorBridge.java
```

- [ ] **Step 2: Remove empty directory if no files remain**

```bash
rmdir /Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/ 2>/dev/null || true
```

- [ ] **Step 3: Rebuild and install fork**

```bash
mvn clean install -f /Users/mdproctor/dev/javaparser-mvel/pom.xml -DskipTests
```

Expected: BUILD SUCCESS. The fork should compile without these files —
nothing inside the fork imports from `org.mvel3.parser.ast.visitor`
(the visitors were consumers of the fork's node classes, not the other
way around).

If this fails, there is a reference inside the fork we missed.
Check the error, find the referencing file, and assess whether it
should also move to MVEL3.

- [ ] **Step 4: Rebuild MVEL3 against updated fork**

```bash
mvn clean test -f /Users/mdproctor/dev/mvel/pom.xml
```

Expected: BUILD SUCCESS, all tests pass. MVEL3 now provides these
classes from its own source rather than from the fork JAR.

- [ ] **Step 5: Commit fork changes**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "refactor: remove extension visitors — moved to MVEL3

21 visitor/utility files moved to MVEL3 repo (mvel/mvel#528).
VoidVisitorBridge deleted (unused).
The org.mvel3.parser.ast.visitor package is now empty in this fork.

Refs mvel/mvel#528"
```

## References

- [2026-12-05-move-extension-visitors-design.md] — design spec
- [MvelTypeExtractor.java] — existing MVEL3 visitor, confirms pattern
- [VariableAnalyser.java:4] — imports DrlVoidVisitorAdapter
- [VariableNameNormalizerVisitor.java:17] — imports MvelModifierVisitor
- [MVELCompiler.java:69-71] — sets Clone/Equals/HashCode factories
- [MVELPrintVisitor.java:70] — imports DrlVoidVisitor
- [TypeResolveTest.java:58] — imports MvelExpressions
- [GitHub #528] — focal issue
- [GitHub #526] — parent epic
