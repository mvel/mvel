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

**Architecture:** Remove hardcoded temporal literal tokens from the lexer. Add `Dimension`, `UnitType<D>`, `Quantity<D>` type model in `mvel3-core`. Add `BareSuffixExpression` and `HashTagExpression` grammar rules, with corresponding `BareSuffixExpr`/`HashTagExpr` AST nodes. The rewriter resolves unit identifiers via imports and lowers to static method calls (`s("5")`) or `Quantity.of()` factory calls. Temporal operators accept `Quantity<Time>` directly.

**Tech Stack:** ANTLR4 (grammar), JavaParser-mvel (AST nodes + meta-models), Java 17+, JUnit 5 + AssertJ

## Global Constraints

- JDK 17+ required. No preview features.
- `javaparser-mvel` fork (`3.25.5-mvel3-1`) must be built locally first.
- AST nodes live in `mvel3-ast`, all other code in `mvel3-core`.
- AST node classes require generated boilerplate (constructors, visitors, meta-models) — follow the pattern of `InfixOperatorExpr` as the most recent addition.
- All tests use JUnit 5 + AssertJ. Test classes implement `TranspilerTest` where applicable.
- Build: `mvn clean install`. Test: `mvn test -Dtest=<TestClass>`.

---

## Batch 1: Type Model — Dimension, UnitType, Quantity

Foundation types that everything else depends on. Pure Java — no grammar changes yet. All testable independently.

### Task 1: Dimension interfaces and UnitType<D>

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/Dimension.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Time.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Length.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Volume.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Mass.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/UnitType.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/AliasFor.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTypeTest.java`

**Interfaces:**
- Produces: `Dimension` (marker interface), `Time extends Dimension`, `Length extends Dimension`, `Volume extends Dimension`, `Mass extends Dimension`, `UnitType<D extends Dimension>` with `BigDecimal siFactor()`, `@AliasFor(Class<? extends UnitType<?>> value())` annotation

- [ ] **Step 1: Write failing test for UnitType**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class UnitTypeTest {

    @Test
    void secondsHasSIFactorOfOne() {
        UnitType<Time> seconds = new Seconds();
        assertThat(seconds.siFactor()).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void minutesHasSIFactorOfSixty() {
        UnitType<Time> minutes = new Minutes();
        assertThat(minutes.siFactor()).isEqualByComparingTo(new BigDecimal("60"));
    }

    static class Seconds implements UnitType<Time> {
        @Override
        public BigDecimal siFactor() { return BigDecimal.ONE; }
    }

    static class Minutes implements UnitType<Time> {
        @Override
        public BigDecimal siFactor() { return new BigDecimal("60"); }
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=UnitTypeTest -DfailIfNoTests=false`
Expected: FAIL — `Dimension`, `Time`, `UnitType` do not exist

- [ ] **Step 3: Create the interfaces**

```java
// Dimension.java
package org.mvel3.units;
public interface Dimension {}

// Time.java
package org.mvel3.units;
public interface Time extends Dimension {}

// Length.java
package org.mvel3.units;
public interface Length extends Dimension {}

// Volume.java
package org.mvel3.units;
public interface Volume extends Dimension {}

// Mass.java
package org.mvel3.units;
public interface Mass extends Dimension {}

// UnitType.java
package org.mvel3.units;
import java.math.BigDecimal;
public interface UnitType<D extends Dimension> {
    BigDecimal siFactor();
}

// AliasFor.java
package org.mvel3.units;
import java.lang.annotation.*;
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AliasFor {
    Class<? extends UnitType<?>> value();
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=UnitTypeTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/ mvel3-core/src/test/java/org/mvel3/units/
git commit -m "feat: add Dimension, UnitType<D>, and @AliasFor foundation types Refs #577"
```

