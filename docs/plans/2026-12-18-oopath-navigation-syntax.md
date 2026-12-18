# OOPath Navigation Syntax Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-545-oopath-navigation-syntax/2026-12-17-oopath-navigation-syntax-design.md`
**Focal issue:** #545 — OOPath navigation syntax
**Issue group:** #545

**Goal:** Add `./` OOPath navigation as a first-class expression in MVEL3,
supporting multi-level object graph traversal with per-segment predicates,
null safety, and collection flattening in both interpreter and transpiler modes.

**Architecture:** New `PATH_NAV` lexer token (`./`) and `ooPathExpression`
grammar rule in `Mvel3Parser.g4`. Modify existing `OOPathExpr`/`OOPathChunk`
AST nodes to add a root expression and change condition type. Implement
`visitOoPathNavigationExpression` in the interpreter visitor. Add a runtime
`OOPathStep` class for the pipeline. Transpiler support is a later issue.

**Tech Stack:** ANTLR4 (grammar), JavaParser (AST nodes in javaparser-mvel
fork), JUnit 5 + AssertJ (tests)

## Global Constraints

- JDK 17+, Maven 3.8.7+
- javaparser-mvel fork must be built and installed locally before mvel3
- ANTLR4 grammar changes require `mvn generate-sources` to regenerate
- Tests use themed, real-world examples (employees, addresses, departments)
- Every test asserts returned values, not just survival
- OOPath is inherently null-safe — null stops iteration, never throws NPE
- Issue #545 specifies interpreter-first implementation

---

## Batch 1: Grammar and Lexer — OOPath parses

### Task 1: Add PATH_NAV token and ooPathExpression grammar rule

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4`
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`

**Interfaces:**
- Produces: `PATH_NAV` lexer token, `ooPathExpression` and `ooPathSegment`
  parser rules, `OoPathNavigationExpression` expression alternative

- [ ] **Step 1: Add PATH_NAV token to Mvel3Lexer.g4**

Add after the `EXCL_DOT` line (~line 23):

```antlr
PATH_NAV     : '.' '/';
```

- [ ] **Step 2: Add ooPathExpression and ooPathSegment rules to Mvel3Parser.g4**

Add after the `qualifiedHashTag` rule (before `mvelCompilationUnit`):

```antlr
ooPathExpression
    : expression PATH_NAV ooPathSegment ('/' ooPathSegment)*
    ;

ooPathSegment
    : identifier ('[' expression ']')?
    | '[' expression ']'
    ;
```

- [ ] **Step 3: Add ooPathExpression as an expression alternative**

In the `expression` rule, add after the `#ExpressionSwitch` alternative
(~line 108):

```antlr
    | ooPathExpression                                        #OoPathNavigationExpression
```

- [ ] **Step 4: Regenerate ANTLR sources and verify build**

Run: `mvn generate-sources -pl mvel3-core`

Expected: Build succeeds. Generated visitor/base visitor classes include
`visitOoPathNavigationExpression`.

- [ ] **Step 5: Verify parsing works with a quick parse test**

Write a temporary test in `mvel3-core/src/test/java/org/mvel3/` to
confirm the expression parses without error:

```java
@Test
void ooPathExpressionParses() {
    Antlr4MvelParser parser = new Antlr4MvelParser();
    ParseTree tree = parser.parse("person./addresses/zipCode");
    assertThat(tree).isNotNull();
}
```

Run: `mvn test -pl mvel3-core -Dtest=OOPathParseTest#ooPathExpressionParses`

Expected: PASS — the expression parses without syntax errors.

- [ ] **Step 6: Commit**

```
wip: add PATH_NAV token and ooPathExpression grammar rule Refs #545
```

---

## Batch 2: AST and Test Model — OOPath has structure

### Task 2: Modify OOPathExpr AST to add root expression

**Files:**
- Modify: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/OOPathExpr.java`
- Modify: `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/OOPathChunk.java`
- Modify: `mvel3-ast/src/main/java/com/github/javaparser/metamodel/OOPathExprMetaModel.java`

**Interfaces:**
- Produces: `OOPathExpr.getRoot()` / `setRoot(Expression)`,
  `OOPathChunk.getCondition()` returns `NodeList<Expression>` (changed
  from `NodeList<DrlxExpression>`)

- [ ] **Step 1: Add root field to OOPathExpr**

Add a `root` field (`Expression`) to `OOPathExpr`. Add constructor
parameter, getter/setter, and wire into `remove()`/`replace()`:

```java
private Expression root;

