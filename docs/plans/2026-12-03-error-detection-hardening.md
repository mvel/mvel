# Error Detection Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #502 — hardening: error detection quality across compiled and interpreted paths
**Issue group:** #502

**Goal:** Unify the exception hierarchy, add early detection of invalid MVEL in the shared parser layer, improve error message quality across both paths, fix post-increment/decrement bugs, fix lambda persistence corruption, and thoroughly test cross-path consistency.

**Architecture:** Create `MVELException` as the common base for all MVEL failures. Extract shared validation into `MvelValidation` utility callable from both ANTLR visitors. Add `SourcePositionMap` for javac error mapping. Fix `LambdaRuntime.initialize()` to recover from corrupt registries. Fix `ensurePrefixForm()` to preserve postfix return semantics. Create `CrossPathConsistencyTest` for thorough parity testing.

**Tech Stack:** Java 17, JUnit 5, AssertJ, ANTLR4, JavaParser (mvel fork), ASM

## Global Constraints

- JDK 17+, Maven 3.8.7+
- javaparser-mvel fork must be installed locally
- All tests run with `mvn test`; specific tests with `mvn test -Dtest=ClassName#methodName`
- ANTLR4 grammar generates to `target/generated-sources/antlr4/` during build
- Tests use `@BeforeAll` to set `MvelParser.Factory.USE_ANTLR = true`
- All commits reference #502: `Refs #502`

---

## Batch 1: Exception Hierarchy Foundation

### Task 1: Create MVELException base class and MVELParseException

**Files:**
- Create: `src/main/java/org/mvel3/MVELException.java`
- Create: `src/main/java/org/mvel3/MVELParseException.java`
- Test: `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java`

**Interfaces:**
- Produces: `MVELException(String message, String expression, int line, int column)`, `MVELException(String message, String expression, int line, int column, Throwable cause)`, getters `getExpression()`, `getLine()`, `getColumn()`
- Produces: `MVELParseException` extends `MVELException` — same constructors

- [ ] **Step 1: Write failing tests for MVELException**

```java
package org.mvel3;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MVELExceptionHierarchyTest {

    @Test
    void mvelExceptionCarriesExpressionAndPosition() {
        MVELException ex = new MVELException("test error", "x + y", 1, 5);
        assertThat(ex).isInstanceOf(RuntimeException.class);
        assertThat(ex.getMessage()).contains("test error");
        assertThat(ex.getExpression()).isEqualTo("x + y");
        assertThat(ex.getLine()).isEqualTo(1);
        assertThat(ex.getColumn()).isEqualTo(5);
    }

    @Test
    void mvelExceptionWithCause() {
        Throwable cause = new IllegalStateException("root cause");
        MVELException ex = new MVELException("wrapped", "a + b", 2, 3, cause);
        assertThat(ex.getCause()).isSameAs(cause);
    }

    @Test
    void mvelParseExceptionExtendsMvelException() {
        MVELParseException ex = new MVELParseException("bad syntax", "foo(", 1, 4);
        assertThat(ex).isInstanceOf(MVELException.class);
        assertThat(ex).isInstanceOf(RuntimeException.class);
        assertThat(ex.getExpression()).isEqualTo("foo(");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: Compilation failure — classes don't exist yet

- [ ] **Step 3: Implement MVELException**

```java
package org.mvel3;

public class MVELException extends RuntimeException {

    private final String expression;
    private final int line;
    private final int column;

    public MVELException(String message, String expression, int line, int column) {
        super(formatMessage(message, expression, line, column));
        this.expression = expression;
        this.line = line;
        this.column = column;
    }

    public MVELException(String message, String expression, int line, int column, Throwable cause) {
        super(formatMessage(message, expression, line, column), cause);
        this.expression = expression;
        this.line = line;
        this.column = column;
    }

    private static String formatMessage(String message, String expression, int line, int column) {
        if (expression == null || expression.isEmpty()) {
            return message;
        }
        return String.format("%s\n  at line %d, column %d in expression: %s", message, line, column, expression);
    }

    public String getExpression() { return expression; }
    public int getLine() { return line; }
    public int getColumn() { return column; }
}
```

- [ ] **Step 4: Implement MVELParseException**

```java
package org.mvel3;

public class MVELParseException extends MVELException {

    public MVELParseException(String message, String expression, int line, int column) {
        super(message, expression, line, column);
    }

