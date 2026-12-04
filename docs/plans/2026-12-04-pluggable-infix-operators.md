# Pluggable Infix Operators Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #505 — Pluggable infix operators (contains, matches, soundslike)
**Issue group:** #505

**Goal:** Add pluggable infix operators that transpile to method calls, with
annotation-based SPI, optional arguments, imperfect reasoning prefix, and
multiple execution strategies.

**Architecture:** Context-free ANTLR4 grammar rule
`expression '~'? identifier ('(' expressionList? ')')? expression` accepts all
infix patterns. Validation and code generation happen in the semantic phase
(MVELToJavaRewriter). Operators are registered via `MVELBuilder.addOperator()`
with an annotation-based SPI (`@InfixOperator`, `@Left`, `@Right`, `@Arg`).

**Tech Stack:** ANTLR4, JavaParser (mvel fork), JUnit 5, AssertJ

## Global Constraints

- JDK 17+, Maven 3.8.7+
- javaparser-mvel fork must be built and installed locally before MVEL3 build
- ANTLR4 grammar changes require `mvn generate-sources` to regenerate parser
- All tests use `MvelParser.Factory.USE_ANTLR = true`
- Tests use JUnit 5 + AssertJ assertions

---

## Batch 1: Parsing Foundation — grammar parses infix expressions

### Task 1: Create InfixOperatorExpr AST node in javaparser-mvel fork

**Repo:** `/Users/mdproctor/dev/javaparser-mvel`

**Files:**
- Create: `javaparser-core/src/main/java/org/mvel3/parser/ast/expr/InfixOperatorExpr.java`
- Modify: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitor.java` (add visit method)
- Modify: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlVoidVisitorAdapter.java` (add visit method)
- Modify: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitor.java` (add visit method)
- Modify: `javaparser-core/src/main/java/org/mvel3/parser/ast/visitor/DrlGenericVisitorAdapter.java` (add visit method)

**Interfaces:**
- Produces: `InfixOperatorExpr` with fields `left` (Expression), `right` (Expression), `operator` (SimpleName), `arguments` (NodeList\<Expression\>), `imperfect` (boolean). Extends `Expression`.

- [ ] **Step 1: Study existing custom AST node for the pattern**

Read `BigDecimalLiteralExpr.java` to understand the base class, constructor pattern, and visitor integration:
```bash
# In /Users/mdproctor/dev/javaparser-mvel
cat javaparser-core/src/main/java/org/mvel3/parser/ast/expr/BigDecimalLiteralExpr.java
```

Also study `PointFreeExpr.java` for a binary expression pattern with operator and arguments.

- [ ] **Step 2: Write InfixOperatorExpr.java**

Create `javaparser-core/src/main/java/org/mvel3/parser/ast/expr/InfixOperatorExpr.java`:

```java
package org.mvel3.parser.ast.expr;

import com.github.javaparser.TokenRange;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;

public class InfixOperatorExpr extends Expression {
    private Expression left;
    private Expression right;
    private SimpleName operator;
    private NodeList<Expression> arguments;
    private boolean imperfect;

    public InfixOperatorExpr(TokenRange tokenRange, Expression left,
                             Expression right, SimpleName operator,
                             NodeList<Expression> arguments,
                             boolean imperfect) {
        super(tokenRange);
        this.left = left;
        this.right = right;
        this.operator = operator;
        this.arguments = arguments;
        this.imperfect = imperfect;
    }

    // Getters
    public Expression getLeft() { return left; }
    public Expression getRight() { return right; }
    public SimpleName getOperator() { return operator; }
    public NodeList<Expression> getArguments() { return arguments; }
    public boolean isImperfect() { return imperfect; }