@AllFieldsConstructor
public OOPathExpr(Expression root, NodeList<OOPathChunk> chunks) {
    this(null, root, chunks);
}

public OOPathExpr(TokenRange tokenRange, Expression root, NodeList<OOPathChunk> chunks) {
    super(tokenRange);
    setRoot(root);
    setChunks(chunks);
    customInitialization();
}

public Expression getRoot() { return root; }

public OOPathExpr setRoot(final Expression root) {
    assertNotNull(root);
    if (root == this.root) return this;
    if (this.root != null) this.root.setParentNode(null);
    this.root = root;
    setAsParentNodeOf(root);
    return this;
}
```

Update `remove()` and `replace()` to handle the `root` node.

- [ ] **Step 2: Change OOPathChunk condition type from DrlxExpression to Expression**

In `OOPathChunk.java`, change:
- Field: `private NodeList<DrlxExpression> condition;` → `private NodeList<Expression> condition;`
- Getter return type: `NodeList<DrlxExpression>` → `NodeList<Expression>`
- Setter parameter type: `NodeList<DrlxExpression>` → `NodeList<Expression>`
- `remove()`/`replace()` casts: `(DrlxExpression)` → `(Expression)`

- [ ] **Step 3: Update OOPathExprMetaModel if needed**

Check if `OOPathExprMetaModel` needs a property descriptor for `root`.
Follow the pattern used by other meta-models in the same package.

- [ ] **Step 4: Update MVELPrintVisitor for the root expression**

In `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java`,
update `visit(OOPathExpr)` (~line 425) to print the root expression
before the chunks:

```java
@Override
public void visit(OOPathExpr oopathExpr, Void arg) {
    printComment(oopathExpr.getComment(), arg);
    oopathExpr.getRoot().accept(this, arg);
    printer.print("./");
    NodeList<OOPathChunk> chunks = oopathExpr.getChunks();
    for (int i = 0; i < chunks.size(); i++) {
        if (i > 0) printer.print("/");
        final OOPathChunk chunk = chunks.get(i);
        // ... existing chunk printing logic
    }
}
```

- [ ] **Step 5: Update MvelTypeExtractor for OOPathExpr if needed**

Check `mvel3-core/src/main/java/org/mvel3/MvelTypeExtractor.java` (~line 186)
and update `visit(OOPathExpr)` if the root field changes the visit pattern.

- [ ] **Step 6: Build javaparser-mvel fork and install**

Run: `mvn clean install -pl mvel3-ast`

Expected: Build succeeds with the modified AST nodes.

- [ ] **Step 7: Commit**

```
wip: add root to OOPathExpr, change OOPathChunk conditions to Expression Refs #545
```

### Task 3: Create test model classes for OOPath scenarios

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/Address.java`

**Interfaces:**
- Produces: `Address` with `zipCode`, `active` fields; `Person` already
  has `List<Address> addresses` and single `Address address`

- [ ] **Step 1: Add fields to Address for OOPath test scenarios**

`Address` currently only has `city`. Add `zipCode` (String) and `active`
(boolean) fields with getters/setters:

```java
private String zipCode;
private boolean active;

public String getZipCode() { return zipCode; }
public void setZipCode(String zipCode) { this.zipCode = zipCode; }
public boolean isActive() { return active; }
public void setActive(boolean active) { this.active = active; }
```

- [ ] **Step 2: Verify existing tests still pass**

Run: `mvn test -pl mvel3-core`

Expected: All existing tests pass — the new fields don't break anything.

- [ ] **Step 3: Commit**

```
wip: add zipCode and active fields to Address for OOPath tests Refs #545
```

---

## Batch 3: Interpreter — OOPath evaluates

### Task 4: Implement visitOoPathNavigationExpression in the interpreter

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Create: `mvel3-core/src/test/java/org/mvel3/interpreter/InterpreterOOPathTest.java`

**Interfaces:**
- Consumes: `ooPathExpression` parse rule (Task 1), `Address` model (Task 3),
  `getProperty()` and `resolveProperty()` from `Mvel3InterpreterVisitor`
- Produces: `visitOoPathNavigationExpression()` method that evaluates
  OOPath expressions

- [ ] **Step 1: Write failing test — single-level traversal without predicate**

Create `InterpreterOOPathTest.java`:

