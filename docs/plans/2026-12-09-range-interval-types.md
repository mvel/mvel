# Range/Interval Types with Slice Syntax — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/606-range-interval-types/2026-12-09-range-interval-slice-design.md`
**Focal issue:** #606 — range/interval types with .., ..<, and step syntax
**Issue group:** #606

**Goal:** Add range/interval types (`Range<T>`, `Progression<T>`) with `..`, `..<`, `step` operators, `in` membership testing, and experimental collection/string slicing with `^n` from-end indexing and `$` end-position arithmetic.

**Architecture:** The feature cuts across all pipeline stages: ANTLR4 grammar (new tokens and rules) → visitor converters (new AST nodes) → MVELToJavaRewriter (range lowering, slice lowering) → runtime types (Range, Progression, MvelCollections helper). Stable features (range literals, progressions, `in` operator) land first; experimental slicing features build on top.

**Tech Stack:** ANTLR4, JavaParser (javaparser-mvel fork), Java 17, JUnit 5, AssertJ

## Global Constraints

- JDK 17+ required
- javaparser-mvel fork must be built and installed locally
- New AST nodes require MetaModel registration in javaparser-mvel fork
- `step` must be added to the parser's `identifier` rule so it remains usable as a variable name
- `RANGE` and `RANGE_EXCL` lexer tokens in Mvel3Lexer.g4 take precedence over `DOT` and `ELLIPSIS` from JavaLexer.g4 by ANTLR import semantics
- All tests use JUnit 5 with AssertJ assertions
- Inclusive `..` means Java subList/substring calls need `endIndex + 1` adjustment

---

## Batch 1: Runtime Types (Range, Progression, MvelCollections)

### Task 1: Range<T> interface and ClosedRange/HalfOpenRange implementations

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/Range.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/ClosedRange.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/HalfOpenRange.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/RangeTest.java`

**Interfaces:**
- Produces: `Range.closed(T, T)`, `Range.closedOpen(T, T)`, `Range.contains(T)`, `Range.intersects(Range)`, `Range.union(Range)`, `Range.intersection(Range)`, `Range.isEmpty()`, `Range.begin()`, `Range.end()`, `Range.isInclusive()`

- [ ] **Step 1: Write failing tests for Range.closed() and Range.closedOpen()**

```java
@Test
void closedRangeContainsEndpoints() {
    Range<Integer> range = Range.closed(1, 10);
    assertThat(range.contains(1)).isTrue();
    assertThat(range.contains(10)).isTrue();
    assertThat(range.contains(5)).isTrue();
    assertThat(range.contains(0)).isFalse();
    assertThat(range.contains(11)).isFalse();
}

@Test
void halfOpenRangeExcludesEnd() {
    Range<Integer> range = Range.closedOpen(1, 10);
    assertThat(range.contains(1)).isTrue();
    assertThat(range.contains(9)).isTrue();
    assertThat(range.contains(10)).isFalse();
}

@Test
void emptyRange() {
    Range<Integer> range = Range.closed(5, 3);
    assertThat(range.isEmpty()).isTrue();
}

@Test
void rangeIntersects() {
    Range<Integer> a = Range.closed(1, 5);
    Range<Integer> b = Range.closed(3, 8);
    assertThat(a.intersects(b)).isTrue();
    Range<Integer> c = Range.closed(6, 8);
    assertThat(a.intersects(c)).isFalse();
}

@Test
void rangeUnionThrowsForDisjoint() {
    Range<Integer> a = Range.closed(1, 3);
    Range<Integer> b = Range.closed(5, 7);
    assertThatThrownBy(() -> a.union(b))
        .isInstanceOf(IllegalArgumentException.class);
}