### Task 2: Quantity<D> record

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/Quantity.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java`

**Interfaces:**
- Consumes: `Dimension`, `UnitType<D>` from Task 1
- Produces: `Quantity<D extends Dimension>` record with `of(String, UnitType<D>)`, `add(Quantity<D>)`, `subtract(Quantity<D>)`, `multiply(BigDecimal)`, `divide(BigDecimal)`, `in(UnitType<D>)`

- [ ] **Step 1: Write failing tests for Quantity**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class QuantityTest {

    static class Metres implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
    }

    static class Feet implements UnitType<Length> {
        @Override public BigDecimal siFactor() { return new BigDecimal("0.3048"); }
    }

    static class Seconds implements UnitType<Time> {
        @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
    }

    @Test
    void ofConvertsToSIBase() {
        Quantity<Length> fiveFeet = Quantity.of("5", new Feet());
        assertThat(fiveFeet.siValue()).isEqualByComparingTo(new BigDecimal("1.5240"));
    }

    @Test
    void addSameDimension() {
        Quantity<Length> fiveMetres = Quantity.of("5", new Metres());
        Quantity<Length> tenFeet = Quantity.of("10", new Feet());
        Quantity<Length> sum = fiveMetres.add(tenFeet);
        assertThat(sum.siValue()).isEqualByComparingTo(new BigDecimal("8.0480"));
    }

    @Test
    void subtractSameDimension() {
        Quantity<Length> ten = Quantity.of("10", new Metres());
        Quantity<Length> three = Quantity.of("3", new Metres());
        assertThat(ten.subtract(three).siValue()).isEqualByComparingTo(new BigDecimal("7"));
    }

    @Test
    void convertToTargetUnit() {
        Quantity<Length> threeMetres = Quantity.of("3", new Metres());
        BigDecimal inFeet = threeMetres.in(new Feet());
        assertThat(inFeet).isEqualByComparingTo(new BigDecimal("9.84"));
    }

    @Test
    void multiplyByScalar() {
        Quantity<Length> two = Quantity.of("2", new Metres());
        Quantity<Length> six = two.multiply(new BigDecimal("3"));
        assertThat(six.siValue()).isEqualByComparingTo(new BigDecimal("6"));
    }

    // Compile-time safety: this should NOT compile
    // Quantity<Length> m = Quantity.of("5", new Metres());
    // Quantity<Time> s = Quantity.of("3", new Seconds());
    // m.add(s); // ERROR: Quantity<Length>.add(Quantity<Time>) does not type-check
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=QuantityTest -DfailIfNoTests=false`
Expected: FAIL — `Quantity` does not exist

- [ ] **Step 3: Implement Quantity record**

```java
package org.mvel3.units;

import java.math.BigDecimal;
import java.math.MathContext;

public record Quantity<D extends Dimension>(BigDecimal siValue, UnitType<D> unit) {

    public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si = raw.multiply(unit.siFactor());
        return new Quantity<>(si, unit);
    }

    public Quantity<D> add(Quantity<D> other) {
        return new Quantity<>(siValue.add(other.siValue), unit);
    }

    public Quantity<D> subtract(Quantity<D> other) {
        return new Quantity<>(siValue.subtract(other.siValue), unit);
    }

    public Quantity<D> multiply(BigDecimal scalar) {
        return new Quantity<>(siValue.multiply(scalar), unit);
    }

    public Quantity<D> divide(BigDecimal scalar) {
        return new Quantity<>(siValue.divide(scalar, MathContext.DECIMAL128), unit);
    }

    public BigDecimal in(UnitType<D> targetUnit) {
        return siValue.divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=QuantityTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Quantity.java mvel3-core/src/test/java/org/mvel3/units/QuantityTest.java
git commit -m "feat: add Quantity<D> record with SI conversion and dimension-safe arithmetic Refs #577"
```