    // Setters
    public InfixOperatorExpr setLeft(Expression left) { this.left = left; return this; }
    public InfixOperatorExpr setRight(Expression right) { this.right = right; return this; }
    public InfixOperatorExpr setOperator(SimpleName operator) { this.operator = operator; return this; }
    public InfixOperatorExpr setArguments(NodeList<Expression> arguments) { this.arguments = arguments; return this; }
    public InfixOperatorExpr setImperfect(boolean imperfect) { this.imperfect = imperfect; return this; }
}
```

Note: the exact visitor accept/clone methods depend on the patterns used in the existing custom nodes. Match `PointFreeExpr`'s pattern for visitor integration.

- [ ] **Step 3: Add visitor methods to DrlVoidVisitor and DrlGenericVisitor interfaces**

Add `void visit(InfixOperatorExpr n, A arg);` to `DrlVoidVisitor<A>`.
Add `R visit(InfixOperatorExpr n, A arg);` to `DrlGenericVisitor<R, A>`.
Add default implementations to adapter classes.

- [ ] **Step 4: Build and install javaparser-mvel**

```bash
mvn -f /Users/mdproctor/dev/javaparser-mvel/pom.xml clean install -DskipTests
```

Expected: BUILD SUCCESS. The updated jar is now in `~/.m2/repository/`.

- [ ] **Step 5: Commit in javaparser-mvel**

```bash
git -C /Users/mdproctor/dev/javaparser-mvel add -A
git -C /Users/mdproctor/dev/javaparser-mvel commit -m "feat: add InfixOperatorExpr AST node for pluggable infix operators

Refs mvel/mvel#505"
```

---

### Task 2: Add grammar alternatives + visitor + converter

**Repo:** `/Users/mdproctor/dev/mvel`

**Files:**
- Modify: `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:127-130` (add two expression alternatives)
- Create: `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/InfixOperatorExpressionConverter.java`
- Modify: `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java:200` (add visitor methods)
- Test: `src/test/java/org/mvel3/parser/antlr4/Antlr4MvelParserTest.java` (or new test class)

**Interfaces:**
- Consumes: `InfixOperatorExpr` from javaparser-mvel (Task 1)
- Produces: `visitInfixOperatorExpression()` visitor method, `InfixOperatorExpressionConverter.convert()` static method

- [ ] **Step 1: Write failing parse test**

Add a test that parses `a contains b` and verifies it produces an `InfixOperatorExpr` AST node. Use the existing `Antlr4MvelParserTest` pattern or create a new test class:

```java
@Test
void testInfixOperatorParsing() {
    // Parse "a contains b" as MVEL expression
    // Verify the resulting AST contains an InfixOperatorExpr
    // with left="a", operator="contains", right="b", imperfect=false
}
```

- [ ] **Step 2: Run test to verify it fails**

```bash
mvn test -Dtest=Antlr4MvelParserTest#testInfixOperatorParsing
```

Expected: FAIL — no grammar rule matches `a contains b` as infix.

- [ ] **Step 3: Add grammar alternatives to Mvel3Parser.g4**

In the `expression` rule, after the `instanceof` alternative (line 128) and before equality (line 130), add:

```antlr
    // Level 8.5, Named infix operators (crisp and imperfect)
    | expression '~'? identifier ('(' expressionList? ')')? expression  #InfixOperatorExpression
    // Level 8.5, Imperfect symbolic operators
    | expression '~' bop = ('==' | '!=' | '<=' | '>=' | '>' | '<') ('(' expressionList? ')')? expression  #ImperfectOperatorExpression
```

- [ ] **Step 4: Regenerate ANTLR4 sources**

```bash
mvn generate-sources
```

Expected: `Mvel3Parser.java` and `Mvel3ParserVisitor.java` regenerated with new `visitInfixOperatorExpression` and `visitImperfectOperatorExpression` methods.

- [ ] **Step 5: Create InfixOperatorExpressionConverter**

Create `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/InfixOperatorExpressionConverter.java`:

```java
package org.mvel3.parser.antlr4.mveltojavaparser.expressions;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.SimpleName;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;

import static org.mvel3.parser.util.AstUtils.tokenRange;

public class InfixOperatorExpressionConverter {

