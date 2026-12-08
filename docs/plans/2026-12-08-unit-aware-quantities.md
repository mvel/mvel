# Unit-Aware Quantities Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-577-unit-aware-quantities/2026-12-08-unit-aware-quantities-design.md`
**Focal issue:** #577 — unit-aware quantities in MVEL3 expressions
**Issue group:** #577, #601 (affine conversions — deferred), #602 (derived dimensions — deferred), #603 (points vs quantities — deferred)

**Goal:** Enable dimension-safe unit-qualified literals (`5s`, `5#s`, `"5"#s`) with compile-time dimension checking and runtime coercion, unblocking the 4 disabled temporal operator tests in `DrlCatchAllTest`.

**Architecture:** Remove hardcoded temporal literal tokens from the lexer. The lexer
retains standard Java `d`/`f`/`l` numeric suffix handling — `5d` is a double, `42L`
is a long. When a unit alias matching a suffix letter is imported, the **rewriter**
post-processes the literal and reinterprets it as a unit expression (the import
creates the shadow). Add `Dimension`, `UnitType<D>`, `Quantity<D>` type model in
`mvel3-core`. Add `BareSuffixExpression` and `HashTagExpression` grammar rules, with
corresponding `BareSuffixExpr`/`HashTagExpr` AST nodes. The rewriter resolves unit
identifiers via imports and lowers to static method calls (`s("5")`) or
`Quantity.of()` factory calls. Temporal operators accept `Quantity<Time>` directly.

**Tech Stack:** ANTLR4 (grammar), JavaParser-mvel (AST nodes + meta-models), Java 17+, JUnit 5 + AssertJ

## Global Constraints

- JDK 17+ required. No preview features.
- `javaparser-mvel` fork (`3.25.5-mvel3-1`) must be built locally first.
- AST nodes live in `mvel3-ast`, all other code in `mvel3-core`.
- AST node classes require generated boilerplate (constructors, visitors, meta-models) — follow the pattern of `InfixOperatorExpr` as the most recent addition.
- All tests use JUnit 5 + AssertJ. Test classes implement `TranspilerTest` where applicable.
- Build: `mvn clean install`. Test: `mvn test -Dtest=<TestClass>`.
- **d/f/l suffixes are standard Java.** The lexer does NOT override `DECIMAL_LITERAL` or `FLOAT_LITERAL`. Shadowing of `d`/`f`/`l` happens in the rewriter when a matching unit alias is imported. Without unit imports, `5d` = double, `42L` = long, `3.14f` = float — standard Java.

---

## Batch 1: Type Model — Dimension, UnitType, Quantity ✅ COMPLETED

Foundation types that everything else depends on. Pure Java — no grammar changes yet. All testable independently.

### Task 1: Dimension interfaces and UnitType<D> ✅

**Commit:** `09a48661`

- [x] **Step 1:** Write failing test for UnitType
- [x] **Step 2:** Run test to verify it fails
- [x] **Step 3:** Create the interfaces (`Dimension`, `Time`, `Length`, `Volume`, `Mass`, `UnitType<D>`, `@AliasFor`)
- [x] **Step 4:** Run test to verify it passes
- [x] **Step 5:** Commit

### Task 2: Quantity<D> record ✅

**Commit:** `8f9a4d07`

- [x] **Step 1:** Write failing tests for Quantity (including `java.time.Duration` interop and precision preservation)
- [x] **Step 2:** Run test to verify it fails
- [x] **Step 3:** Implement Quantity record with `of()`, `add()`, `subtract()`, `multiply()`, `divide()`, `in()`
- [x] **Step 4:** Run test to verify it passes (8 tests)
- [x] **Step 5:** Commit

### Task 3: TemporalUnits — built-in temporal unit types and aliases ✅

**Commit:** `a0bbc825`

- [x] **Step 1:** Write failing tests (14 tests including `toDuration()`, `fromDuration()`, `toMillis()` interop)
- [x] **Step 2:** Run test to verify it fails
- [x] **Step 3:** Implement `Seconds`, `Milliseconds`, `Minutes`, `Hours`, `Days` unit types and `TemporalUnits` alias class with `java.time.Duration` bridge
- [x] **Step 4:** Run test to verify it passes (14 tests)
- [x] **Step 5:** Commit

---