### Task 3: TemporalUnits — built-in temporal unit types and aliases

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/temporal/Seconds.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/temporal/Milliseconds.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/temporal/Minutes.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/temporal/Hours.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/temporal/Days.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/temporal/TemporalUnits.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/temporal/TemporalUnitsTest.java`

**Interfaces:**
- Consumes: `Dimension`, `Time`, `UnitType<D>`, `Quantity<D>`, `@AliasFor` from Tasks 1-2
- Produces: `Seconds`, `Milliseconds`, `Minutes`, `Hours`, `Days` (each implements `UnitType<Time>`), `TemporalUnits` (static alias methods: `s()`, `sec()`, `ms()`, `min()`, `h()`, `hr()`, `d()`, `days()`, `toMillis(Quantity<Time>)`)

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.units.temporal;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Quantity;
import org.mvel3.units.Time;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class TemporalUnitsTest {

    @Test
    void fiveSecondsAlias() {
        Quantity<Time> q = TemporalUnits.s("5");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void threeMinutesAlias() {
        Quantity<Time> q = TemporalUnits.min("3");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("180"));
    }

    @Test
    void twoHoursAlias() {
        Quantity<Time> q = TemporalUnits.h("2");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("7200"));
    }

    @Test
    void fiveHundredMillisAlias() {
        Quantity<Time> q = TemporalUnits.ms("500");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("0.500"));
    }

    @Test
    void threeDaysAlias() {
        Quantity<Time> q = TemporalUnits.days("3");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("259200"));
    }

    @Test
    void toMillisConversion() {
        Quantity<Time> fiveSeconds = TemporalUnits.s("5");
        assertThat(TemporalUnits.toMillis(fiveSeconds)).isEqualTo(5000L);
    }

    @Test
    void addDifferentTemporalUnits() {
        Quantity<Time> threeHours = TemporalUnits.h("3");
        Quantity<Time> thirtyMinutes = TemporalUnits.min("30");
        Quantity<Time> total = threeHours.add(thirtyMinutes);
        assertThat(TemporalUnits.toMillis(total)).isEqualTo(12600000L);
    }

    @Test
    void dAliasForDays() {
        Quantity<Time> q = TemporalUnits.d("1");
        assertThat(q.siValue()).isEqualByComparingTo(new BigDecimal("86400"));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=TemporalUnitsTest -DfailIfNoTests=false`
Expected: FAIL — temporal unit classes don't exist

- [ ] **Step 3: Implement temporal unit types and alias class**

```java
// Seconds.java
package org.mvel3.units.temporal;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;
public class Seconds implements UnitType<Time> {
    @Override public BigDecimal siFactor() { return BigDecimal.ONE; }
}

// Milliseconds.java
package org.mvel3.units.temporal;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;
public class Milliseconds implements UnitType<Time> {
    @Override public BigDecimal siFactor() { return new BigDecimal("0.001"); }
}

// Minutes.java
package org.mvel3.units.temporal;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;
public class Minutes implements UnitType<Time> {
    @Override public BigDecimal siFactor() { return new BigDecimal("60"); }
}

// Hours.java
package org.mvel3.units.temporal;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;
public class Hours implements UnitType<Time> {
    @Override public BigDecimal siFactor() { return new BigDecimal("3600"); }
}

// Days.java
package org.mvel3.units.temporal;
import org.mvel3.units.Time;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;
public class Days implements UnitType<Time> {
    @Override public BigDecimal siFactor() { return new BigDecimal("86400"); }
}

// TemporalUnits.java
package org.mvel3.units.temporal;
import org.mvel3.units.AliasFor;
import org.mvel3.units.Quantity;
import org.mvel3.units.Time;
import java.math.BigDecimal;

public class TemporalUnits {
    private static final BigDecimal MILLIS_PER_SECOND = new BigDecimal("1000");

    @AliasFor(Seconds.class) public static Quantity<Time> s(String v) { return Quantity.of(v, new Seconds()); }
    @AliasFor(Seconds.class) public static Quantity<Time> sec(String v) { return s(v); }
    @AliasFor(Milliseconds.class) public static Quantity<Time> ms(String v) { return Quantity.of(v, new Milliseconds()); }
    @AliasFor(Minutes.class) public static Quantity<Time> min(String v) { return Quantity.of(v, new Minutes()); }
    @AliasFor(Hours.class) public static Quantity<Time> h(String v) { return Quantity.of(v, new Hours()); }
    @AliasFor(Hours.class) public static Quantity<Time> hr(String v) { return h(v); }
    @AliasFor(Days.class) public static Quantity<Time> d(String v) { return Quantity.of(v, new Days()); }
    @AliasFor(Days.class) public static Quantity<Time> days(String v) { return d(v); }

    public static long toMillis(Quantity<Time> q) {
        return q.siValue().multiply(MILLIS_PER_SECOND).longValue();
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=TemporalUnitsTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/temporal/ mvel3-core/src/test/java/org/mvel3/units/temporal/
git commit -m "feat: add built-in temporal unit types and TemporalUnits alias class Refs #577"
```