    public static Node convert(
            final Mvel3Parser.InfixOperatorExpressionContext ctx,
            final Mvel3ToJavaParserVisitor visitor) {
        Expression left = (Expression) visitor.visit(ctx.expression(0));
        Expression right = (Expression) visitor.visit(ctx.expression(1));
        String operatorName = ctx.identifier().getText();
        boolean imperfect = ctx.getChild(0) instanceof org.antlr.v4.runtime.tree.TerminalNode
                && ctx.getChild(0).getText().equals("~");
        // Check if ~ is present by examining tokens before the identifier

        NodeList<Expression> arguments = new NodeList<>();
        if (ctx.expressionList() != null) {
            for (Mvel3Parser.ExpressionContext exprCtx : ctx.expressionList().expression()) {
                arguments.add((Expression) visitor.visit(exprCtx));
            }
        }

        return new InfixOperatorExpr(
                tokenRange(ctx),
                left, right,
                new SimpleName(operatorName),
                arguments,
                imperfect);
    }
}
```

Note: The exact mechanism for detecting the `~` prefix depends on how ANTLR4
generates the context. Check `ctx.getTokens()` or the child tree structure.
The implementer should inspect the generated `InfixOperatorExpressionContext`
class to determine the correct detection method.

- [ ] **Step 6: Add visitor methods to Mvel3ToJavaParserVisitor**

Add after `visitPowerExpression` (around line 200):

```java
@Override
public Node visitInfixOperatorExpression(Mvel3Parser.InfixOperatorExpressionContext ctx) {
    return InfixOperatorExpressionConverter.convert(ctx, this);
}

@Override
public Node visitImperfectOperatorExpression(Mvel3Parser.ImperfectOperatorExpressionContext ctx) {
    return ImperfectOperatorExpressionConverter.convert(ctx, this);
}
```

- [ ] **Step 7: Run test to verify it passes**

```bash
mvn test -Dtest=Antlr4MvelParserTest#testInfixOperatorParsing
```

Expected: PASS — `a contains b` parses to InfixOperatorExpr.

- [ ] **Step 8: Add additional parse tests**

Test cases:
- `a strsim(0.8) b` → InfixOperatorExpr with arguments=[0.8]
- `a strsim(0.8, "jaro") b` → arguments=[0.8, "jaro"]
- `a ~contains b` → imperfect=true
- `a ~strsim(0.8) b` → imperfect=true, arguments=[0.8]
- `a + b contains c && d` → precedence test: `((a + b) contains c) && d`
- `a contains ~b` → crisp contains, right operand is unary bitwise NOT of b

```bash
mvn test -Dtest=Antlr4MvelParserTest
```

Expected: All parse tests pass.

- [ ] **Step 9: Commit**

```bash
git add src/main/antlr4/ src/main/java/org/mvel3/parser/antlr4/ src/test/
git commit -m "feat: add infix operator grammar rules, visitor, and converter

Adds InfixOperatorExpression and ImperfectOperatorExpression alternatives
to the expression rule at relational precedence level. Parser now accepts
a contains b, a strsim(0.8) b, a ~contains b etc.

Refs #505"
```

---

## Batch 2: Static Operator Pipeline — end-to-end transpilation

### Task 3: Create operator annotations and OperatorRegistry

**Files:**
- Create: `src/main/java/org/mvel3/operator/InfixOperator.java` (annotation)
- Create: `src/main/java/org/mvel3/operator/Left.java` (annotation)
- Create: `src/main/java/org/mvel3/operator/Right.java` (annotation)
- Create: `src/main/java/org/mvel3/operator/Arg.java` (annotation)
- Create: `src/main/java/org/mvel3/operator/Lifecycle.java` (enum)
- Create: `src/main/java/org/mvel3/operator/OperatorDescriptor.java` (resolved operator metadata)
- Create: `src/main/java/org/mvel3/operator/OperatorRegistry.java`
- Test: `src/test/java/org/mvel3/operator/OperatorRegistryTest.java`

**Interfaces:**
- Produces: `OperatorRegistry` with `register(Class<?>)`, `get(String operatorName)`, `getImperfect(String operatorName)`. `OperatorDescriptor` with `methodName()`, `declaringClass()`, `leftParamIndex()`, `rightParamIndex()`, `argParamIndices()`, `isStatic()`, `lifecycle()`.

- [ ] **Step 1: Write failing test for OperatorRegistry**

```java
@Test
void testRegisterStaticOperator() {
    OperatorRegistry registry = new OperatorRegistry();
    registry.register(TestContainsOperator.class);
    OperatorDescriptor desc = registry.get("contains");
    assertThat(desc).isNotNull();
    assertThat(desc.isStatic()).isTrue();
    assertThat(desc.methodName()).isEqualTo("contains");
}