```java
package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import org.mvel3.Address;
import org.mvel3.Person;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InterpreterOOPathTest {

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expression).eval(vars);
    }

    private Map<String, Object> personWithAddresses() {
        Person person = new Person("Alice");
        Address london = new Address();
        london.setCity("London");
        london.setZipCode("SW1A 1AA");
        london.setActive(true);
        Address paris = new Address();
        paris.setCity("Paris");
        paris.setZipCode("75001");
        paris.setActive(false);
        person.setAddresses(List.of(london, paris));
        return Map.of("person", person);
    }

    @Test
    void singleLevelTraversalWithoutPredicate() {
        List<String> cities = eval("person./addresses/city", personWithAddresses());
        assertThat(cities).containsExactly("London", "Paris");
    }
}
```

Run: `mvn test -pl mvel3-core -Dtest=InterpreterOOPathTest#singleLevelTraversalWithoutPredicate`

Expected: FAIL — `visitOoPathNavigationExpression` not implemented yet.

- [ ] **Step 2: Implement visitOoPathNavigationExpression**

Add to `Mvel3InterpreterVisitor`:

```java
@Override
public Object visitOoPathNavigationExpression(Mvel3Parser.OoPathNavigationExpressionContext ctx) {
    Object root = visit(ctx.ooPathExpression().expression());
    if (root == null) return List.of();

    List<Object> current = List.of(root);

    for (Mvel3Parser.OoPathSegmentContext segment : ctx.ooPathExpression().ooPathSegment()) {
        List<Object> next = new java.util.ArrayList<>();
        String fieldName = segment.identifier() != null ? segment.identifier().getText() : null;

        for (Object element : current) {
            if (element == null) continue;

            Object value = fieldName != null ? getProperty(element, fieldName, segment) : element;
            if (value == null) continue;

            Iterable<?> items = toIterable(value);
            for (Object item : items) {
                if (item == null) continue;
                if (segment.expression() != null) {
                    EvalContext scopedCtx = new EvalContext(evalContext);
                    populateScope(scopedCtx, item);
                    Object predResult = evaluateWithContext(segment.expression(), scopedCtx);
                    if (!toBoolean(predResult)) continue;
                }
                next.add(item);
            }
        }
        current = next;
    }
    return current.size() == 1 && !anySegmentWasCollection ? current.get(0) : current;
}
```

The actual implementation will need helper methods:

```java
private static Iterable<?> toIterable(Object value) {
    if (value instanceof Iterable<?> iter) return iter;
    if (value.getClass().isArray()) return java.util.Arrays.asList((Object[]) value);
    return List.of(value);
}
```

And a method to populate the scoped context with an element's properties
for implicit predicate scoping:

```java
private void populateScope(EvalContext ctx, Object element) {
    // Use reflection to expose the element's bean properties as variables
    for (java.beans.PropertyDescriptor pd :
            java.beans.Introspector.getBeanInfo(element.getClass()).getPropertyDescriptors()) {
        if (pd.getReadMethod() != null && !"class".equals(pd.getName())) {
            try {
                ctx.declareVariable(pd.getName(), pd.getReadMethod().invoke(element));
            } catch (Exception ignored) {}
        }
    }
}
```

Track whether any segment encountered a collection to decide scalar vs
list return. This will be refined as we add tests.

- [ ] **Step 3: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=InterpreterOOPathTest#singleLevelTraversalWithoutPredicate`

Expected: PASS

- [ ] **Step 4: Commit**

```
wip: implement visitOoPathNavigationExpression in interpreter Refs #545
```

### Task 5: Add predicate, null-safety, and multi-level interpreter tests

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/interpreter/InterpreterOOPathTest.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
  (fix issues found by tests)

**Interfaces:**
- Consumes: `visitOoPathNavigationExpression()` from Task 4

- [ ] **Step 1: Write tests for predicates**

```java
@Test
void singleLevelWithPredicate() {
    List<String> zips = eval("person./addresses[city == \"London\"]/zipCode",
                             personWithAddresses());
    assertThat(zips).containsExactly("SW1A 1AA");
}

@Test
void predicateWithCompoundCondition() {
    List<String> cities = eval(
        "person./addresses[city == \"London\" && active]/city",
        personWithAddresses());
    assertThat(cities).containsExactly("London");
}
```

- [ ] **Step 2: Run tests, fix any issues in the visitor**

Run: `mvn test -pl mvel3-core -Dtest=InterpreterOOPathTest`

Expected: All tests PASS. Fix scoping or predicate evaluation issues
as found.

- [ ] **Step 3: Write null-safety tests**