## Batch 2: Lexer — Remove Hardcoded Temporal Tokens ✅ COMPLETED

Remove the old temporal infrastructure from the grammar. The lexer keeps
standard Java `d`/`f`/`l` numeric suffixes unchanged.

### Task 4: Remove temporal tokens, parser rules, AST nodes, and all references ✅

**Commit:** `599410ce`

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — delete temporal token rules (`MILLISECOND_LITERAL`, `SECOND_LITERAL`, `MINUTE_LITERAL`, `HOUR_LITERAL`, `DAY_LITERAL`)
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — delete `temporalLiteral` and `temporalLiteralChunk` rules, remove `| temporalLiteral` from `literal` rule
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalLiteralExpr.java`
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalLiteralChunkExpr.java`
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalLiteralInfiniteChunkExpr.java`
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalChunkExpr.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalLiteralExprMetaModel.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalLiteralChunkExprMetaModel.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalLiteralInfiniteChunkExprMetaModel.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalChunkExprMetaModel.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/LiteralConverter.java` — remove `buildTemporalLiteral()`, `buildTemporalLiteralChunk()`, `stripTimeUnit()`, temporal imports
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — remove `TemporalLiteralExpr` case in `rewriteNode()`, temporal imports
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java` — remove temporal visit methods and dispatch, temporal imports
- Modify: `mvel3-core/src/main/java/org/mvel3/MvelTypeExtractor.java` — remove temporal visit methods and dispatch, temporal imports
- Modify: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java` — remove temporal meta-model registrations and fields
- Test: `mvel3-core/src/test/java/org/mvel3/units/LexerTokenTest.java`

**Interfaces:**
- Produces: Clean lexer without temporal tokens. `5s` now lexes as `DECIMAL_LITERAL("5") IDENTIFIER("s")`. `5d` still lexes as `FLOAT_LITERAL("5d")` (standard Java — unchanged). `42L` still lexes as `DECIMAL_LITERAL("42L")` (standard Java — unchanged). Clean AST without temporal nodes. Build compiles without temporal infrastructure.

- [x] **Step 1: Write failing test verifying new tokenization**

```java
package org.mvel3.units;

import org.antlr.v4.runtime.*;
import org.mvel3.parser.antlr4.Mvel3Lexer;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LexerTokenTest {

    private Mvel3Lexer lexer(String input) {
        return new Mvel3Lexer(CharStreams.fromString(input));
    }

    @Test
    void fiveS_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5s");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("s");
    }

    @Test
    void fiveMS_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5ms");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("ms");
    }

    @Test
    void fiveH_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5h");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("h");
    }

    @Test
    void fiveMin_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5min");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("min");
    }

    @Test
    void fiveD_remainsJavaDoubleLiteral() {
        // d/f/l suffixes are standard Java — NOT overridden
        Mvel3Lexer l = lexer("5d");
        Token t1 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.FLOAT_LITERAL);
        assertThat(t1.getText()).isEqualTo("5d");
    }

    @Test
    void fortyTwoL_remainsJavaLongLiteral() {
        // L suffix is standard Java — NOT overridden
        Mvel3Lexer l = lexer("42L");
        Token t1 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("42L");
    }

    @Test
    void fivePointZero_remainsFloatLiteral() {
        Mvel3Lexer l = lexer("5.0");
        Token t1 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.FLOAT_LITERAL);
        assertThat(t1.getText()).isEqualTo("5.0");
    }

    @Test
    void hashToken_preserved() {
        Mvel3Lexer l = lexer("5#s");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        Token t3 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.HASH);
        assertThat(t3.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
    }

    @Test
    void stringHashIdentifier_tokens() {
        Mvel3Lexer l = lexer("\"5\"#s");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        Token t3 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.STRING_LITERAL);
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.HASH);
        assertThat(t3.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t3.getText()).isEqualTo("s");
    }
}
```