@InfixOperator("contains")
public static class TestContainsOperator {
    public static boolean contains(@Left Collection<?> c, @Right Object e) {
        return c.contains(e);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

```bash
mvn test -Dtest=OperatorRegistryTest#testRegisterStaticOperator
```

Expected: FAIL — classes don't exist yet.

- [ ] **Step 3: Create annotation types**

Create `@InfixOperator`, `@Left`, `@Right`, `@Arg` annotations in `org.mvel3.operator` package. All are `@Retention(RUNTIME)`, `@Target` appropriate to each (TYPE for InfixOperator, PARAMETER for Left/Right/Arg).

```java
// InfixOperator.java
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface InfixOperator {
    String value();
    boolean imperfect() default false;
    Lifecycle lifecycle() default Lifecycle.AUTO;
}

// Lifecycle.java
public enum Lifecycle { AUTO, MANAGED }
```

- [ ] **Step 4: Create OperatorDescriptor and OperatorRegistry**

`OperatorDescriptor`: immutable record holding resolved metadata from scanning the annotated class. Fields: `name`, `declaringClass`, `method`, `leftParamIndex`, `rightParamIndex`, `argParamIndices` (int[]), `isStatic`, `lifecycle`, `imperfect`.

`OperatorRegistry`: holds `Map<String, OperatorDescriptor>` for crisp operators and `Map<String, OperatorDescriptor>` for imperfect variants. `register(Class<?>)` scans annotations via reflection. `get(String)` returns crisp. `getImperfect(String)` returns imperfect variant.

- [ ] **Step 5: Run test to verify it passes**

```bash
mvn test -Dtest=OperatorRegistryTest
```

- [ ] **Step 6: Add more registry tests**

Test cases: static method detection, missing annotations error, imperfect variant registration, duplicate operator name error.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/org/mvel3/operator/ src/test/java/org/mvel3/operator/
git commit -m "feat: add operator annotations and OperatorRegistry

@InfixOperator, @Left, @Right, @Arg annotations for declaring pluggable
operators. OperatorRegistry scans annotated classes via reflection and
builds OperatorDescriptors for the transpiler.

Refs #505"
```

---

### Task 4: Rewriter integration + CompilerParameters/Builder + end-to-end test

**Files:**
- Modify: `src/main/java/org/mvel3/CompilerParameters.java:12-26` (add `operatorClasses` field)
- Modify: `src/main/java/org/mvel3/MVELBuilder.java:250` (add `addOperator` method)
- Modify: `src/main/java/org/mvel3/MVELBuilder.java:363` (pass operators to CompilerParameters)
- Modify: `src/main/java/org/mvel3/transpiler/context/TranspilerContext.java:63-77` (add OperatorRegistry field)
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:180` (add InfixOperatorExpr case)
- Test: `src/test/java/org/mvel3/MVELCompilerTest.java` (add infix operator test)

**Interfaces:**
- Consumes: `OperatorRegistry`, `OperatorDescriptor` (Task 3), `InfixOperatorExpr` (Task 1)
- Produces: End-to-end `a contains b` compilation and execution

- [ ] **Step 1: Write failing end-to-end test**

In `MVELCompilerTest.java`, add:

```java
@Test
void testInfixContainsOperator() {
    Map<String, Type<?>> types = Map.of(
        "list", new Type<>(List.class),
        "item", new Type<>(String.class));
    Map<String, Object> vars = Map.of(
        "list", List.of("a", "b", "c"),
        "item", "b");
    MVEL mvel = new MVEL();
    Evaluator<Map<String, Object>, Object, Boolean> evaluator =
        mvel.compileMapExpression("list contains item",
            Boolean.class, getImports(), types,
            Set.of(TestContainsOperator.class));  // new parameter
    assertThat(evaluator.eval(vars)).isTrue();
}
```

- [ ] **Step 2: Run test to verify it fails**

```bash
mvn test -Dtest=MVELCompilerTest#testInfixContainsOperator
```

Expected: FAIL — `compileMapExpression` doesn't accept operator classes yet.

- [ ] **Step 3: Add `operatorClasses` to CompilerParameters**

Add `Set<Class<?>> operatorClasses` field to the `CompilerParameters` record. Update all existing call sites to pass `Set.of()` for the new field.

- [ ] **Step 4: Add `addOperator` to MVELBuilder**

Follow the `addImport` pattern at line 250:

```java
private Set<Class<?>> operatorClasses;

public MVELBuilder<C, W, O> addOperator(Class<?> operatorClass) {
    if (operatorClasses == null) {
        operatorClasses = new LinkedHashSet<>();
    }
    operatorClasses.add(operatorClass);
    return this;
}
```

Update `build()` to pass `operatorClasses` to `CompilerParameters`.

- [ ] **Step 5: Add OperatorRegistry to TranspilerContext**

Add field around line 63:
```java
private OperatorRegistry operatorRegistry;
```

Initialize in constructor from `evaluatorInfo.operatorClasses()`:
```java
this.operatorRegistry = new OperatorRegistry();
if (evaluatorInfo.operatorClasses() != null) {
    evaluatorInfo.operatorClasses().forEach(operatorRegistry::register);
}
```

Add getter: `public OperatorRegistry getOperatorRegistry()`.

- [ ] **Step 6: Add InfixOperatorExpr case to MVELToJavaRewriter.rewriteNode()**

In the switch at line 180, add:

```java
case "InfixOperatorExpr": {
    InfixOperatorExpr infixExpr = (InfixOperatorExpr) node;
    rewriteNode(infixExpr.getLeft());
    rewriteNode(infixExpr.getRight());
    infixExpr.getArguments().forEach(this::rewriteNode);
    rewriteInfixOperator(infixExpr);
    break;
}
```

Add `rewriteInfixOperator` method that:
1. Looks up operator in `context.getOperatorRegistry()`
2. If not found → throw descriptive error
3. Gets the `OperatorDescriptor`
4. For static strategy: generates `MethodCallExpr` — `DeclaringClass.methodName(left, right, args...)`
5. Replaces the `InfixOperatorExpr` node with the generated `MethodCallExpr`

- [ ] **Step 7: Wire operator classes through MVEL convenience methods**

Add an overload or parameter path so `mvel.compileMapExpression()` can accept operator classes. Follow the existing pattern for how imports flow through.

- [ ] **Step 8: Run end-to-end test**

```bash
mvn test -Dtest=MVELCompilerTest#testInfixContainsOperator
```

Expected: PASS — `list contains item` compiles to `TestContainsOperator.contains(list, item)`, executes, returns true.

- [ ] **Step 9: Add negative test**

Test that using an unregistered operator produces a clear error:

```java
@Test
void testUnregisteredOperatorError() {
    // Compile "a foo b" without registering "foo"
    // Expect: descriptive error message about unknown operator
}
```

- [ ] **Step 10: Run full test suite**

```bash
mvn test
```

Expected: All 2280+ tests pass, no regressions.

- [ ] **Step 11: Commit**

```bash
git add src/main/java/ src/test/java/
git commit -m "feat: end-to-end infix operator transpilation for static methods

Wires OperatorRegistry through CompilerParameters → TranspilerContext →
MVELToJavaRewriter. Static method operators now transpile from
'a contains b' to 'ContainsOperator.contains(a, b)' and compile/execute.

Refs #505"
```

---

## Batch 3: Parameterized Operators — arguments and @Arg mapping

### Task 5: Handle inline arguments with @Arg positional mapping

**Files:**
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (extend `rewriteInfixOperator`)
- Create: `src/test/java/org/mvel3/operator/TestStrsimOperator.java` (test operator with args)
- Modify: `src/test/java/org/mvel3/MVELCompilerTest.java` (add parameterized test)

**Interfaces:**
- Consumes: `OperatorDescriptor.argParamIndices()` from Task 3
- Produces: `a strsim(0.8) b` transpiles to `StrsimOperator.strsim(a, b, 0.8)`

- [ ] **Step 1: Write failing test**

```java
@Test
void testParameterizedInfixOperator() {
    // "name strsim(0.8) otherName" with String variables
    // TestStrsimOperator.strsim(@Left String, @Right String, @Arg double)
    // Returns double (similarity score)
    // Assert result > 0.0 for similar strings
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: FAIL — rewriter doesn't handle arguments yet.

- [ ] **Step 3: Extend rewriteInfixOperator to map @Arg parameters**

In the generated `MethodCallExpr`, append argument expressions after left and right operands, in positional order matching `@Arg` parameter indices from the `OperatorDescriptor`.

- [ ] **Step 4: Run test to verify it passes**

```bash
mvn test -Dtest=MVELCompilerTest#testParameterizedInfixOperator
```

- [ ] **Step 5: Add multi-argument test**

Test `a strsim(0.8, "jaro") b` with two @Arg parameters.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/ src/test/java/
git commit -m "feat: parameterized infix operators with @Arg positional mapping

a strsim(0.8) b transpiles to StrsimOperator.strsim(a, b, 0.8).
Multiple @Arg parameters supported with left-to-right positional mapping.

Refs #505"
```

---

## Batch 4: Instance Strategies — reusable and per-call

### Task 6: Instance-based execution strategies

**Files:**
- Modify: `src/main/java/org/mvel3/operator/OperatorRegistry.java` (detect instance strategy)
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (generate instance code)
- Create: `src/test/java/org/mvel3/operator/TestInstanceOperator.java` (test operator class)
- Modify: `src/test/java/org/mvel3/MVELCompilerTest.java`

**Interfaces:**
- Consumes: `OperatorDescriptor.isStatic()`, `OperatorDescriptor.lifecycle()`
- Produces: Reusable instance (constant args → field) and per-call instance (variable args → new)

- [ ] **Step 1: Write failing test for reusable instance**

```java
@Test
void testReusableInstanceOperator() {
    // "name strsim(0.8) otherName"
    // TestInstanceStrsimOperator has constructor(@Arg double) and eval(@Left, @Right)
    // Constant arg 0.8 → reusable instance generated as a field
}
```

- [ ] **Step 2: Run test, verify fails**

- [ ] **Step 3: Extend OperatorRegistry to detect instance strategy**

When scanning the annotated class: if constructor has `@Arg` parameters AND an instance method has `@Left`/`@Right`, mark as instance strategy. Record constructor param indices and eval method separately.

- [ ] **Step 4: Extend rewriter for instance strategy**

For reusable instances (constant args): generate a `private static final` field in the evaluator class with the operator instance. In the eval method, call `__op_name.eval(left, right)`.

For per-call instances (variable args): generate `new OperatorClass(arg).eval(left, right)` inline.

The transpiler detects constant vs. variable by checking whether argument expressions are literals or contain variable references.

- [ ] **Step 5: Run tests**

```bash
mvn test -Dtest=MVELCompilerTest
```

- [ ] **Step 6: Add per-call instance test**

Test with a variable argument: `a strsim(threshold) b` where threshold is a declared variable.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/ src/test/java/
git commit -m "feat: instance-based execution strategies for infix operators

Reusable instances for constant args (cached as field), per-call
instances for variable args. Strategy detected from operator class
structure: constructor with @Arg → instance; static method → static.

Refs #505"
```

---

## Batch 5: Imperfect Reasoning — ~ prefix

### Task 7: Handle ~ prefix for named infix operators

**Files:**
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (imperfect variant lookup)
- Create: `src/test/java/org/mvel3/operator/TestFuzzyContainsOperator.java`
- Modify: `src/test/java/org/mvel3/MVELCompilerTest.java`

**Interfaces:**
- Consumes: `InfixOperatorExpr.isImperfect()`, `OperatorRegistry.getImperfect()`
- Produces: `a ~contains b` transpiles to `FuzzyContainsOperator.contains(a, b)`

- [ ] **Step 1: Write failing test**

```java
@Test
void testImperfectInfixOperator() {
    // "list ~contains item" with imperfect variant registered
    // TestFuzzyContainsOperator (@InfixOperator(value="contains", imperfect=true))
    // Returns double (probability) instead of boolean
}
```

- [ ] **Step 2: Run test, verify fails**

- [ ] **Step 3: Extend rewriter for imperfect flag**

In `rewriteInfixOperator`: check `infixExpr.isImperfect()`. If true, look up via `registry.getImperfect(operatorName)` instead of `registry.get(operatorName)`. If no imperfect variant registered → error.

- [ ] **Step 4: Run test, verify passes**

- [ ] **Step 5: Add test for imperfect with arguments**

Test `a ~strsim(0.8) b` — imperfect + parameterized.

- [ ] **Step 6: Run full test suite**

```bash
mvn test
```

Expected: All tests pass.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/ src/test/java/
git commit -m "feat: imperfect reasoning prefix for named infix operators

a ~contains b looks up the imperfect variant of 'contains' in the
operator registry. Supports both simple and parameterized forms.

Refs #505"
```

---

### Task 8: Handle ~ prefix for symbolic operators

**Files:**
- Create: `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/ImperfectOperatorExpressionConverter.java`
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (add ImperfectOperatorExpr case)
- Modify: `src/test/java/org/mvel3/MVELCompilerTest.java`

**Interfaces:**
- Consumes: `OperatorRegistry.getImperfect()`, `InfixOperatorExpr` (reused — imperfect symbolic produces same AST node with operator set to the symbolic operator string)
- Produces: `a ~==(0.8) b` transpiles to the imperfect equality operator's method call

- [ ] **Step 1: Write failing test**

```java
@Test
void testImperfectSymbolicOperator() {
    // "a ~==(0.8) b" with imperfect "==" variant registered
    // TestFuzzyEqualsOperator (@InfixOperator(value="==", imperfect=true))
    // Returns double (probability) instead of boolean
}
```

- [ ] **Step 2: Run test, verify fails**

- [ ] **Step 3: Create ImperfectOperatorExpressionConverter**

Similar to `InfixOperatorExpressionConverter` but handles symbolic operators. The operator name comes from `ctx.bop` (the symbolic operator token: `==`, `!=`, etc.). Always sets `imperfect=true`. Produces an `InfixOperatorExpr` with the operator name set to the symbolic operator string.

- [ ] **Step 4: Add ImperfectOperatorExpr case to rewriter**

The rewriter already handles `InfixOperatorExpr` with `isImperfect()` from Task 7. If the converter produces the same AST node type, no additional rewriter changes are needed — just ensure symbolic operator names (`"=="`, `"!="`, etc.) are looked up correctly in the registry.

- [ ] **Step 5: Run test, verify passes**

- [ ] **Step 6: Add tests for other symbolic operators**

Test `a ~!=(0.8) b`, `a ~>(0.5) b`, `a ~<=(0.9) b`.

- [ ] **Step 7: Run full test suite**

```bash
mvn test
```

- [ ] **Step 8: Commit**

```bash
git add src/main/java/ src/test/java/
git commit -m "feat: imperfect reasoning for symbolic operators

a ~==(0.8) b looks up the imperfect variant of '==' in the operator
registry. Supports all relational/equality operators with optional args.

Refs #505"
```

---

---

## Batch 6: Managed Operator Strategy — externally provided operators

### Task 9: Managed lifecycle for stateful operators

**Files:**
- Modify: `src/main/java/org/mvel3/operator/OperatorRegistry.java` (managed lifecycle detection)
- Modify: `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (generate registry lookup)
- Modify: `src/main/java/org/mvel3/transpiler/CompilationUnitGenerator.java` (inject OperatorRegistry into evaluator constructor)
- Modify: `src/main/java/org/mvel3/MVELCompiler.java` (pass OperatorRegistry to evaluator at instantiation)
- Modify: `src/test/java/org/mvel3/MVELCompilerTest.java`

**Interfaces:**
- Consumes: `OperatorDescriptor.lifecycle() == MANAGED`, `OperatorRegistry`
- Produces: Evaluator accepts `OperatorRegistry` via constructor; generated code calls `registry.get("op").eval(left, right, args)`

- [ ] **Step 1: Write failing test**

```java
@Test
void testManagedOperator() {
    // Create a managed operator instance externally
    // Register it in an OperatorRegistry
    // Compile "a strsim(0.8) b" with the managed operator
    // Pass the registry to the evaluator
    // Assert the managed instance's eval method is called
}
```

- [ ] **Step 2: Run test, verify fails**

- [ ] **Step 3: Detect MANAGED lifecycle in OperatorRegistry**

When scanning a class with `@InfixOperator(lifecycle = Lifecycle.MANAGED)`:
- No public constructor expected — the instance is externally provided
- Record the eval method with `@Left`/`@Right`/`@Arg` annotations
- Store separately from static/instance operators

- [ ] **Step 4: Extend CompilationUnitGenerator to inject OperatorRegistry**

When managed operators are registered, the generated evaluator class needs:
- A constructor parameter: `OperatorRegistry __operators`
- A field to store it: `private final OperatorRegistry __operators`

Examine the existing evaluator templates in `src/main/resources/org/mvel3/`
to understand how the generated class structure works.

- [ ] **Step 5: Extend rewriter for managed strategy**

For managed operators, generate:
```java
((ManagedStrsimOperator) __operators.get("strsim")).eval(a, b, 0.8)
```

- [ ] **Step 6: Wire OperatorRegistry through MVELCompiler to evaluator**

The `MVELCompiler.compileEvaluator()` method instantiates the evaluator via reflection. When managed operators exist, pass the `OperatorRegistry` to the evaluator constructor.

- [ ] **Step 7: Run test, verify passes**

- [ ] **Step 8: Run full test suite**

```bash
mvn test
```

- [ ] **Step 9: Commit**

```bash
git add src/main/java/ src/test/java/
git commit -m "feat: managed lifecycle for externally provided operators

Operators with Lifecycle.MANAGED are injected via OperatorRegistry
at evaluator construction time. Supports stateful operators backed
by continuously updated statistical models.

Refs #505"
```

---

## Future Batches (deferred)

The following is designed but deferred to a separate issue/session:

- **Accumulate function integration**: Same SPI, different invocation context. Needs Drools DRL layer work. The MVEL3 operator infrastructure provides the foundation.

---

## References

- [2026-12-04-pluggable-infix-operators-design.md] — design spec this plan implements
- [decisions.md] — 9 design decisions with rationale
- [research-prior-art.md] — research on 9 languages and grammar analysis
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:72-161` — expression rule
- `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java:195-210` — visitor methods
- `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/PowerExpressionConverter.java:20-33` — template converter
- `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:177-180` — rewriteNode switch
- `src/main/java/org/mvel3/transpiler/context/TranspilerContext.java:43-77` — context fields
- `src/main/java/org/mvel3/CompilerParameters.java:12-26` — compiler parameters record
- `src/main/java/org/mvel3/MVELBuilder.java:250-363` — builder methods
- `/Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/expr/` — custom AST nodes
- GitHub #505 — focal issue
- GitHub #507 — ANTLR4-generated AST investigation (related)