@Test
void rangeIntersection() {
    Range<Integer> a = Range.closed(1, 5);
    Range<Integer> b = Range.closed(3, 8);
    Range<Integer> inter = a.intersection(b);
    assertThat(inter.begin()).isEqualTo(3);
    assertThat(inter.end()).isEqualTo(5);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=RangeTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: Compilation failure (Range class doesn't exist)

- [ ] **Step 3: Implement Range sealed interface with ClosedRange and HalfOpenRange records**

```java
// Range.java
package org.mvel3.units;

public sealed interface Range<T> permits ClosedRange, HalfOpenRange {
    T begin();
    T end();
    boolean isInclusive();
    boolean contains(T value);
    boolean intersects(Range<T> other);
    Range<T> union(Range<T> other);
    Range<T> intersection(Range<T> other);
    boolean isEmpty();

    static <T extends Comparable<T>> Range<T> closed(T begin, T end) {
        return new ClosedRange<>(begin, end);
    }
    static <T extends Comparable<T>> Range<T> closedOpen(T begin, T end) {
        return new HalfOpenRange<>(begin, end);
    }
    // Unit-aware overloads added in a later step
}
```

```java
// ClosedRange.java
package org.mvel3.units;

public record ClosedRange<T extends Comparable<T>>(T begin, T end) implements Range<T> {
    @Override public boolean isInclusive() { return true; }
    @Override public boolean contains(T value) {
        return begin.compareTo(value) <= 0 && end.compareTo(value) >= 0;
    }
    @Override public boolean isEmpty() { return begin.compareTo(end) > 0; }
    // intersects, union, intersection delegate to helper methods
}
```

HalfOpenRange is similar but `contains()` uses `end.compareTo(value) > 0` (exclusive end).

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=RangeTest`
Expected: ALL PASS

- [ ] **Step 5: Add Quantity and Point overloaded factory methods**

Add static factory methods to Range that accept `Quantity<D>` and `Point<D>`, using SI-value comparison internally. These need separate implementation records (`QuantityRange`, `PointRange`) since Quantity/Point don't implement Comparable.

- [ ] **Step 6: Write tests for Quantity and Point ranges**

```java
@Test
void quantityRangeContains() {
    Range<Quantity<Length>> range = Range.closed(m("5"), m("10"));
    assertThat(range.contains(m("7"))).isTrue();
    assertThat(range.contains(m("11"))).isFalse();
}

@Test
void pointRangeContains() {
    Range<Point<Temperature>> range = Range.closed(celsius("0"), celsius("100"));
    assertThat(range.contains(celsius("50"))).isTrue();
    assertThat(range.contains(celsius("101"))).isFalse();
}

@Test
void dimensionMismatchDoesNotCompile() {
    // This should not compile — verified by IDE, not a runtime test
    // Range.closed(m("5"), s("10")); // Length vs Time
}
```

- [ ] **Step 7: Run all Range tests**

Run: `mvn test -pl mvel3-core -Dtest=RangeTest`
Expected: ALL PASS

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Range.java \
       mvel3-core/src/main/java/org/mvel3/units/ClosedRange.java \
       mvel3-core/src/main/java/org/mvel3/units/HalfOpenRange.java \
       mvel3-core/src/test/java/org/mvel3/units/RangeTest.java
git commit -m "feat: add Range<T> sealed interface with closed/halfOpen implementations Refs #606"
```

### Task 2: Progression<T> iterable range with step

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/Progression.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/ProgressionTest.java`

**Interfaces:**
- Consumes: `Range<T>` (Task 1)
- Produces: `Progression.of(int, int, int)`, `Progression.of(Quantity, Quantity, Quantity)`, `Iterable<T>`

- [ ] **Step 1: Write failing tests for integer progression**

```java
@Test
void intProgressionIterates() {
    Progression<Integer> prog = Progression.of(1, 10, 2);
    assertThat(prog).containsExactly(1, 3, 5, 7, 9);
}

@Test
void intProgressionInclusive() {
    Progression<Integer> prog = Progression.of(1, 9, 2);
    assertThat(prog).containsExactly(1, 3, 5, 7, 9);
}

@Test
void zeroStepThrows() {
    assertThatThrownBy(() -> Progression.of(1, 10, 0))
        .isInstanceOf(IllegalArgumentException.class);
}

@Test
void negativeStepReverses() {
    Progression<Integer> prog = Progression.of(10, 1, -2);
    assertThat(prog).containsExactly(10, 8, 6, 4, 2);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=ProgressionTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: Compilation failure

- [ ] **Step 3: Implement Progression with typed factory methods**

Integer, Long, Double, BigDecimal factories. Iterator advances by step arithmetic. No generic `Comparable<T>` factory (Comparable doesn't guarantee addition).

- [ ] **Step 4: Add Quantity progression factory and tests**

```java
@Test
void quantityProgressionIterates() {
    Progression<Quantity<Time>> prog = Progression.of(s("5"), s("30"), s("5"));
    assertThat(prog).hasSize(6); // 5s, 10s, 15s, 20s, 25s, 30s
}
```

- [ ] **Step 5: Run all tests, commit**

Run: `mvn test -pl mvel3-core -Dtest=ProgressionTest`

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Progression.java \
       mvel3-core/src/test/java/org/mvel3/units/ProgressionTest.java
git commit -m "feat: add Progression<T> iterable range with step Refs #606"
```

### Task 3: MvelCollections runtime helper for step slicing

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/util/MvelCollections.java`
- Test: `mvel3-core/src/test/java/org/mvel3/util/MvelCollectionsTest.java`

**Interfaces:**
- Produces: `MvelCollections.slice(List, int, int, int, boolean)`, `MvelCollections.sliceString(String, int, int, int, boolean)`

- [ ] **Step 1: Write failing tests for step slicing helper**

```java
@Test
void sliceWithStep() {
    List<Integer> list = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
    assertThat(MvelCollections.slice(list, 0, 10, 2, false))
        .containsExactly(0, 2, 4, 6, 8);
}

@Test
void sliceWithNegativeStepReverses() {
    List<Integer> list = List.of(0, 1, 2, 3, 4, 5);
    assertThat(MvelCollections.slice(list, 0, 6, -1, true))
        .containsExactly(5, 4, 3, 2, 1, 0);
}

@Test
void sliceStringWithStep() {
    assertThat(MvelCollections.sliceString("abcdef", 0, 6, 2, false))
        .isEqualTo("ace");
}
```

- [ ] **Step 2: Implement MvelCollections**

Static utility class. `slice()` creates a new ArrayList, iterates with step logic. Handles positive and negative steps, inclusive/exclusive end.

- [ ] **Step 3: Run tests, commit**

Run: `mvn test -pl mvel3-core -Dtest=MvelCollectionsTest`

```bash
git add mvel3-core/src/main/java/org/mvel3/util/MvelCollections.java \
       mvel3-core/src/test/java/org/mvel3/util/MvelCollectionsTest.java
git commit -m "feat: add MvelCollections runtime helper for step slicing Refs #606"
```

---

## Batch 2: Grammar — Lexer Tokens and Parser Rules

### Task 4: Add lexer tokens and parser rules for range operators

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4`
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`

**Interfaces:**
- Produces: `RANGE`, `RANGE_EXCL`, `STEP`, `DOLLAR` lexer tokens; `#RangeExpression`, `#RangeExclExpression`, `#FromEndExpression`, `#EndPositionExpression`, `#SlicePrefixExpression`, `#SlicePostfixExpression`, `#SliceFullExpression` parser rules

- [ ] **Step 1: Add lexer tokens to Mvel3Lexer.g4**

Add after the existing MVEL-specific operators section:

```antlr
// Range operators
RANGE      : '..';
RANGE_EXCL : '..<';
STEP       : 'step';
DOLLAR     : '$';
```

Order: `RANGE_EXCL` before `RANGE` (longer match first). `DOLLAR` before the imported JavaLexer identifier rules (import semantics give Mvel3Lexer priority).

- [ ] **Step 2: Add `STEP` to the identifier rule in Mvel3Parser.g4**

Add `| STEP` to the `identifier` override rule so `step` can still be used as a variable/method/field name (same pattern as `IN`, `CONTAINS`, etc.).

- [ ] **Step 3: Add range expression rules to Mvel3Parser.g4**

Insert between Level 10 (Shift) and Level 9 (Relational) in the expression rule:

```antlr
// Level 9.5, Range operators (MVEL extension)
| expression RANGE expression (STEP expression)?         #RangeExpression
| expression RANGE_EXCL expression (STEP expression)?    #RangeExclExpression
```

Add at Level 14 (Unary operators), after the existing prefix rule:

```antlr
// From-end index operator
| prefix = CARET expression                              #FromEndExpression
```

Add `DOLLAR` as a primary expression:

```antlr
// End-position value (valid only inside bracket expressions)
| DOLLAR                                                 #EndPositionExpression
```

Add bracket-slice rules at Level 16, near the existing `SquareBracketExpression`:

```antlr
| expression '[' RANGE expression (STEP expression)? ']'           #SlicePrefixExpression
| expression '[' expression RANGE (STEP expression)? ']'           #SlicePostfixExpression
| expression '[' RANGE_EXCL expression (STEP expression)? ']'     #SlicePrefixExclExpression
| expression '[' RANGE (STEP expression)? ']'                     #SliceFullExpression
```

- [ ] **Step 4: Build to verify ANTLR generates successfully**

Run: `mvn generate-sources -pl mvel3-core`
Expected: BUILD SUCCESS (ANTLR generates parser/lexer Java files)

- [ ] **Step 5: Write parser-level tests to verify token recognition**

Add to `mvel3-core/src/test/java/org/mvel3/units/ParserTest.java` or a new `RangeParserTest.java`:

```java
@Test
void parsesRangeExpression() {
    assertParses("1..10");
}

@Test
void parsesRangeExclExpression() {
    assertParses("1..<10");
}

@Test
void parsesRangeWithStep() {
    assertParses("1..10 step 2");
}

@Test
void parsesFromEndExpression() {
    assertParses("list[^1]");
}

@Test
void parsesEndPositionExpression() {
    assertParses("list[$-1]");
}

@Test
void parsesSliceWithOmittedStart() {
    assertParses("list[..3]");
}

@Test
void parsesSliceWithOmittedEnd() {
    assertParses("list[2..]");
}

@Test
void parsesFullSlice() {
    assertParses("list[..]");
}

@Test
void stepRemainsValidIdentifier() {
    assertParses("int step = 5");
}
```

- [ ] **Step 6: Run parser tests**

Run: `mvn test -pl mvel3-core -Dtest=RangeParserTest`
Expected: ALL PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4 \
       mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4 \
       mvel3-core/src/test/java/org/mvel3/units/RangeParserTest.java
git commit -m "feat: add ANTLR grammar for range/slice operators Refs #606"
```

---

## Batch 3: AST Nodes and Visitor Converters (Stable)

### Task 5: Create AST nodes in javaparser-mvel fork

**Files:**
- Create: AST node classes in javaparser-mvel fork (separate repo)
- Modify: `ExtensionGeneratorRunner.java` in javaparser-mvel to register new nodes

**Interfaces:**
- Produces: `RangeExpr(begin, end, step, inclusive)`, `FromEndExpr(operand)`, `EndPositionExpr()`

**Note:** This task requires work in the javaparser-mvel fork at `/home/tkobayas/usr/work/mvel3-development/javaparser-mvel`. After changes, run `mvn clean install` in that repo before continuing.

- [ ] **Step 1: Create RangeExpr AST node**

Model after existing MVEL extension nodes (e.g., `BareSuffixExpr`, `InfixOperatorExpr`). Fields: `Expression begin`, `Expression end`, `Expression step` (nullable), `boolean inclusive`.

- [ ] **Step 2: Create FromEndExpr AST node**

Single field: `Expression operand`.

- [ ] **Step 3: Create EndPositionExpr AST node**

No fields — represents `$` as a primary expression.

- [ ] **Step 4: Register nodes in ExtensionGeneratorRunner**

Add node names to the generator list. Run the generator to produce MetaModel classes and visitor methods.

- [ ] **Step 5: Build and install javaparser-mvel fork**

Run: `mvn clean install` in javaparser-mvel repo.

- [ ] **Step 6: Commit in javaparser-mvel**

```bash
git commit -m "feat: add RangeExpr, FromEndExpr, EndPositionExpr AST nodes Refs mvel/mvel#606"
```

### Task 6: Create visitor converters for range expressions

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/RangeExpressionConverter.java`
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/FromEndExpressionConverter.java`
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/EndPositionExpressionConverter.java`
- Create: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/SliceExpressionConverter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` (wire new visit methods)

**Interfaces:**
- Consumes: ANTLR parse tree contexts from Task 4; AST nodes from Task 5
- Produces: `RangeExpr`, `FromEndExpr`, `EndPositionExpr` AST nodes in the JavaParser AST

- [ ] **Step 1: Implement RangeExpressionConverter**

Pattern: visit both child expressions (begin, end), optionally visit step expression. Create `RangeExpr(begin, end, step, inclusive=true)`. Follow the pattern in `PlusMinusExpressionConverter.java` or `PowerExpressionConverter.java`.

- [ ] **Step 2: Implement RangeExclExpressionConverter** (or reuse with inclusive=false flag)

Same as above but `inclusive=false`.

- [ ] **Step 3: Implement FromEndExpressionConverter**

Visit child expression, create `FromEndExpr(operand)`.

- [ ] **Step 4: Implement EndPositionExpressionConverter**

No children — create `EndPositionExpr()`.

- [ ] **Step 5: Implement SliceExpressionConverter**

Handle `#SlicePrefixExpression`, `#SlicePostfixExpression`, `#SliceFullExpression`. Create `ArrayAccessExpr` with a `RangeExpr` as the index (begin/end set to null for omitted bounds).

- [ ] **Step 6: Wire visit methods in Mvel3ToJavaParserVisitor**

Add `visitRangeExpression`, `visitRangeExclExpression`, `visitFromEndExpression`, `visitEndPositionExpression`, `visitSlicePrefixExpression`, `visitSlicePostfixExpression`, `visitSliceFullExpression` methods that delegate to the converters.

- [ ] **Step 7: Write transpiler tests for range expressions**

Add to `MVELTranspilerTest.java` or a new `RangeTranspilerTest.java`:

```java
@Test
void rangeClosedTranspiles() {
    assertTranspilation("1..10", "Range.closed(1, 10)");
}

@Test
void rangeExclTranspiles() {
    assertTranspilation("1..<10", "Range.closedOpen(1, 10)");
}

@Test
void rangeWithStepTranspiles() {
    assertTranspilation("1..10 step 2", "Progression.of(1, 10, 2)");
}
```

- [ ] **Step 8: Run tests, commit**

Run: `mvn test -pl mvel3-core -Dtest=RangeTranspilerTest`

```bash
git add mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/RangeExpressionConverter.java \
       mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/FromEndExpressionConverter.java \
       mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/EndPositionExpressionConverter.java \
       mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/SliceExpressionConverter.java \
       mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java \
       mvel3-core/src/test/java/org/mvel3/
git commit -m "feat: add visitor converters for range/slice expressions Refs #606"
```

---

## Batch 4: Rewriter — Standalone Ranges and `in` Operator (Stable)

### Task 7: Rewrite standalone RangeExpr to Range.closed()/Progression.of()

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`

**Interfaces:**
- Consumes: `RangeExpr` AST node (Task 5/6), `Range` and `Progression` classes (Tasks 1-2)
- Produces: `Range.closed(begin, end)` / `Range.closedOpen(begin, end)` / `Progression.of(begin, end, step)` method call expressions in the rewritten AST

- [ ] **Step 1: Write failing transpiler tests**

```java
@Test
void standaloneClosedRange() {
    assertTranspilation("1..10", "Range.closed(1, 10)");
}

@Test
void standaloneHalfOpenRange() {
    assertTranspilation("1..<10", "Range.closedOpen(1, 10)");
}

@Test
void standaloneProgression() {
    assertTranspilation("1..10 step 2", "Progression.of(1, 10, 2)");
}

@Test
void rangeWithVariableEndpoints() {
    assertTranspilation("start..end", "Range.closed(start, end)");
}

@Test
void rangeWithArithmeticEndpoints() {
    assertTranspilation("a + 1 .. b * 2", "Range.closed(a + 1, b * 2)");
}
```

- [ ] **Step 2: Add RangeExpr handling in MVELToJavaRewriter.rewriteNode()**

In the `switch` on node class name, add case for `"RangeExpr"`. Check if `step` is present: if yes, emit `Progression.of(begin, end, step)`; if no, emit `Range.closed(begin, end)` or `Range.closedOpen(begin, end)` based on `inclusive` flag.

- [ ] **Step 3: Run tests, commit**

Run: `mvn test -pl mvel3-core -Dtest=RangeTranspilerTest`

```bash
git commit -m "feat: rewrite standalone RangeExpr to Range/Progression calls Refs #606"
```

### Task 8: `in` operator direct rewrite for Range types

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (rewriteInfixOperator method)

**Interfaces:**
- Consumes: `InfixOperatorExpr` with `"in"` operator, `Range<T>` type (Task 1)
- Produces: `range.contains(x)` method call expression

- [ ] **Step 1: Write failing tests for `in` with range**

```java
@Test
void inOperatorWithRange() {
    assertTranspilation("x in 1..10", "Range.closed(1, 10).contains(x)");
}

@Test
void inOperatorWithHalfOpenRange() {
    assertTranspilation("x in 1..<10", "Range.closedOpen(1, 10).contains(x)");
}
```

- [ ] **Step 2: Add Range detection in rewriteInfixOperator()**

Before the OperatorRegistry lookup, check if operator is `"in"` and right-hand type resolves to `Range`. If so, emit `right.contains(left)` and return.

- [ ] **Step 3: Write compile-and-execute tests**

Add to compiler test class — verify runtime execution:

```java
@Test
void inRangeEvaluates() {
    Object result = MVEL.map().compile("x in 1..10").eval(Map.of("x", 5));
    assertThat(result).isEqualTo(true);
}

@Test
void notInRangeEvaluates() {
    Object result = MVEL.map().compile("x in 1..10").eval(Map.of("x", 15));
    assertThat(result).isEqualTo(false);
}
```

- [ ] **Step 4: Run tests, commit**

Run: `mvn test -pl mvel3-core -Dtest=RangeTranspilerTest,MVELCompilerTest`

```bash
git commit -m "feat: in operator dispatches to Range.contains() Refs #606"
```

---

## Batch 5: Rewriter — Collection/String Slicing (Experimental)

### Task 9: Basic list and string slicing with range inside brackets

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (rewriteArrayAccessExpr)

**Interfaces:**
- Consumes: `ArrayAccessExpr` with `RangeExpr` index, `MvelCollections` (Task 3)
- Produces: `new ArrayList<>(list.subList(begin, end+1))` for lists, `str.substring(begin, end+1)` for strings

- [ ] **Step 1: Write failing transpiler tests for basic slicing**

```java
@Test
void listSliceInclusive() {
    assertTranspilation("list[1..3]", "new ArrayList<>(list.subList(1, 4))");
}

@Test
void listSliceExclusive() {
    assertTranspilation("list[1..<3]", "new ArrayList<>(list.subList(1, 3))");
}

@Test
void stringSlice() {
    assertTranspilation("\"hello\"[1..3]", "\"hello\".substring(1, 4)");
}
```

- [ ] **Step 2: Extend rewriteArrayAccessExpr to detect RangeExpr index**

When the index of an `ArrayAccessExpr` is a `RangeExpr`, branch to slice lowering instead of `get()`. Resolve target type to determine list vs string vs array path. For inclusive ranges, add +1 to end index.

- [ ] **Step 3: Write compile-and-execute tests**

```java
@Test
void listSliceExecutes() {
    List<String> list = List.of("a", "b", "c", "d", "e");
    Object result = MVEL.map().compile("list[1..3]").eval(Map.of("list", new ArrayList<>(list)));
    assertThat(result).isEqualTo(List.of("b", "c", "d"));
}

@Test
void stringSliceExecutes() {
    Object result = MVEL.map().compile("str[1..3]").eval(Map.of("str", "hello"));
    assertThat(result).isEqualTo("ell");
}
```

- [ ] **Step 4: Run tests, commit**

```bash
git commit -m "feat(experimental): basic list and string slicing with range in brackets Refs #606"
```

### Task 10: Omitted bounds, from-end indexing (^n), and end-position arithmetic ($)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`

**Interfaces:**
- Consumes: `RangeExpr` with null begin/end, `FromEndExpr`, `EndPositionExpr`
- Produces: Extended slice lowering with `size()` / `length()` arithmetic

- [ ] **Step 1: Write failing tests for omitted bounds**

```java
@Test
void sliceOmittedStart() {
    assertTranspilation("list[..3]", "new ArrayList<>(list.subList(0, 4))");
}

@Test
void sliceOmittedEnd() {
    assertTranspilation("list[2..]", "new ArrayList<>(list.subList(2, list.size()))");
}

@Test
void sliceFullCopy() {
    assertTranspilation("list[..]", "new ArrayList<>(list)");
}
```

- [ ] **Step 2: Write failing tests for ^n and $**

```java
@Test
void fromEndSingleIndex() {
    assertTranspilation("list[^1]", "list.get(list.size() - 1)");
}

@Test
void fromEndSlice() {
    assertTranspilation("list[^3..]", "new ArrayList<>(list.subList(list.size() - 3, list.size()))");
}

@Test
void endPositionArithmetic() {
    assertTranspilation("list[$-1]", "list.get(list.size() - 1)");
}

@Test
void endPositionMiddle() {
    assertTranspilation("list[$/2]", "list.get(list.size() / 2)");
}
```

- [ ] **Step 3: Implement omitted-bounds handling**

When `RangeExpr.begin` is null, use `0`. When `RangeExpr.end` is null, use `target.size()` (for lists) or `target.length()` (for strings). Full copy (`list[..]`) shortcut to `new ArrayList<>(list)`.

- [ ] **Step 4: Implement FromEndExpr and EndPositionExpr resolution**

In the slice lowering path, resolve `FromEndExpr(n)` to `target.size() - n` (or `target.length() - n`). Resolve `EndPositionExpr` to `target.size()` / `target.length()`. Extract target to a local variable when it's not a simple name expression (avoid multiple evaluation).

- [ ] **Step 5: Validate `^0` with inclusive `..` produces compile error**

```java
@Test
void caretZeroWithInclusiveRangeIsError() {
    assertThatThrownBy(() -> MVEL.map().compile("list[1..^0]"))
        .hasMessageContaining("^0"); // compile error
}
```

- [ ] **Step 6: Run all tests, commit**

Run: `mvn test -pl mvel3-core`

```bash
git commit -m "feat(experimental): omitted bounds, ^n from-end, $ end-position in slices Refs #606"
```

### Task 11: Step inside brackets and slice assignment

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`

**Interfaces:**
- Consumes: `RangeExpr` with step inside `ArrayAccessExpr`, `MvelCollections.slice()` (Task 3)
- Produces: `MvelCollections.slice()` calls for step slicing, `subList().clear() + addAll()` for slice assignment

- [ ] **Step 1: Write failing tests for step inside brackets**

```java
@Test
void sliceWithStep() {
    List<Integer> list = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
    Object result = MVEL.map().compile("list[0..<10 step 2]")
        .eval(Map.of("list", new ArrayList<>(list)));
    assertThat(result).isEqualTo(List.of(0, 2, 4, 6, 8));
}

@Test
void sliceReversed() {
    List<Integer> list = List.of(1, 2, 3, 4, 5);
    Object result = MVEL.map().compile("list[.. step -1]")
        .eval(Map.of("list", new ArrayList<>(list)));
    assertThat(result).isEqualTo(List.of(5, 4, 3, 2, 1));
}
```

- [ ] **Step 2: Implement step-in-brackets lowering**

When a `RangeExpr` inside brackets has a step, emit `MvelCollections.slice(target, begin, end, step, inclusive)`. Handle the special case of `step -1` → `Collections.reverse(new ArrayList<>(target))` as an optimization.

- [ ] **Step 3: Write failing tests for slice assignment**

```java
@Test
void sliceAssignment() {
    List<Integer> list = new ArrayList<>(List.of(1, 2, 3, 4, 5));
    MVEL.map().compile("list[1..3] = [10, 20, 30]").eval(Map.of("list", list));
    assertThat(list).containsExactly(1, 10, 20, 30, 5);
}
```

- [ ] **Step 4: Extend processAssignExpr for slice assignment**

When the left side of an `AssignExpr` is an `ArrayAccessExpr` with a `RangeExpr` index, emit `{ target.subList(begin, end+1).clear(); target.addAll(begin, value); }`.

- [ ] **Step 5: Run all tests, commit**

Run: `mvn test -pl mvel3-core`

```bash
git commit -m "feat(experimental): step-in-brackets and slice assignment Refs #606"
```

---

## Batch 6: Array Slicing and Full Test Suite

### Task 12: Array slicing support

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`

**Interfaces:**
- Consumes: `ArrayAccessExpr` with `RangeExpr` index where target is an array type

- [ ] **Step 1: Write failing tests for array slicing**

```java
@Test
void intArraySlice() {
    int[] arr = {1, 2, 3, 4, 5};
    Object result = MVEL.map().compile("arr[1..3]").eval(Map.of("arr", arr));
    assertThat((int[]) result).containsExactly(2, 3, 4);
}
```

- [ ] **Step 2: Extend slice lowering to detect array types**

When `resolvedType.isArray()` and index is a `RangeExpr`, emit `Arrays.copyOfRange(target, begin, end+1)`.

- [ ] **Step 3: Run tests, commit**

```bash
git commit -m "feat(experimental): array slicing via Arrays.copyOfRange Refs #606"
```

### Task 13: Comprehensive integration test suite

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/units/RangeIntegrationTest.java`

**Interfaces:**
- Consumes: All features from Tasks 1-12

- [ ] **Step 1: Write end-to-end tests covering the complete feature**

Test categories:
- Standalone range creation and membership (`x in 1..10`)
- Unit-aware ranges (`5m..10m`, `temperature in 0celsius..100celsius`)
- Progressions in for-each loops (`for (x : 1..10 step 2)`)
- List slicing with all bound combinations
- String slicing
- Array slicing
- From-end indexing (`^n`) and end-position arithmetic (`$`)
- Step inside brackets
- Slice assignment
- Edge cases: empty ranges, out-of-bounds, step 0, `^0` compile error
- Variable endpoints and step

- [ ] **Step 2: Run full test suite**

Run: `mvn clean test -pl mvel3-core`
Expected: ALL PASS

- [ ] **Step 3: Commit**

```bash
git commit -m "test: comprehensive range/slice integration tests Refs #606"
```

---

## References

- `docs/specs/606-range-interval-types/2026-12-09-range-interval-slice-design.md` — design spec
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — lexer grammar
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:67` — SquareBracketExpression rule
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/SquareBracketExpressionConverter.java` — existing bracket converter
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1901-1928` — rewriteArrayAccessExpr
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:2099-2129` — rewriteInfixOperator
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — operator dispatch pattern
- `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — Quantity record
- `mvel3-core/src/main/java/org/mvel3/units/Point.java` — Point record
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PlusMinusExpressionConverter.java` — converter pattern to follow
- GitHub #606 — focal issue
- GitHub #577, #602, #603 — dependency issues (all closed)