- [x] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=LexerTokenTest -DfailIfNoTests=false`
Expected: FAIL — `5s` currently matches `SECOND_LITERAL`, not `DECIMAL_LITERAL + IDENTIFIER`

- [x] **Step 3: Remove temporal tokens from Mvel3Lexer.g4**

Delete `MILLISECOND_LITERAL`, `SECOND_LITERAL`, `MINUTE_LITERAL`, `HOUR_LITERAL`, `DAY_LITERAL` rules from `Mvel3Lexer.g4`. Do NOT touch `DECIMAL_LITERAL` or `FLOAT_LITERAL` — keep Java's d/f/l suffixes.

- [x] **Step 4: Remove temporal rules from Mvel3Parser.g4**

Delete `temporalLiteral` and `temporalLiteralChunk` rules. Remove `| temporalLiteral` from the `literal` rule.

- [x] **Step 5: Remove all temporal AST node references**

Use `ide_find_references` on `TemporalLiteralExpr`, `TemporalLiteralChunkExpr`, `TemporalChunkExpr`, `TemporalLiteralInfiniteChunkExpr` to find every file that references them, then:

1. Remove temporal methods from `LiteralConverter` (`buildTemporalLiteral()`, `buildTemporalLiteralChunk()`, `stripTimeUnit()`)
2. Remove `TemporalLiteralExpr` case from `MVELToJavaRewriter.rewriteNode()`
3. Remove temporal visit methods from `MVELPrintVisitor`
4. Remove temporal visit methods from `MvelTypeExtractor`
5. Remove temporal meta-model registrations from `MvelMetaModel`
6. Delete the 8 temporal AST node and meta-model files

- [x] **Step 6: Build to verify clean compilation**

Run: `mvn clean install -DskipTests`
Expected: PASS — all temporal references removed, generated code regenerates cleanly

- [x] **Step 7: Run lexer tests**

Run: `mvn test -pl mvel3-core -Dtest=LexerTokenTest`
Expected: PASS — `5s` → DECIMAL + IDENTIFIER, `5d` → FLOAT_LITERAL (Java double), `42L` → DECIMAL_LITERAL (Java long)

- [x] **Step 8: Run full test suite**

Run: `mvn clean test`
Expected: 0 errors, 0 failures. Tests that previously used temporal literals (e.g. `Antlr4MvelParserTest.testTemporalLiteral`) should have been removed along with the temporal infrastructure. Existing `5d` and `42L` tests MUST still pass — Java suffix behavior is preserved.

- [x] **Step 9: Commit**

```bash
git add -A
git commit -m "refactor: remove hardcoded temporal tokens and AST nodes Refs #577"
```

---

## Batch 3: Grammar — BareSuffix and HashTag Expression Rules ✅ COMPLETED

Add the new parser rules and AST nodes that enable `5s`, `5#s`, and `"5"#s`.

### Task 5: BareSuffixExpr and HashTagExpr AST nodes ✅

**Commit:** `9136729b`

**Files:**
- Create: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/BareSuffixExpr.java`
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/BareSuffixExprMetaModel.java`
- Create: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/HashTagExpr.java`
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/HashTagExprMetaModel.java`
- Modify: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java` — register new meta-models

**Interfaces:**
- Produces: `BareSuffixExpr(Expression numericLiteral, SimpleName unitName)`, `HashTagExpr(Expression expression, SimpleName tag)`

- [x] **Step 1: Create BareSuffixExpr following InfixOperatorExpr pattern**

Follow the pattern of `InfixOperatorExpr` (the most recent custom AST node addition). The node has two properties: `numericLiteral` (Expression) and `unitName` (SimpleName). Include `@AllFieldsConstructor`, `@Generated` main constructor, `accept()` visitors, `clone()`, `getMetaModel()`.

- [x] **Step 2: Create BareSuffixExprMetaModel**

Follow the pattern of `InfixOperatorExprMetaModel`. Register properties for `numericLiteral` and `unitName`.

- [x] **Step 3: Create HashTagExpr**

Same pattern. Properties: `expression` (Expression) and `tag` (SimpleName).

- [x] **Step 4: Create HashTagExprMetaModel**

Same pattern as step 2.

- [x] **Step 5: Register meta-models in MvelMetaModel**

Add `bareSuffixExprMetaModel` and `hashTagExprMetaModel` fields and their `initialize()` calls.

- [x] **Step 6: Build to verify generation and compilation**

Run: `mvn clean install -DskipTests`
Expected: PASS — extension generators produce visitor methods for new nodes

- [x] **Step 7: Commit**

```bash
git add mvel3-ast/ mvel3-core/
git commit -m "feat: add BareSuffixExpr and HashTagExpr AST nodes Refs #577"
```

### Task 6: Parser rules and visitor converters ✅

**Commit:** `929480bd`

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — add `BareSuffixExpression` and `HashTagExpression` alternatives
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/BareSuffixExpressionConverter.java`
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/HashTagExpressionConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — add `visitBareSuffixExpression()` and `visitHashTagExpression()` methods
- Test: `mvel3-core/src/test/java/org/mvel3/units/ParserTest.java`