---

## Batch 2: Lexer — Remove Hardcoded Temporal Tokens and d/f/l Suffixes

Remove the old temporal infrastructure from the grammar and reclaim `d`/`f`/`l`.

### Task 4: Remove temporal literal tokens from lexer and parser

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — delete lines 34-54 (temporal tokens)
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — delete `temporalLiteral` rule (lines 42-52), remove `temporalLiteral` from `literal` rule (line 39)
- Test: `mvel3-core/src/test/java/org/mvel3/units/LexerTokenTest.java`

**Interfaces:**
- Produces: Clean lexer without temporal tokens. `5s` now lexes as `DECIMAL_LITERAL("5") IDENTIFIER("s")`.

- [ ] **Step 1: Write failing test verifying new tokenization**

```java
package org.mvel3.units;

import org.antlr.v4.runtime.*;
import org.mvel3.parser.antlr4.Mvel3Lexer;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LexerTokenTest {

    @Test
    void fiveS_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString("5s"));
        Token t1 = lexer.nextToken();
        Token t2 = lexer.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("s");
    }

    @Test
    void fiveMS_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString("5ms"));
        Token t1 = lexer.nextToken();
        Token t2 = lexer.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("ms");
    }

    @Test
    void fiveD_lexesAsDecimalThenIdentifier_notDoubleLiteral() {
        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString("5d"));
        Token t1 = lexer.nextToken();
        Token t2 = lexer.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("d");
    }

    @Test
    void fivePointZero_remainsFloatLiteral() {
        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString("5.0"));
        Token t1 = lexer.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.FLOAT_LITERAL);
        assertThat(t1.getText()).isEqualTo("5.0");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=LexerTokenTest -DfailIfNoTests=false`
Expected: FAIL — `5s` currently matches `SECOND_LITERAL`, not `DECIMAL_LITERAL + IDENTIFIER`. `5d` matches `FLOAT_LITERAL` with `d` suffix.

- [ ] **Step 3: Remove temporal tokens from Mvel3Lexer.g4**

Delete lines 34-54 (the `MILLISECOND_LITERAL`, `SECOND_LITERAL`, `MINUTE_LITERAL`, `HOUR_LITERAL`, `DAY_LITERAL` rules).

- [ ] **Step 4: Remove temporal rules from Mvel3Parser.g4**

Delete `temporalLiteral` and `temporalLiteralChunk` rules (lines 42-52). Remove `| temporalLiteral` from the `literal` rule (line 39).

- [ ] **Step 5: Override d/f/l numeric suffix rules in Mvel3Lexer.g4**

Add overrides that strip `[lL]?`, `[fFdD]?` suffixes from the imported `JavaLexer.g4` rules:

```antlr
// Override JavaLexer — remove d/f/l suffixes to reclaim for unit aliases
DECIMAL_LITERAL
    : ('0' | [1-9] (Digits? | '_'+ Digits))
    ;

FLOAT_LITERAL
    : (Digits '.' Digits? | '.' Digits) ExponentPart?
    | Digits ExponentPart
    ;
```

- [ ] **Step 6: Rebuild and run lexer tests**

Run: `mvn clean test -pl mvel3-core -Dtest=LexerTokenTest`
Expected: PASS — ANTLR regenerates lexer, new tokenization works

- [ ] **Step 7: Run full test suite to find breakage**