```java
@Test
void nullRootReturnsEmptyList() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("person", null);
    List<?> result = eval("person./addresses/city", vars);
    assertThat(result).isEmpty();
}

@Test
void nullMidPathProducesEmpty() {
    Person person = new Person("Bob");
    // person.address is null (single address, not list)
    Map<String, Object> vars = Map.of("person", person);
    Object result = eval("person./address/city", vars);
    // Single-value path with null mid-segment -> null
    assertThat(result).isNull();
}
```

- [ ] **Step 4: Write scalar path tests (no collection encountered)**

```java
@Test
void scalarPathReturnsSingleValue() {
    Person person = new Person("Alice");
    Address addr = new Address();
    addr.setCity("London");
    person.setAddress(addr);
    Map<String, Object> vars = Map.of("person", person);
    String city = eval("person./address/city", vars);
    assertThat(city).isEqualTo("London");
}
```

- [ ] **Step 5: Write multi-level traversal test (future — when model supports it)**

If `Address` doesn't have nested collections, test multi-segment scalar
chains:

```java
@Test
void multiSegmentScalarChain() {
    Person alice = new Person("Alice");
    Person bob = new Person("Bob");
    alice.getParent();  // parent is already a field on Person
    // person./parent/name — scalar chain
    Map<String, Object> vars = Map.of("person", new Person("Alice", bob));
    String parentName = eval("person./parent/name", vars);
    assertThat(parentName).isEqualTo("Bob");
}
```

- [ ] **Step 6: Run all OOPath tests**

Run: `mvn test -pl mvel3-core -Dtest=InterpreterOOPathTest`

Expected: All PASS.

- [ ] **Step 7: Run full test suite to check for regressions**

Run: `mvn test -pl mvel3-core`

Expected: All existing tests still pass.

- [ ] **Step 8: Commit**

```
wip: add predicate, null-safety, and multi-level OOPath interpreter tests Refs #545
```

---

## Batch 4: ANTLR-to-AST Visitor — OOPath builds JavaParser nodes

### Task 6: Implement visitOoPathNavigationExpression in Mvel3ToJavaParserVisitor

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java`

**Interfaces:**
- Consumes: `ooPathExpression` parse rule (Task 1), `OOPathExpr`/`OOPathChunk`
  AST nodes (Task 2)
- Produces: `visitOoPathNavigationExpression()` that converts ANTLR parse
  tree to `OOPathExpr` JavaParser AST node

- [ ] **Step 1: Implement the visitor method**

```java
@Override
public Node visitOoPathNavigationExpression(Mvel3Parser.OoPathNavigationExpressionContext ctx) {
    Mvel3Parser.OoPathExpressionContext ooCtx = ctx.ooPathExpression();
    Expression root = (Expression) visit(ooCtx.expression());

    NodeList<OOPathChunk> chunks = new NodeList<>();
    for (Mvel3Parser.OoPathSegmentContext seg : ooCtx.ooPathSegment()) {
        SimpleName field = seg.identifier() != null
            ? new SimpleName(seg.identifier().getText())
            : new SimpleName("");

        NodeList<Expression> conditions = new NodeList<>();
        if (seg.expression() != null) {
            conditions.add((Expression) visit(seg.expression()));
        }

        chunks.add(new OOPathChunk(field, null, conditions));
    }

    return new OOPathExpr(root, chunks);
}
```

- [ ] **Step 2: Build and verify**

Run: `mvn clean install -pl mvel3-core`

Expected: Build succeeds.

- [ ] **Step 3: Commit**

```
wip: implement visitOoPathNavigationExpression in Mvel3ToJavaParserVisitor Refs #545
```

---

## References

- `docs/specs/issue-545-oopath-navigation-syntax/2026-12-17-oopath-navigation-syntax-design.md` — design spec
- `.notes/specs/issue-545-oopath-navigation-syntax/decisions.md` — D1-D7 decisions
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — lexer grammar
- `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — parser grammar
- `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/OOPathExpr.java` — AST node
- `mvel3-ast/src/main/java/org/mvel3/parser/ast/expr/OOPathChunk.java` — AST chunk node
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — interpreter visitor
- `mvel3-core/src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — ANTLR→JP visitor
- `mvel3-core/src/main/java/org/mvel3/parser/printer/MVELPrintVisitor.java:425` — OOPath printer
- `mvel3-core/src/test/java/org/mvel3/Person.java` — test model (has addresses field)
- `mvel3-core/src/test/java/org/mvel3/Address.java` — test model (city, to add zipCode/active)
- permuplate `OOPathStep.java`, `RuleDefinition.executePipeline()` — runtime pipeline pattern
- GitHub #545 — OOPath navigation syntax issue
- GitHub #535 — epic: close INTERPRETED mode gaps