**Interfaces:**
- Consumes: `BareSuffixExpr`, `HashTagExpr` from Task 5
- Produces: Parser that creates `BareSuffixExpr` for `5s` and `HashTagExpr` for `5#s` / `"5"#s`

- [ ] **Step 1: Write failing parse test**

```java
package org.mvel3.units;

import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.ast.expr.BareSuffixExpr;
import org.mvel3.parser.ast.expr.HashTagExpr;
import com.github.javaparser.ast.expr.Expression;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ParserTest {

    private Expression parse(String expr) {
        return Antlr4MvelParser.parseExpression(expr);
    }

    @Test
    void bareSuffix_5s_producesBareSuffixExpr() {
        Expression e = parse("5s");
        assertThat(e).isInstanceOf(BareSuffixExpr.class);
        BareSuffixExpr bse = (BareSuffixExpr) e;
        assertThat(bse.getUnitName().asString()).isEqualTo("s");
    }

    @Test
    void hashOnNumeric_5HashS_producesHashTagExpr() {
        Expression e = parse("5#s");
        assertThat(e).isInstanceOf(HashTagExpr.class);
        HashTagExpr hte = (HashTagExpr) e;
        assertThat(hte.getTag().asString()).isEqualTo("s");
    }

    @Test
    void hashOnString_producesHashTagExpr() {
        Expression e = parse("\"5\"#s");
        assertThat(e).isInstanceOf(HashTagExpr.class);
        HashTagExpr hte = (HashTagExpr) e;
        assertThat(hte.getTag().asString()).isEqualTo("s");
    }
}
```

- [x] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=ParserTest -DfailIfNoTests=false`
Expected: FAIL — parser doesn't recognise these forms

- [x] **Step 3: Add grammar rules to Mvel3Parser.g4**

Add `BareSuffixExpression` BEFORE `PrimaryExpression` (base, non-left-recursive):

```antlr
    | (DECIMAL_LITERAL | FLOAT_LITERAL) identifier                  #BareSuffixExpression
```

Note: `FLOAT_LITERAL` with d/f suffix (e.g. `5d`, `3.14f`) WILL match this rule
when followed by an identifier. The parser produces the AST node; the **rewriter**
decides whether the suffix is a Java type suffix or a unit alias based on imports.
If no unit alias matches, the rewriter leaves the original Java semantics.

Add `HashTagExpression` as a left-recursive alternative BEFORE `InlineCastExpression`:

```antlr
    | expression HASH identifier                                    #HashTagExpression
```

- [x] **Step 4: Create BareSuffixExpressionConverter**

```java
package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.expr.*;
import org.mvel3.parser.antlr4.Mvel3Parser.BareSuffixExpressionContext;
import org.mvel3.parser.ast.expr.BareSuffixExpr;

public class BareSuffixExpressionConverter {
    public static BareSuffixExpr convert(BareSuffixExpressionContext ctx,
                                          Expression numericLiteral) {
        String unitName = ctx.identifier().getText();
        return new BareSuffixExpr(numericLiteral, new SimpleName(unitName));
    }
}
```

- [x] **Step 5: Create HashTagExpressionConverter**

```java
package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.expr.*;
import org.mvel3.parser.antlr4.Mvel3Parser.HashTagExpressionContext;
import org.mvel3.parser.ast.expr.HashTagExpr;