Run: `mvn clean test`
Expected: Some tests that use temporal literals or `5d`/`5L` will fail — these are expected breakages to fix in subsequent tasks.

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/antlr4/ mvel3-core/src/test/java/org/mvel3/units/LexerTokenTest.java
git commit -m "feat: remove hardcoded temporal tokens, reclaim d/f/l from numeric suffixes Refs #577"
```

### Task 5: Remove temporal AST nodes and related code

**Files:**
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalLiteralExpr.java`
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalLiteralChunkExpr.java`
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalLiteralInfiniteChunkExpr.java`
- Delete: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/TemporalChunkExpr.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalLiteralExprMetaModel.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalLiteralChunkExprMetaModel.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalLiteralInfiniteChunkExprMetaModel.java`
- Delete: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/TemporalChunkExprMetaModel.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/LiteralConverter.java` — remove `buildTemporalLiteral()`, `buildTemporalLiteralChunk()`, `stripTimeUnit()`
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — remove `TemporalLiteralExpr` case in `rewriteNode()`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java` — remove `TemporalLiteral*` visitor methods
- Modify: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java` — remove temporal meta-model registrations
- Modify: Generated visitor files in `mvel3-core/target/generated-sources/extension-generators/` — remove temporal visitor methods (regenerated by build)

**Interfaces:**
- Consumes: Nothing new
- Produces: Clean AST without temporal nodes. Build compiles without temporal infrastructure.

- [ ] **Step 1: Identify all references to temporal AST nodes**

Use `ide_find_references` on `TemporalLiteralExpr`, `TemporalLiteralChunkExpr`, `TemporalChunkExpr`, `TemporalLiteralInfiniteChunkExpr` to find every file that references them.

- [ ] **Step 2: Remove temporal methods from LiteralConverter**

Remove `buildTemporalLiteral()`, `buildTemporalLiteralChunk()`, `stripTimeUnit()`, and the `temporalLiteral` case from `convertLiteral()`.

- [ ] **Step 3: Remove temporal case from MVELToJavaRewriter.rewriteNode()**

Find and remove the `TemporalLiteralExpr` handling in `rewriteNode()` (the code that transpiles `3h30m` → `Duration.ofHours(3).plusMinutes(30)`).

- [ ] **Step 4: Remove temporal visitor methods from MVELPrintVisitor**

Remove `visit(TemporalLiteralExpr)`, `visit(TemporalLiteralChunkExpr)`, etc.

- [ ] **Step 5: Remove temporal meta-model registrations from MvelMetaModel**

Remove `temporalLiteralExprMetaModel`, `temporalLiteralChunkExprMetaModel`, `temporalLiteralInfiniteChunkExprMetaModel`, `temporalChunkExprMetaModel` fields and their `initialize()` calls.

- [ ] **Step 6: Delete temporal AST node classes and their meta-models**

Delete the 8 files listed above (4 AST nodes + 4 meta-models).

- [ ] **Step 7: Build to verify clean compilation**

Run: `mvn clean install -DskipTests`
Expected: PASS — all temporal references removed, generated code regenerates cleanly

- [ ] **Step 8: Run full test suite**