    public MVELParseException(String message, String expression, int line, int column, Throwable cause) {
        super(message, expression, line, column, cause);
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: 3 tests PASS

- [ ] **Step 6: Commit**

```bash
git add src/main/java/org/mvel3/MVELException.java src/main/java/org/mvel3/MVELParseException.java src/test/java/org/mvel3/MVELExceptionHierarchyTest.java
git commit -m "feat: add MVELException base and MVELParseException

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 2: Update MVELTranspilerException, re-parent InterpreterException and ClassFilterException

**Files:**
- Modify: `src/main/java/org/mvel3/transpiler/MVELTranspilerException.java`
- Modify: `src/main/java/org/mvel3/interpreter/InterpreterException.java`
- Modify: `src/main/java/org/mvel3/ClassFilterException.java`
- Modify: `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java`

**Interfaces:**
- Consumes: `MVELException` from Task 1
- Produces: `MVELTranspilerException` extends `MVELException`, `InterpreterException` extends `MVELException`, `ClassFilterException` extends `MVELException`

- [ ] **Step 1: Add failing tests for updated hierarchy**

Add to `MVELExceptionHierarchyTest.java`:

```java
@Test
void transpilerExceptionExtendsMvelException() {
    MVELTranspilerException ex = new MVELTranspilerException("rewrite failed", "x !. y", 1, 3);
    assertThat(ex).isInstanceOf(MVELException.class);
    assertThat(ex.getExpression()).isEqualTo("x !. y");
}

@Test
void interpreterExceptionExtendsMvelException() {
    InterpreterException ex = new InterpreterException("eval failed", 1, 5, "x + y", "x", null);
    assertThat(ex).isInstanceOf(MVELException.class);
    assertThat(ex.getExpression()).isEqualTo("x + y");
    assertThat(ex.getLine()).isEqualTo(1);
    assertThat(ex.getColumn()).isEqualTo(5);
    assertThat(ex.getSubExpression()).isEqualTo("x");
}

@Test
void classFilterExceptionExtendsMvelException() {
    var violation = new ClassFilterException.Violation("java.lang.Runtime", 1, 10, "blocked");
    ClassFilterException ex = new ClassFilterException(List.of(violation));
    assertThat(ex).isInstanceOf(MVELException.class);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: Compilation failure or assertion failure — wrong parent classes

- [ ] **Step 3: Update MVELTranspilerException**

Replace the class body of `MVELTranspilerException` to extend `MVELException`:

```java
package org.mvel3.transpiler;

import org.mvel3.MVELException;

public class MVELTranspilerException extends MVELException {

    public MVELTranspilerException(String message, String expression, int line, int column) {
        super(message, expression, line, column);
    }

    public MVELTranspilerException(String message, String expression, int line, int column, Throwable cause) {
        super(message, expression, line, column, cause);
    }
}
```

- [ ] **Step 4: Update InterpreterException**

Re-parent `InterpreterException` to extend `MVELException`. Keep the `subExpression` field as a specialization. The existing `line`, `column`, `expression` fields now come from `MVELException`. Remove the duplicate fields and delegate to super:

```java
package org.mvel3.interpreter;

import org.mvel3.MVELException;

public class InterpreterException extends MVELException {

    private final String subExpression;

    public InterpreterException(String message, int line, int column,
                                String expression, String subExpression,
                                Throwable cause) {
        super(message, expression, line, column, cause);
        this.subExpression = subExpression;
    }

    public String getSubExpression() { return subExpression; }
}
```

- [ ] **Step 5: Update ClassFilterException**

Re-parent `ClassFilterException` to extend `MVELException`. The `Violation` record and `violations` list stay. Pass the first violation's position to super, or 0/0 if no violations:

```java
// Change: extends RuntimeException → extends MVELException
// In constructor:
public ClassFilterException(List<Violation> violations) {
    super(buildMessage(violations), "",
          violations.isEmpty() ? 0 : violations.get(0).line(),
          violations.isEmpty() ? 0 : violations.get(0).column());
    this.violations = violations;
}
```

- [ ] **Step 6: Fix compilation errors across the codebase**

Search for all catch sites and construction sites of these exceptions. The constructors changed — update callers. Use `ide_find_references` on each exception class to find all usage sites. Key files:
- `Mvel3InterpreterVisitor.java` — `createException()` and `wrapException()` helper methods that construct `InterpreterException`
- `MVELToJavaRewriter.java` — any `throw new MVELTranspilerException(...)` (currently none, but old constructor signature must still compile)
- `ClassFilterValidator.java` — constructs `ClassFilterException`

- [ ] **Step 7: Run tests to verify they pass**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: 6 tests PASS

Then run full suite: `mvn test -pl .`
Expected: All existing tests still pass

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -m "refactor: re-parent exceptions under MVELException hierarchy

MVELTranspilerException, InterpreterException, and ClassFilterException
now extend MVELException. All carry expression and position context.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 3: Create MVELCompilationException and integrate with MVELCompiler

**Files:**
- Create: `src/main/java/org/mvel3/MVELCompilationException.java`
- Modify: `src/main/java/org/mvel3/MVELCompiler.java:86-91` (compile method)
- Modify: `src/main/java/org/mvel3/MVELCompiler.java:213-232` (compileEvaluator method)
- Modify: `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java`

**Interfaces:**
- Consumes: `MVELException` from Task 1
- Produces: `MVELCompilationException` extends `MVELException` with `getJavacErrors()` accessor
- Produces: `MVELCompiler.compile()` now wraps `KieMemoryCompilerException` in `MVELCompilationException`

- [ ] **Step 1: Write failing test**

Add to `MVELExceptionHierarchyTest.java`:

```java
@Test
void compilationExceptionExtendsMvelException() {
    MVELCompilationException ex = new MVELCompilationException(
            "javac failed", "bad expression", 1, 0, "generated:5:3 missing ;");
    assertThat(ex).isInstanceOf(MVELException.class);
    assertThat(ex.getJavacErrors()).isEqualTo("generated:5:3 missing ;");
}

@Test
void compiledPathWrapsJavacErrorInMVELCompilationException() {
    // An expression that will fail javac but pass parsing
    // Using a construct that bypasses early detection
    try {
        MVEL.COMPILED.executeExpression("undefinedVar123xyz", new HashSet<>(), new HashMap<>());
        fail("Should have thrown");
    } catch (MVELCompilationException e) {
        assertThat(e.getExpression()).isEqualTo("undefinedVar123xyz");
        assertThat(e.getMessage()).doesNotContain("GeneratorEvaluator__");
    } catch (Exception e) {
        fail("Expected MVELCompilationException but got " + e.getClass().getName() + ": " + e.getMessage());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: Compilation failure — class doesn't exist; second test throws wrong exception type

- [ ] **Step 3: Implement MVELCompilationException**

```java
package org.mvel3;

public class MVELCompilationException extends MVELException {

    private final String javacErrors;

    public MVELCompilationException(String message, String expression, int line, int column, String javacErrors) {
        super(message, expression, line, column);
        this.javacErrors = javacErrors;
    }

    public MVELCompilationException(String message, String expression, int line, int column, String javacErrors, Throwable cause) {
        super(message, expression, line, column, cause);
        this.javacErrors = javacErrors;
    }

    public String getJavacErrors() { return javacErrors; }
}
```

- [ ] **Step 4: Wrap KieMemoryCompilerException in MVELCompiler.compile()**

Modify `MVELCompiler.compile()` (line 86) to catch `KieMemoryCompilerException` and wrap it:

```java
public <T, K, R> Evaluator<T, K, R> compile(CompilerParameters<T, K, R> info) {
    CompilationUnit unit = compileNoLoad(info);
    try {
        return compileEvaluator(unit, info);
    } catch (KieMemoryCompilerException e) {
        String expression = info.content() != null ? info.content() : "";
        throw new MVELCompilationException(
                "Compilation failed for expression: " + expression,
                expression, 0, 0, e.getMessage(), e);
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: All tests PASS

Then: `mvn test -pl .`
Expected: All existing tests still pass. Some tests may catch `KieMemoryCompilerException` — if they now get `MVELCompilationException` instead, that's correct (it wraps the old one). Check no tests assert on `KieMemoryCompilerException` specifically.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: add MVELCompilationException, wrap javac errors in MVELCompiler

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

## Batch 2: ANTLR Parser Error Integration

### Task 4: Make Antlr4MvelParser throw MVELParseException

**Files:**
- Modify: `src/main/java/org/mvel3/parser/antlr4/Antlr4MvelParser.java:87-117` (parseExpressionAsAntlrAST)
- Modify: `src/main/java/org/mvel3/parser/antlr4/Antlr4MvelParser.java:129-179` (parse method)
- Modify: `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java`

**Interfaces:**
- Consumes: `MVELParseException` from Task 1
- Produces: `Antlr4MvelParser.parseExpressionAsAntlrAST()` and `parse()` throw `MVELParseException` instead of raw `RuntimeException`

- [ ] **Step 1: Write failing tests**

Add to `MVELExceptionHierarchyTest.java`:

```java
@Test
void antlrParserThrowsMvelParseExceptionForInvalidSyntax() {
    assertThatThrownBy(() -> MVEL.COMPILED.executeExpression("(((", new HashSet<>(), new HashMap<>()))
            .isInstanceOf(MVELParseException.class)
            .hasMessageContaining("(((");
}

@Test
void interpretedParserThrowsMvelParseExceptionForInvalidSyntax() {
    assertThatThrownBy(() -> MVEL.INTERPRETED.executeExpression("(((", new HashSet<>(), new HashMap<>()))
            .isInstanceOf(MVELParseException.class)
            .hasMessageContaining("(((");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest#antlrParserThrowsMvelParseExceptionForInvalidSyntax -pl .`
Expected: FAIL — currently throws raw `RuntimeException`

- [ ] **Step 3: Update parseExpressionAsAntlrAST**

In `Antlr4MvelParser.parseExpressionAsAntlrAST()` (line 87-117), replace the two `RuntimeException` throws with `MVELParseException`:

```java
// Line 109: replace
throw new RuntimeException("Parse errors: " + String.join(", ", errors));
// with
throw new MVELParseException("Parse errors: " + String.join(", ", errors),
        expression, 
        errors.isEmpty() ? 0 : extractLine(errors.get(0)),
        errors.isEmpty() ? 0 : extractColumn(errors.get(0)));

// Line 115: replace
throw new RuntimeException("Parse error: " + e.getMessage(), e);
// with
throw new MVELParseException("Parse error: " + e.getMessage(), expression, 0, 0, e);
```

Add a helper to extract line/column from ANTLR error strings (format: "line N:M message"):

```java
private static int extractLine(String error) {
    if (error.startsWith("line ")) {
        int colon = error.indexOf(':');
        if (colon > 5) {
            try { return Integer.parseInt(error.substring(5, colon)); } catch (NumberFormatException e) { /* fall through */ }
        }
    }
    return 0;
}

private static int extractColumn(String error) {
    if (error.startsWith("line ")) {
        int colon = error.indexOf(':');
        int space = error.indexOf(' ', colon + 1);
        if (colon > 0 && space > colon) {
            try { return Integer.parseInt(error.substring(colon + 1, space)); } catch (NumberFormatException e) { /* fall through */ }
        }
    }
    return 0;
}
```

- [ ] **Step 4: Update parse() method**

In `Antlr4MvelParser.parse()` (line 129-179), find any `RuntimeException` throws and replace with `MVELParseException`. The `parse()` method delegates to ANTLR and collects errors — same pattern as `parseExpressionAsAntlrAST`.

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: All tests PASS

Then: `mvn test -pl .`
Expected: All existing tests still pass. Tests that catch `RuntimeException` for parse errors will still work since `MVELParseException` extends `RuntimeException` via `MVELException`.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: Antlr4MvelParser throws MVELParseException for syntax errors

Replaces raw RuntimeException with MVELParseException carrying the
original expression and ANTLR-reported line/column positions.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 5: Unify interpreter error reporting — eliminate raw exceptions

**Files:**
- Modify: `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Modify: `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java`

**Interfaces:**
- Consumes: `InterpreterException` (now extends `MVELException`)
- Produces: All throw sites in `Mvel3InterpreterVisitor` produce `InterpreterException` — no raw `RuntimeException` or `IllegalArgumentException` escapes

- [ ] **Step 1: Write failing tests for interpreter error quality**

Add to `MVELExceptionHierarchyTest.java`:

```java
@Test
void interpretedPathThrowsInterpreterExceptionForUndefinedVar() {
    assertThatThrownBy(() ->
            MVEL.INTERPRETED.executeExpression("undefinedVar123xyz", new HashSet<>(), new HashMap<>()))
            .isInstanceOf(InterpreterException.class)
            .hasMessageContaining("undefinedVar123xyz");
}

@Test
void interpretedPathThrowsInterpreterExceptionNotRawRuntimeException() {
    // "throw" in MVEL with a non-RuntimeException value currently throws raw RuntimeException
    // It should wrap in InterpreterException
    assertThatThrownBy(() ->
            MVEL.INTERPRETED.executeExpression("throw \"error message\"", new HashSet<>(), new HashMap<>()))
            .isInstanceOf(MVELException.class);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest#interpretedPathThrowsInterpreterExceptionNotRawRuntimeException -pl .`
Expected: FAIL — currently throws raw `RuntimeException` from line 781

- [ ] **Step 3: Fix raw exception sites in Mvel3InterpreterVisitor**

Find each raw throw in `Mvel3InterpreterVisitor.java` and replace:

1. **Line 277** `throw new IllegalArgumentException("Cannot convert to boolean: " + val)` → `throw createException("Cannot convert to boolean: " + val, ctx)`

2. **Line 781** `throw new RuntimeException(String.valueOf(thrown))` → `throw createException("Thrown value is not an exception: " + thrown, ctx)`

Review all other throw sites to ensure they use `createException()` or `wrapException()`. The existing `createException` method produces `InterpreterException` with expression context — this is the right pattern.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest -pl .`
Expected: All tests PASS

Then: `mvn test -pl .`
Expected: All existing tests still pass

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "fix: unify interpreter error reporting — no raw exceptions escape

All throw sites in Mvel3InterpreterVisitor now produce InterpreterException
with expression context. Eliminates raw RuntimeException and
IllegalArgumentException from the interpreter path.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

## Batch 3: Bug Fixes

### Task 6: Fix post-increment/decrement returning wrong value

**Files:**
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1085-1130`
- Modify: `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` (remove assumeTrue)

**Interfaces:**
- Consumes: `MVELToJavaRewriter.wrapUnaryWithContextWriteBack()` (line 1085)
- Produces: Post-increment/decrement expressions return the old value while writing the new value back to context

- [ ] **Step 1: Remove assumeTrue from post-increment tests**

In `Mvel3InterpreterTest.java`, find the two tests `postIncrementReturnsOldValue` and `postDecrementReturnsOldValue`. Remove the `assumeTrue` lines that skip them on COMPILED.

- [ ] **Step 2: Run tests to verify they fail on COMPILED**

Run: `mvn test -Dtest=Mvel3InterpreterTest#postIncrementReturnsOldValue -pl .`
Run: `mvn test -Dtest=Mvel3InterpreterTest#postDecrementReturnsOldValue -pl .`
Expected: FAIL on COMPILED mode — returns 6/4 instead of 5/5

- [ ] **Step 3: Fix wrapUnaryWithContextWriteBack**

In `MVELToJavaRewriter.wrapUnaryWithContextWriteBack()` (line 1085), when the unary expression is NOT a standalone `ExpressionStmt` (i.e., it's used as a value in a larger expression), the fix must:

1. Remove the `ensurePrefixForm()` call — keep the postfix operator
2. For the non-ExpressionStmt branch (where the result is used as a value): the `putMap`/`setList` wrapper already wraps the `x++` expression. Java's `x++` natively returns the old value. The issue is that `ensurePrefixForm` converts it to `++x` which returns the new value. Simply not calling `ensurePrefixForm` when the expression is used as a value should fix it.

For the `ExpressionStmt` branch (standalone `x++`), the return value doesn't matter — only the write-back matters. `ensurePrefixForm` can still be called here since the result is discarded.

```java
private void wrapUnaryWithContextWriteBack(UnaryExpr unaryExpr, String name) {
    Declaration<?> ctxDeclr = context.getEvaluatorInfo().contextDeclaration();
    Class<?> ctxClass = ctxDeclr.type().getClazz();

    boolean isStandaloneStatement = unaryExpr.getParentNode().get() instanceof ExpressionStmt;

    // Only convert to prefix for standalone statements where the return value
    // is not used. When the expression is used as a value (e.g., return x++),
    // keep postfix to preserve "return old value" semantics.
    if (isStandaloneStatement) {
        ensurePrefixForm(unaryExpr);
    }

    // ... rest of method unchanged
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=Mvel3InterpreterTest#postIncrementReturnsOldValue -pl .`
Run: `mvn test -Dtest=Mvel3InterpreterTest#postDecrementReturnsOldValue -pl .`
Expected: PASS on both COMPILED and INTERPRETED

Then: `mvn test -pl .`
Expected: All existing tests still pass

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "fix: post-increment/decrement now returns old value on compiled path

ensurePrefixForm() was converting x++ to ++x unconditionally, breaking
return-value semantics. Now only converts for standalone statements where
the return value is not used.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 7: Fix lambda persistence corruption recovery

**Files:**
- Modify: `src/main/java/org/mvel3/lambdaextractor/LambdaRuntime.java:90-104`
- Create: `src/test/java/org/mvel3/lambdaextractor/LambdaCorruptionRecoveryTest.java`

**Interfaces:**
- Consumes: `LambdaRuntime.initialize()`, `LambdaRuntime.resetAndRemoveAllPersistedFiles()`
- Produces: `initialize()` catches `RuntimeException` from corrupt snapshots and recovers gracefully

- [ ] **Step 1: Write failing test for corruption recovery**

```java
package org.mvel3.lambdaextractor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class LambdaCorruptionRecoveryTest {

    private Path registryFile;

    @BeforeEach
    void setUp() throws IOException {
        LambdaRuntime.resetSingletonForTests();
        registryFile = LambdaRuntime.defaultPersistencePath().resolve("lambda-registry.dat");
        Files.createDirectories(registryFile.getParent());
    }

    @AfterEach
    void tearDown() {
        LambdaRuntime.resetSingletonForTests();
    }

    @Test
    void corruptRegistryIsDeletedAndRuntimeInitializesCleanly() throws IOException {
        // Write a corrupt registry file with invalid method declaration
        Files.writeString(registryFile,
                "format.version=3\n" +
                "catalog.nextPhysicalId=1\n" +
                "catalog.nextLogicalId=1\n" +
                "catalog.entry.0.physicalId=0\n" +
                "catalog.entry.0.methodSignature=CORRUPT INVALID {{{{ SYNTAX\n" +
                "catalog.entry.0.normalizedBody=also corrupt\n" +
                "catalog.entry.0.imports=\n" +
                "artifact.count=0\n");

        // Should not throw — should recover gracefully
        assertThatCode(() -> LambdaRuntime.getInstance())
                .doesNotThrowAnyException();

        // Registry file should be deleted after corruption detected
        assertThat(registryFile).doesNotExist();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=LambdaCorruptionRecoveryTest -pl .`
Expected: FAIL — currently throws `UncheckedIOException` wrapping `ParseProblemException`

- [ ] **Step 3: Fix LambdaRuntime.initialize()**

Modify `LambdaRuntime.initialize()` (line 90-104) to catch `RuntimeException` in addition to `IOException`:

```java
void initialize() {
    if (config.resetOnTestStartup()) {
        resetAndRemoveAllPersistedFiles();
        return;
    }
    if (config.persistenceEnabled() && Files.exists(config.registryFile())) {
        try {
            LambdaPersistenceSnapshot snapshot = registryStore.load();
            catalog.applySnapshot(snapshot.catalog());
            persistenceManager.applyArtifacts(snapshot.artifacts());
        } catch (IOException e) {
            log.warning("Failed to load lambda registry, resetting: " + e.getMessage());
            resetAndRemoveAllPersistedFiles();
        } catch (RuntimeException e) {
            log.warning("Corrupt lambda registry detected, resetting: " + e.getMessage());
            resetAndRemoveAllPersistedFiles();
        }
    }
}
```

Note: the existing `throw new UncheckedIOException(...)` is replaced by logging + reset.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -Dtest=LambdaCorruptionRecoveryTest -pl .`
Expected: PASS

Then: `mvn test -pl .`
Expected: All existing tests still pass

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "fix: LambdaRuntime recovers gracefully from corrupt registry

Instead of throwing UncheckedIOException, initialize() now catches
both IOException and RuntimeException (ParseProblemException from
corrupt entries), logs a warning, and calls
resetAndRemoveAllPersistedFiles() to start fresh.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

## Batch 4: Shared Validation and Javac Error Mapping

### Task 8: Create MvelValidation shared utility

**Files:**
- Create: `src/main/java/org/mvel3/parser/antlr4/MvelValidation.java`
- Create: `src/test/java/org/mvel3/parser/antlr4/MvelValidationTest.java`

**Interfaces:**
- Consumes: `MVELParseException` from Task 1
- Produces: `MvelValidation.validateExpression(ParserRuleContext ctx, String expression)` — static methods for shared validation between visitors. Initially a skeleton with one validation: reject empty expressions.

- [ ] **Step 1: Write failing test**

```java
package org.mvel3.parser.antlr4;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.MVELParseException;
import org.mvel3.parser.MvelParser;

import java.util.HashMap;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MvelValidationTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    enum Mode {
        COMPILED {
            Object eval(String expr) {
                return MVEL.COMPILED.executeExpression(expr, new HashSet<>(), new HashMap<>());
            }
        },
        INTERPRETED {
            Object eval(String expr) {
                return MVEL.INTERPRETED.executeExpression(expr, new HashSet<>(), new HashMap<>());
            }
        };
        abstract Object eval(String expr);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void emptyExpressionThrowsMvelParseException(Mode mode) {
        assertThatThrownBy(() -> mode.eval(""))
                .isInstanceOf(MVELParseException.class)
                .hasMessageContaining("empty");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void whitespaceOnlyExpressionThrowsMvelParseException(Mode mode) {
        assertThatThrownBy(() -> mode.eval("   "))
                .isInstanceOf(MVELParseException.class);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MvelValidationTest -pl .`
Expected: FAIL — empty expressions may produce a different exception type or behave unexpectedly

- [ ] **Step 3: Implement MvelValidation**

```java
package org.mvel3.parser.antlr4;

import org.mvel3.MVELParseException;

public final class MvelValidation {

    private MvelValidation() {}

    public static void validateNotEmpty(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new MVELParseException("Empty or blank expression", 
                    expression != null ? expression : "", 0, 0);
        }
    }
}
```

- [ ] **Step 4: Wire validation into both paths**

Add `MvelValidation.validateNotEmpty(expression)` at the entry points:
- `MVEL.compileExpression()` (line 186) — before the `if (interpreted)` branch
- `MVEL.executeExpression()` overloads that take a String expression
- `InterpretedEvaluator.eval()` — at the start

This ensures both paths validate before diverging.

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=MvelValidationTest -pl .`
Expected: PASS

Then: `mvn test -pl .`
Expected: All existing tests still pass

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: add MvelValidation shared utility for cross-path validation

Introduces MvelValidation with validateNotEmpty() as the first shared
validation. Wired into both COMPILED and INTERPRETED entry points to
guarantee parity.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 9: Add SourcePositionMap for javac error mapping

**Files:**
- Create: `src/main/java/org/mvel3/transpiler/SourcePositionMap.java`
- Modify: `src/main/java/org/mvel3/MVELCompiler.java:86-91`
- Modify: `src/main/java/org/mvel3/transpiler/MVELTranspiler.java`
- Modify: `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java`

**Interfaces:**
- Consumes: `MVELCompilationException` from Task 3
- Produces: `SourcePositionMap` record with `expressionStartLine` and `originalExpression`. `MVELCompiler.compile()` uses it to map javac error lines back to MVEL expression positions.

- [ ] **Step 1: Write failing test**

Add to `MVELExceptionHierarchyTest.java`:

```java
@Test
void javacErrorMapsBackToMvelExpression() {
    // Force a javac error with a known expression
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", 5);
    try {
        // This expression will fail at javac level (undefined method on int)
        MVEL.COMPILED.executeExpression("x.nonExistentMethod()", new HashSet<>(), vars);
        fail("Should have thrown");
    } catch (MVELCompilationException e) {
        assertThat(e.getExpression()).contains("x.nonExistentMethod()");
        // The line should reference the MVEL expression, not generated Java
        assertThat(e.getMessage()).doesNotContain("GeneratorEvaluator__");
    }
}
```

- [ ] **Step 2: Run test — may already pass from Task 3 wrapping**

Run: `mvn test -Dtest=MVELExceptionHierarchyTest#javacErrorMapsBackToMvelExpression -pl .`

If it passes, the Task 3 wrapping is sufficient. If the message still contains generated class names, proceed with the SourcePositionMap implementation.

- [ ] **Step 3: Implement SourcePositionMap**

```java
package org.mvel3.transpiler;

public record SourcePositionMap(int expressionStartLine, String originalExpression) {

    public int mapGeneratedLineToExpressionLine(int generatedLine) {
        int offset = generatedLine - expressionStartLine;
        return Math.max(1, offset + 1);
    }
}
```

- [ ] **Step 4: Thread SourcePositionMap through the pipeline**

In `MVELTranspiler.transpileContent()`, after the `CompilationUnit` is built, calculate the expression start line by counting the lines before the MVEL expression body in the generated source. Create a `SourcePositionMap` and return it alongside the `CompilationUnit` (modify `TranspiledBlockResult` or the pipeline data flow).

In `MVELCompiler.compile()`, when catching `KieMemoryCompilerException`, use the `SourcePositionMap` to adjust line numbers in the error message.

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -pl .`
Expected: All tests PASS

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: add SourcePositionMap for javac-to-MVEL error line mapping

Maps generated Java line numbers back to approximate MVEL expression
positions in MVELCompilationException messages.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

## Batch 5: Cross-Path Consistency Testing

### Task 10: Create CrossPathConsistencyTest — arithmetic and type coercion

**Files:**
- Create: `src/test/java/org/mvel3/CrossPathConsistencyTest.java`

**Interfaces:**
- Consumes: `MVEL.COMPILED.executeExpression()`, `MVEL.INTERPRETED.executeExpression()`
- Produces: Parameterized tests asserting both paths produce identical results or identical error types

- [ ] **Step 1: Write the test class with arithmetic and type coercion tests**

```java
package org.mvel3;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mvel3.parser.MvelParser;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

class CrossPathConsistencyTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    static Set<String> imports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        return imports;
    }

    private void assertCrossPathConsistency(String expr, Map<String, Object> vars) {
        Object compiledResult = null;
        Throwable compiledException = null;
        Object interpretedResult = null;
        Throwable interpretedException = null;

        try {
            compiledResult = MVEL.COMPILED.executeExpression(expr, imports(), new HashMap<>(vars));
        } catch (Throwable t) {
            compiledException = t;
        }

        try {
            interpretedResult = MVEL.INTERPRETED.executeExpression(expr, imports(), new HashMap<>(vars));
        } catch (Throwable t) {
            interpretedException = t;
        }

        if (compiledException != null && interpretedException != null) {
            // Both threw — verify same exception family
            assertThat(compiledException.getClass().getSuperclass())
                    .as("[%s] Both paths threw but different exception types: compiled=%s, interpreted=%s",
                            expr, compiledException.getClass().getName(), interpretedException.getClass().getName())
                    .isEqualTo(interpretedException.getClass().getSuperclass());
            return;
        }

        if (compiledException != null || interpretedException != null) {
            fail("[%s] Paths disagree: compiled=%s, interpreted=%s",
                    expr,
                    compiledException != null ? compiledException.getClass().getName() + ": " + compiledException.getMessage() : compiledResult,
                    interpretedException != null ? interpretedException.getClass().getName() + ": " + interpretedException.getMessage() : interpretedResult);
            return;
        }

        // Both returned a value — values should match
        assertThat(compiledResult)
                .as("[%s] compiled=%s, interpreted=%s", expr, compiledResult, interpretedResult)
                .isEqualTo(interpretedResult);
    }

    private void assertCrossPathConsistency(String expr) {
        assertCrossPathConsistency(expr, new HashMap<>());
    }

    // === Division by zero ===

    @ParameterizedTest
    @ValueSource(strings = {"10 / 0", "10.0 / 0", "10 / 0.0", "10.0 / 0.0"})
    void divisionByZero(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Overflow ===

    @ParameterizedTest
    @ValueSource(strings = {
            "2147483647 + 1",    // Integer.MAX_VALUE + 1
            "-2147483648 - 1",   // Integer.MIN_VALUE - 1
            "2147483647 * 2"     // Integer overflow in multiplication
    })
    void integerOverflow(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Type coercion ===

    @ParameterizedTest
    @ValueSource(strings = {
            "1 + 1.0",           // int + double
            "1 + 1L",            // int + long
            "\"hello\" + 1",     // string + int
            "true == 1",         // boolean == int
            "null == null",      // null equality
    })
    void typeCoercion(String expr) {
        assertCrossPathConsistency(expr);
    }
}
```

- [ ] **Step 2: Run tests**

Run: `mvn test -Dtest=CrossPathConsistencyTest -pl .`
Expected: Some may pass, some may fail (revealing inconsistencies)

- [ ] **Step 3: For each failure — determine if it's a bug to fix or a known gap to file**

Document findings. Fix straightforward inconsistencies inline. File issues for larger gaps.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "test: add CrossPathConsistencyTest — arithmetic and type coercion

Tests both paths produce identical results or identical error types for
division by zero, overflow, and type coercion edge cases.

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 11: Extend CrossPathConsistencyTest — null handling, unicode, invalid syntax, nesting

**Files:**
- Modify: `src/test/java/org/mvel3/CrossPathConsistencyTest.java`

**Interfaces:**
- Consumes: Same `assertCrossPathConsistency` helper from Task 10

- [ ] **Step 1: Add null handling tests**

```java
// === Null handling ===

@ParameterizedTest
@ValueSource(strings = {
        "null == null",
        "null != null",
        "null == 1",
        "1 == null",
})
void nullComparisons(String expr) {
    assertCrossPathConsistency(expr);
}
```

- [ ] **Step 2: Add unicode tests**

```java
// === Unicode ===

@ParameterizedTest
@ValueSource(strings = {
        "\"hello \\u0041\"",          // Unicode escape in string
        "\"caf\\u00E9\"",             // accented character
})
void unicodeInStrings(String expr) {
    assertCrossPathConsistency(expr);
}
```

- [ ] **Step 3: Add invalid syntax tests**

```java
// === Invalid syntax — both should throw ===

@ParameterizedTest
@ValueSource(strings = {
        "((",
        "1 +",
        "+ 1",
        "1 2",
})
void invalidSyntaxBothThrow(String expr) {
    assertCrossPathConsistency(expr);
}
```

- [ ] **Step 4: Add deep nesting tests**

```java
// === Deep nesting ===

@ParameterizedTest
@ValueSource(strings = {
        "1 == 1 ? 2 == 2 ? 3 : 4 : 5",   // nested ternary
        "((((((1 + 2))))))",                // deeply nested parens
})
void deepNesting(String expr) {
    assertCrossPathConsistency(expr);
}
```

- [ ] **Step 5: Run tests, fix or file issues for failures**

Run: `mvn test -Dtest=CrossPathConsistencyTest -pl .`

For each failure: determine if it's a bug to fix here or a gap to file. Fix straightforward issues inline.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "test: extend CrossPathConsistencyTest — null, unicode, syntax, nesting

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

## Batch 6: Final Verification

### Task 12: Full test suite verification and cleanup

**Files:**
- Possibly modify any files where cross-path testing revealed fixable inconsistencies

- [ ] **Step 1: Run full test suite**

Run: `mvn clean test -pl .`
Expected: All tests pass. Document final test counts.

- [ ] **Step 2: Verify exception hierarchy is complete**

Check that every throw site in the compilation pipeline produces an `MVELException` subclass:
- `Antlr4MvelParser` → `MVELParseException`
- `Mvel3InterpreterVisitor` → `InterpreterException` (extends `MVELException`)
- `MVELToJavaRewriter` → `MVELTranspilerException` (extends `MVELException`)
- `MVELCompiler.compile()` → wraps `KieMemoryCompilerException` in `MVELCompilationException`
- `ClassFilterValidator` → `ClassFilterException` (extends `MVELException`)

Use `ide_find_references` on `KieMemoryCompilerException` to verify no raw instances escape to callers.

- [ ] **Step 3: Update HANDOFF.md**

Update `HANDOFF.md` with what was done in this issue: exception hierarchy, error reporting improvements, bug fixes, lambda corruption fix, cross-path consistency findings.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "chore: final verification and HANDOFF update for #502

Refs #502

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

## References

- `docs/specs/issue-502-error-detection-hardening/2026-12-03-error-detection-hardening-design.md` — design spec
- `docs/specs/issue-502-error-detection-hardening/decisions.md` — D1-D7
- `src/main/java/org/mvel3/MVELCompiler.java:86-91` — compile() entry point
- `src/main/java/org/mvel3/MVELCompiler.java:213-232` — compileEvaluator() javac path
- `src/main/java/org/mvel3/MVELCompiler.java:292-299` — compileEvaluatorClass() javac invocation
- `src/main/java/org/mvel3/transpiler/MVELTranspilerException.java:19-28` — existing unused exception
- `src/main/java/org/mvel3/interpreter/InterpreterException.java:3-28` — existing exception with line/column
- `src/main/java/org/mvel3/ClassFilterException.java:28-76` — existing exception with Violation record
- `src/main/java/org/mvel3/javacompiler/KieMemoryCompilerException.java:19-28` — to be partially replaced
- `src/main/java/org/mvel3/parser/antlr4/Antlr4MvelParser.java:87-117` — raw RuntimeException throws
- `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1085-1130` — ensurePrefixForm bug
- `src/main/java/org/mvel3/lambdaextractor/LambdaRuntime.java:90-104` — initialize() corruption path
- `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — existing parameterized tests
- GitHub #502 — focal issue
- GitHub #499 — parent issue that revealed the 100 compiled-path skips