public class HashTagExpressionConverter {
    public static HashTagExpr convert(HashTagExpressionContext ctx,
                                       Expression expression) {
        String tag = ctx.identifier().getText();
        return new HashTagExpr(expression, new SimpleName(tag));
    }
}
```

- [x] **Step 6: Add visitor methods in Mvel3ToJavaParserVisitor**

Add `visitBareSuffixExpression()` and `visitHashTagExpression()` methods that delegate to the converters.

- [x] **Step 7: Run parse test**

Run: `mvn clean test -pl mvel3-core -Dtest=ParserTest`
Expected: PASS

- [x] **Step 8: Commit**

```bash
git add mvel3-core/src/main/antlr4/ mvel3-core/src/main/java/org/mvel3/parser/antlr4/ mvel3-core/src/test/java/org/mvel3/units/
git commit -m "feat: add BareSuffix and HashTag parser rules with visitor converters Refs #577"
```

---

## Batch 4: Rewriter — Resolve Units and Transpile

Wire the new AST nodes into the rewriter so they lower to static method calls.
Also handle d/f/l suffix shadowing via imports.

### Task 7: Rewriter lowering for BareSuffixExpr, HashTagExpr, and d/f/l shadowing ✅ (partial)

**Commit:** `03c9011e` (core lowering; d/f/l shadowing and + operator deferred to integration)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — add `processBareSuffixExpr()`, `processHashTagExpr()`, and d/f/l suffix shadowing in `rewriteNode()`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java` — add print methods for new nodes
- Modify: `mvel3-core/src/main/java/org/mvel3/MvelTypeExtractor.java` — add type extraction for new nodes
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java`

**Interfaces:**
- Consumes: `BareSuffixExpr`, `HashTagExpr` from Task 5, `TemporalUnits` from Task 3
- Produces: Transpiler that lowers `5s` → `s("5")`, `5#s` → `s("5")`, `"5"#s` → `s("5")`, and when `d` is imported as a unit alias, `5d` → `d("5")` instead of double literal

- [ ] **Step 1: Write failing transpilation tests**

```java
package org.mvel3.units;

import org.mvel3.test.TranspilerTest;
import org.junit.jupiter.api.Test;

class UnitTranspilerTest implements TranspilerTest {

    @Test
    void bareSuffix_5s_transpilesToMethodCall() {
        assertTranspilation("5s", "s(\"5\")");
    }

    @Test
    void hashOnNumeric_transpilesToMethodCall() {
        assertTranspilation("5#s", "s(\"5\")");
    }

    @Test
    void hashOnString_transpilesToMethodCall() {
        assertTranspilation("\"5\"#s", "s(\"5\")");
    }

    @Test
    void bareSuffix_addition_transpilesToAddCall() {
        assertTranspilation("5s + 3ms", "s(\"5\").add(ms(\"3\"))");
    }
}
```

Note: The exact `assertTranspilation` method signature depends on the `TranspilerTest` interface. The implementer should check the existing test classes (e.g., `MVELTranspilerTest`) to see the correct testing pattern and adjust accordingly. Static imports for unit aliases must be registered in the transpiler context for these tests.

- [x] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest -DfailIfNoTests=false`
Expected: FAIL — rewriter doesn't handle new node types

- [x] **Step 3: Add rewriter cases for BareSuffixExpr and HashTagExpr**

In `MVELToJavaRewriter.rewriteNode()`, add handling for the new nodes. When the identifier resolves to a static-imported method (which is the alias case), replace the node with a `MethodCallExpr`:

```java
if (node instanceof BareSuffixExpr bareSuffix) {
    processBareSuffixExpr(bareSuffix);
}
if (node instanceof HashTagExpr hashTag) {
    processHashTagExpr(hashTag);
}
```

The `processBareSuffixExpr` method extracts the numeric value as a string and creates `MethodCallExpr(unitName, StringLiteralExpr(numericValue))`. The `processHashTagExpr` method does the same with its expression.

- [ ] **Step 4: Add d/f/l suffix shadowing**

In `rewriteNode()`, when processing `DoubleLiteralExpr` or `LongLiteralExpr`, check
if the literal text ends with a suffix letter (`d`, `D`, `f`, `F`, `l`, `L`) AND
that letter matches an imported unit alias. If yes:

1. Strip the suffix from the numeric value: `"5d"` → `"5"`, `"42L"` → `"42"`
2. Create a `MethodCallExpr` for the unit alias: `d("5")`, `L("42")`
3. Replace the literal node with the method call

If no matching import: leave the literal as standard Java.

```java
// In rewriteNode(), existing literal handling section:
if (node instanceof DoubleLiteralExpr doubleLit) {
    String text = doubleLit.getValue();
    char lastChar = text.charAt(text.length() - 1);
    if ((lastChar == 'd' || lastChar == 'D' || lastChar == 'f' || lastChar == 'F')
            && isImportedUnitAlias(String.valueOf(lastChar))) {
        String numericPart = text.substring(0, text.length() - 1);
        MethodCallExpr unitCall = new MethodCallExpr(
            null, String.valueOf(lastChar),
            NodeList.nodeList(new StringLiteralExpr(numericPart)));
        node.replace(unitCall);
    }
}
```

- [ ] **Step 5: Add `+` operator rewriting for Quantity types**

When the binary `+` operator has `Quantity<D>` operands, rewrite to `.add()` call (same pattern as BigDecimal operator overloading).

- [x] **Step 6: Add print visitor methods**

Add `visit(BareSuffixExpr)` and `visit(HashTagExpr)` to `MVELPrintVisitor` for round-trip printing.

- [x] **Step 7: Add type extraction for new nodes**

Add handling for `BareSuffixExpr` and `HashTagExpr` in `MvelTypeExtractor` — resolve the return type of the alias method to determine the quantity type.

- [x] **Step 8: Run transpilation tests**

Run: `mvn clean test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: PASS