Run: `mvn clean test`
Expected: Tests that relied on temporal literal parsing will fail (expected — they'll be fixed in Batch 3 when the new grammar is in place). The 4 `DrlCatchAllTest` tests are already `@Disabled`.

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "refactor: remove hardcoded temporal AST nodes and related code Refs #577"
```

---

## Batch 3: Grammar — BareSuffix and HashTag Expression Rules

Add the new parser rules and AST nodes that enable `5s`, `5#s`, and `"5"#s`.

### Task 6: BareSuffixExpr and HashTagExpr AST nodes

**Files:**
- Create: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/BareSuffixExpr.java`
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/BareSuffixExprMetaModel.java`
- Create: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/HashTagExpr.java`
- Create: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/HashTagExprMetaModel.java`
- Modify: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/MvelMetaModel.java` — register new meta-models

**Interfaces:**
- Produces: `BareSuffixExpr(Expression numericLiteral, SimpleName unitName)`, `HashTagExpr(Expression expression, SimpleName tag)`

- [ ] **Step 1: Create BareSuffixExpr following InfixOperatorExpr pattern**

Follow the pattern of `InfixOperatorExpr` (the most recent custom AST node addition). The node has two properties: `numericLiteral` (Expression) and `unitName` (SimpleName). Include `@AllFieldsConstructor`, `@Generated` main constructor, `accept()` visitors, `clone()`, `getMetaModel()`.

- [ ] **Step 2: Create BareSuffixExprMetaModel**

Follow the pattern of `InfixOperatorExprMetaModel`. Register properties for `numericLiteral` and `unitName`.

- [ ] **Step 3: Create HashTagExpr**

Same pattern. Properties: `expression` (Expression) and `tag` (SimpleName).

- [ ] **Step 4: Create HashTagExprMetaModel**

Same pattern as step 2.

- [ ] **Step 5: Register meta-models in MvelMetaModel**

Add `bareSuffixExprMetaModel` and `hashTagExprMetaModel` fields and their `initialize()` calls.

- [ ] **Step 6: Build to verify generation and compilation**

Run: `mvn clean install -DskipTests`
Expected: PASS — extension generators produce visitor methods for new nodes

- [ ] **Step 7: Commit**

```bash
git add mvel3-ast/ mvel3-core/
git commit -m "feat: add BareSuffixExpr and HashTagExpr AST nodes Refs #577"
```

### Task 7: Parser rules and visitor converters

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — add `BareSuffixExpression` and `HashTagExpression` alternatives
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/BareSuffixExpressionConverter.java`
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/HashTagExpressionConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — add `visitBareSuffixExpression()` and `visitHashTagExpression()` methods
- Test: `mvel3-core/src/test/java/org/mvel3/units/ParserTest.java`

**Interfaces:**
- Consumes: `BareSuffixExpr`, `HashTagExpr` from Task 6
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

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=ParserTest -DfailIfNoTests=false`
Expected: FAIL — parser doesn't recognise these forms

- [ ] **Step 3: Add grammar rules to Mvel3Parser.g4**

Add `BareSuffixExpression` BEFORE `PrimaryExpression` (base, non-left-recursive):

```antlr
    | (DECIMAL_LITERAL | FLOAT_LITERAL) identifier                  #BareSuffixExpression
```

Add `HashTagExpression` as a left-recursive alternative BEFORE `InlineCastExpression`:

```antlr
    | expression HASH identifier                                    #HashTagExpression
```

- [ ] **Step 4: Create BareSuffixExpressionConverter**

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

- [ ] **Step 5: Create HashTagExpressionConverter**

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

- [ ] **Step 6: Add visitor methods in Mvel3ToJavaParserVisitor**

Add `visitBareSuffixExpression()` and `visitHashTagExpression()` methods that delegate to the converters.

- [ ] **Step 7: Run parse test**

Run: `mvn clean test -pl mvel3-core -Dtest=ParserTest`
Expected: PASS

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/antlr4/ mvel3-core/src/main/java/org/mvel3/parser/antlr4/ mvel3-core/src/test/java/org/mvel3/units/
git commit -m "feat: add BareSuffix and HashTag parser rules with visitor converters Refs #577"
```

---

## Batch 4: Rewriter — Resolve Units and Transpile

Wire the new AST nodes into the rewriter so they lower to static method calls.

### Task 8: Rewriter lowering for BareSuffixExpr and HashTagExpr

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — add `processBareSuffixExpr()` and `processHashTagExpr()` methods in `rewriteNode()`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java` — add print methods for new nodes
- Test: `mvel3-core/src/test/java/org/mvel3/units/UnitTranspilerTest.java`

**Interfaces:**
- Consumes: `BareSuffixExpr`, `HashTagExpr` from Task 6, `TemporalUnits` from Task 3
- Produces: Transpiler that lowers `5s` → `s("5")`, `5#s` → `s("5")`, `"5"#s` → `s("5")`

- [ ] **Step 1: Write failing transpilation test**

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

Note: The exact `assertTranspilation` method signature depends on the `TranspilerTest` interface. The implementer should check the existing test classes (e.g., `MVELTranspilerTest`) to see the correct testing pattern and adjust accordingly.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=UnitTranspilerTest -DfailIfNoTests=false`
Expected: FAIL — rewriter doesn't handle new node types

- [ ] **Step 3: Add rewriter cases for BareSuffixExpr and HashTagExpr**

In `MVELToJavaRewriter.rewriteNode()`, add handling for the new nodes. When the identifier resolves to a static-imported method (which is the alias case), replace the node with a `MethodCallExpr`:

```java
// In rewriteNode():
if (node instanceof BareSuffixExpr bareSuffix) {
    processBareSuffixExpr(bareSuffix);
}
if (node instanceof HashTagExpr hashTag) {
    processHashTagExpr(hashTag);
}
```

The `processBareSuffixExpr` method extracts the numeric value as a string and creates `MethodCallExpr(unitName, StringLiteralExpr(numericValue))`. The `processHashTagExpr` method does the same with its expression.

- [ ] **Step 4: Add `+` operator rewriting for Quantity types**

When the binary `+` operator has `Quantity<D>` operands, rewrite to `.add()` call (same pattern as BigDecimal operator overloading).

- [ ] **Step 5: Add print visitor methods**

Add `visit(BareSuffixExpr)` and `visit(HashTagExpr)` to `MVELPrintVisitor` for round-trip printing.

- [ ] **Step 6: Run transpilation test**

Run: `mvn clean test -pl mvel3-core -Dtest=UnitTranspilerTest`
Expected: PASS

- [ ] **Step 7: Run full test suite**

Run: `mvn clean test`
Expected: PASS (or only pre-existing failures)

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/ mvel3-core/src/main/java/org/mvel3/parser/printer/ mvel3-core/src/test/java/org/mvel3/units/
git commit -m "feat: rewriter lowering for BareSuffix and HashTag — 5s transpiles to s(\"5\") Refs #577"
```

---

## Batch 5: Integration — Unblock Temporal Operator Tests

Wire the unit system into temporal operators and enable the 4 blocked tests.

### Task 9: Enable DrlCatchAllTest temporal tests

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/DrlCatchAllTest.java` — remove `@Disabled` from 4 tests, update test bodies to use full compile-and-execute verification
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` — add temporal operator tests with unit args
- Test: existing tests in `DrlCatchAllTest` and `OperatorTest`

**Interfaces:**
- Consumes: All prior tasks — full pipeline from parse → AST → rewrite → compile → execute

- [ ] **Step 1: Write a new integration test in OperatorTest**

```java
@Test
void afterOperatorWithTemporalQuantityArgs() {
    // "this after(5s, 10s) $a" should compile and the temporal args
    // should resolve to Quantity<Time> values
    // Test the full pipeline: parse → transpile → compile → execute
}
```

The exact test pattern should follow existing `OperatorTest` tests that test temporal operators (e.g., `testAfterOperator`).

- [ ] **Step 2: Run test to verify it fails**

Expected: FAIL — the operator doesn't accept `Quantity<Time>` yet

- [ ] **Step 3: Wire temporal operator to accept Quantity<Time>**

Update the `after` operator implementation to accept `Quantity<Time>` arguments. The operator extracts milliseconds via `TemporalUnits.toMillis()`.

- [ ] **Step 4: Remove @Disabled from DrlCatchAllTest temporal tests**

Remove `@Disabled("blocked-by:#577 ...")` from all 4 tests. Update test bodies to use the full compile-and-execute test pattern.

- [ ] **Step 5: Run the unblocked tests**

Run: `mvn test -pl mvel3-core -Dtest=DrlCatchAllTest`
Expected: 4 previously-disabled tests now PASS

- [ ] **Step 6: Run full test suite**

Run: `mvn clean test`
Expected: PASS

- [ ] **Step 7: Commit**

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