- [x] **Step 9: Run full test suite**

Run: `mvn clean test`
Expected: PASS — all existing tests must still pass, including those using `5d`, `42L`, `3.14f` (Java suffixes preserved when no unit import shadows them)

- [x] **Step 10: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/ mvel3-core/src/main/java/org/mvel3/parser/printer/ mvel3-core/src/main/java/org/mvel3/MvelTypeExtractor.java mvel3-core/src/test/java/org/mvel3/units/
git commit -m "feat: rewriter lowering for BareSuffix, HashTag, and d/f/l shadowing Refs #577"
```

---

## Batch 5: Integration — Unblock Temporal Operator Tests ✅ COMPLETED

Wire the unit system into temporal operators and enable the 4 blocked tests.

### Task 8: Enable DrlCatchAllTest temporal tests ✅

**Commit:** `e23798fa`

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/DrlCatchAllTest.java` — remove `@Disabled` from 4 tests, update test bodies to use full compile-and-execute verification
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` — add temporal operator tests with unit args
- Test: existing tests in `DrlCatchAllTest` and `OperatorTest`

**Interfaces:**
- Consumes: All prior tasks — full pipeline from parse → AST → rewrite → compile → execute

- [x] **Step 1: Write a new integration test in OperatorTest**

```java
@Test
void afterOperatorWithTemporalQuantityArgs() {
    // "this after(5s, 10s) $a" should compile and the temporal args
    // should resolve to Quantity<Time> values
    // Test the full pipeline: parse → transpile → compile → execute
}
```

The exact test pattern should follow existing `OperatorTest` tests that test temporal operators (e.g., `testAfterOperator`).

- [x] **Step 2: Run test to verify it fails**

Expected: FAIL — the operator doesn't accept `Quantity<Time>` yet

- [x] **Step 3: Wire temporal operator to accept Quantity<Time>**

Update the `after` operator implementation to accept `Quantity<Time>` arguments. The operator extracts milliseconds via `TemporalUnits.toMillis()`.

- [x] **Step 4: Remove @Disabled from DrlCatchAllTest temporal tests**

Remove `@Disabled("blocked-by:#577 ...")` from all 4 tests. Update test bodies to use the full compile-and-execute test pattern.

- [x] **Step 5: Run the unblocked tests**

Run: `mvn test -pl mvel3-core -Dtest=DrlCatchAllTest`
Expected: 4 previously-disabled tests now PASS

- [x] **Step 6: Run full test suite**

Run: `mvn clean test`
Expected: PASS

- [x] **Step 7: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/ mvel3-core/src/main/java/
git commit -m "feat: unblock 4 temporal operator tests — unit args via Quantity<Time> Closes #577"
```

---

## References

- `docs/specs/issue-577-unit-aware-quantities/2026-12-08-unit-aware-quantities-design.md` — design spec
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — lexer grammar
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — parser grammar
- `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/InfixOperatorExpr.java` — pattern for new AST nodes
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:184-735` — rewriteNode() method
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/LiteralConverter.java` — existing literal conversion
- `mvel3-core/src/test/java/org/mvel3/tck/DrlCatchAllTest.java:28-52` — blocked tests
- `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` — operator test patterns
- GitHub #577 — focal issue
- GitHub #601 — deferred: affine conversions
- GitHub #602 — deferred: derived dimensions
- GitHub #603 — deferred: points vs quantities
