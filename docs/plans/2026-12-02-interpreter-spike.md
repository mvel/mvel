# Interpreter Spike Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #481 — feat: interpreter spike — tree-walking evaluator over ANTLR parse tree

**Goal:** Build a tree-walking interpreter over the ANTLR parse tree that evaluates
MVEL expressions directly, with a pluggable property resolver chain and first-class
error reporting.

**Architecture:** Stateless `Mvel3InterpreterVisitor` extends `Mvel3ParserBaseVisitor<Object>`.
All mutable state lives in `EvalContext`. Property access goes through a `PropertyResolver`
chain (MapPropertyResolver, ReflectivePropertyResolver). Error reporting wraps every failure
with ANTLR source position. A unified test suite runs the same expressions through both
compiled and interpreted paths.

**Tech Stack:** Java 17, JUnit 5, AssertJ, ANTLR4 runtime

## Global Constraints

- Java semantics for arithmetic (int/int → int, mixed → double, BigDecimal when either operand is)
- Stateless visitor — no mutable state on visitor instance
- Every test runs both compiled and interpreted, asserting identical results
- TDD — failing test first, then minimal implementation
- No control flow, no MVEL-specific syntax, no accessor caching in this spike

---

## Batch 1: Foundation — Unified test harness + literals + variables

After this batch: interpreter can evaluate literals and variable access from a Map context,
with a unified test suite proving parity with the compiled path.

### Task 1: InterpreterException and EvalContext

**Files:**
- Create: `src/main/java/org/mvel3/interpreter/InterpreterException.java`
- Create: `src/main/java/org/mvel3/interpreter/EvalContext.java`
- Test: `src/test/java/org/mvel3/interpreter/EvalContextTest.java`

**Interfaces:**
- Produces: `InterpreterException(String message, int line, int column, String expression, String subExpression, Throwable cause)` — used by all visit methods for error wrapping
- Produces: `EvalContext` with `Object getVariable(String name)`, `boolean hasVariable(String name)`, `Map<String, Object> getVariables()` — used by the visitor for variable resolution

- [ ] **Step 1: Write failing test for InterpreterException**

```java
package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class EvalContextTest {

    @Test
    void interpreterExceptionCapturesSourceLocation() {
        var ex = new InterpreterException("Cannot access property 'name' on null",
                1, 7, "person.name", "person", null);
        assertThat(ex.getMessage()).contains("line 1, column 7");
        assertThat(ex.getMessage()).contains("person.name");
        assertThat(ex.getLine()).isEqualTo(1);
        assertThat(ex.getColumn()).isEqualTo(7);
        assertThat(ex.getExpression()).isEqualTo("person.name");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=EvalContextTest#interpreterExceptionCapturesSourceLocation -pl .`
Expected: FAIL — class does not exist

- [ ] **Step 3: Implement InterpreterException**

```java
package org.mvel3.interpreter;

public class InterpreterException extends RuntimeException {

    private final int line;
    private final int column;
    private final String expression;
    private final String subExpression;

    public InterpreterException(String message, int line, int column,
                                String expression, String subExpression,
                                Throwable cause) {
        super(formatMessage(message, line, column, expression), cause);
        this.line = line;
        this.column = column;
        this.expression = expression;
        this.subExpression = subExpression;
    }

    private static String formatMessage(String message, int line, int column, String expression) {
        return String.format("%s\n  at line %d, column %d in expression: %s", message, line, column, expression);
    }

    public int getLine() { return line; }
    public int getColumn() { return column; }
    public String getExpression() { return expression; }
    public String getSubExpression() { return subExpression; }
}
```

- [ ] **Step 4: Write failing test for EvalContext variable resolution**

```java
@Test
void evalContextResolvesVariables() {
    Map<String, Object> vars = Map.of("x", 42, "name", "hello");
    var ctx = new EvalContext(vars);
    assertThat(ctx.getVariable("x")).isEqualTo(42);
    assertThat(ctx.getVariable("name")).isEqualTo("hello");
    assertThat(ctx.hasVariable("x")).isTrue();
    assertThat(ctx.hasVariable("missing")).isFalse();
}
```

- [ ] **Step 5: Implement EvalContext**

```java
package org.mvel3.interpreter;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class EvalContext {

    private final Map<String, Object> variables;
    private final List<PropertyResolver> resolvers;

    public EvalContext(Map<String, Object> variables) {
        this(variables, List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()));
    }

    public EvalContext(Map<String, Object> variables, List<PropertyResolver> resolvers) {
        this.variables = variables;
        this.resolvers = resolvers;
    }

    public Object getVariable(String name) {
        return variables.get(name);
    }

    public boolean hasVariable(String name) {
        return variables.containsKey(name);
    }

    public Map<String, Object> getVariables() {
        return variables;
    }

    public List<PropertyResolver> getResolvers() {
        return resolvers;
    }
}
```

Note: `MapPropertyResolver` and `ReflectivePropertyResolver` don't exist yet — use
`List.of()` with an empty list for this step. The resolver classes are created in Task 2.
For now, simplify the default constructor:

```java
public EvalContext(Map<String, Object> variables) {
    this(variables, Collections.emptyList());
}
```

- [ ] **Step 6: Run tests to verify they pass**

Run: `mvn test -Dtest=EvalContextTest -pl .`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add src/main/java/org/mvel3/interpreter/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: add InterpreterException and EvalContext

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 2: PropertyResolver chain (MapPropertyResolver + ReflectivePropertyResolver)

**Files:**
- Create: `src/main/java/org/mvel3/interpreter/PropertyResolver.java`
- Create: `src/main/java/org/mvel3/interpreter/MapPropertyResolver.java`
- Create: `src/main/java/org/mvel3/interpreter/ReflectivePropertyResolver.java`
- Modify: `src/main/java/org/mvel3/interpreter/EvalContext.java` — update default constructor to use resolvers
- Test: `src/test/java/org/mvel3/interpreter/PropertyResolverTest.java`

**Interfaces:**
- Produces: `PropertyResolver.resolve(Object target, String name) → Object`
- Produces: `PropertyResolver.canResolve(Object target, String name) → boolean`
- Consumes: `EvalContext` from Task 1

- [ ] **Step 1: Write failing tests for PropertyResolver chain**

```java
package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import org.mvel3.Foo;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class PropertyResolverTest {

    @Test
    void mapPropertyResolverResolvesMapEntries() {
        var resolver = new MapPropertyResolver();
        Map<String, Object> map = Map.of("x", 42, "name", "hello");
        assertThat(resolver.canResolve(map, "x")).isTrue();
        assertThat(resolver.resolve(map, "x")).isEqualTo(42);
        assertThat(resolver.canResolve(map, "missing")).isFalse();
        assertThat(resolver.canResolve("not a map", "x")).isFalse();
    }

    @Test
    void reflectivePropertyResolverResolvesGetters() {
        var resolver = new ReflectivePropertyResolver();
        var foo = new Foo();
        foo.setName("test");
        assertThat(resolver.canResolve(foo, "name")).isTrue();
        assertThat(resolver.resolve(foo, "name")).isEqualTo("test");
    }

    @Test
    void reflectivePropertyResolverResolvesBooleanIsGetters() {
        var resolver = new ReflectivePropertyResolver();
        var foo = new Foo();
        assertThat(resolver.resolve(foo, "boolTest")).isEqualTo(true);
    }

    @Test
    void reflectivePropertyResolverResolvesPublicFields() {
        var resolver = new ReflectivePropertyResolver();
        var foo = new Foo();
        foo.register = "fieldValue";
        assertThat(resolver.resolve(foo, "register")).isEqualTo("fieldValue");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=PropertyResolverTest -pl .`
Expected: FAIL — classes do not exist

- [ ] **Step 3: Implement PropertyResolver interface**

```java
package org.mvel3.interpreter;

public interface PropertyResolver {
    boolean canResolve(Object target, String name);
    Object resolve(Object target, String name);
}
```

- [ ] **Step 4: Implement MapPropertyResolver**

```java
package org.mvel3.interpreter;

import java.util.Map;

public class MapPropertyResolver implements PropertyResolver {

    @Override
    public boolean canResolve(Object target, String name) {
        return target instanceof Map<?, ?> map && map.containsKey(name);
    }

    @Override
    public Object resolve(Object target, String name) {
        return ((Map<?, ?>) target).get(name);
    }
}
```

- [ ] **Step 5: Implement ReflectivePropertyResolver**

```java
package org.mvel3.interpreter;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ReflectivePropertyResolver implements PropertyResolver {

    private static final Map<Class<?>, Map<String, Accessor>> CACHE = new ConcurrentHashMap<>();

    @Override
    public boolean canResolve(Object target, String name) {
        if (target == null) return false;
        return findAccessor(target.getClass(), name) != null;
    }

    @Override
    public Object resolve(Object target, String name) {
        Accessor accessor = findAccessor(target.getClass(), name);
        if (accessor == null) {
            throw new IllegalArgumentException(
                "No property '" + name + "' on " + target.getClass().getName());
        }
        return accessor.get(target);
    }

    private Accessor findAccessor(Class<?> clazz, String name) {
        return CACHE.computeIfAbsent(clazz, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(name, n -> buildAccessor(clazz, n));
    }

    private static Accessor buildAccessor(Class<?> clazz, String name) {
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        // Try getter: getName()
        Method method = findMethod(clazz, "get" + capitalized);
        if (method != null) return new MethodAccessor(method);
        // Try boolean getter: isName()
        method = findMethod(clazz, "is" + capitalized);
        if (method != null) return new MethodAccessor(method);
        // Try record-style accessor: name()
        method = findMethod(clazz, name);
        if (method != null) return new MethodAccessor(method);
        // Try public field
        try {
            Field field = clazz.getField(name);
            return new FieldAccessor(field);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Method findMethod(Class<?> clazz, String name) {
        try {
            return clazz.getMethod(name);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private interface Accessor {
        Object get(Object target);
    }

    private record MethodAccessor(Method method) implements Accessor {
        public Object get(Object target) {
            try {
                return method.invoke(target);
            } catch (Exception e) {
                throw new RuntimeException("Failed to invoke " + method.getName(), e);
            }
        }
    }

    private record FieldAccessor(Field field) implements Accessor {
        public Object get(Object target) {
            try {
                return field.get(target);
            } catch (Exception e) {
                throw new RuntimeException("Failed to access field " + field.getName(), e);
            }
        }
    }
}
```

- [ ] **Step 6: Update EvalContext default constructor**

Update the default constructor in `EvalContext.java` to use the resolver chain:

```java
public EvalContext(Map<String, Object> variables) {
    this(variables, List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()));
}
```

- [ ] **Step 7: Run tests to verify they pass**

Run: `mvn test -Dtest=PropertyResolverTest -pl .`
Expected: PASS

- [ ] **Step 8: Commit**

```bash
git add src/main/java/org/mvel3/interpreter/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: add PropertyResolver chain with Map and Reflective resolvers

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 3: Unified test harness + visitor skeleton with literals

**Files:**
- Create: `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Create: `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java`

**Interfaces:**
- Consumes: `EvalContext` from Task 1, `InterpreterException` from Task 1
- Produces: `Mvel3InterpreterVisitor.evaluate(ParseTree tree, EvalContext ctx) → Object` — main entry point
- Produces: Unified test methods `evalInterpreted(expr, vars)` and `evalCompiled(expr, vars, types)`

- [ ] **Step 1: Write the unified test harness with literal tests**

```java
package org.mvel3.interpreter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.*;
import org.mvel3.parser.MvelParser;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.antlr.v4.runtime.tree.ParseTree;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class Mvel3InterpreterTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    private Object evalInterpreted(String expr, Map<String, Object> vars) {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expr);
        EvalContext ctx = new EvalContext(vars);
        return new Mvel3InterpreterVisitor(expr).evaluate(tree, ctx);
    }

    private Object evalCompiled(String expr, Map<String, Object> vars) {
        MVEL mvel = new MVEL();
        return mvel.executeExpression(expr, getImports(), vars);
    }

    private void assertParity(String expr) {
        assertParity(expr, new HashMap<>());
    }

    private void assertParity(String expr, Map<String, Object> vars) {
        Object interpreted = evalInterpreted(expr, vars);
        Object compiled = evalCompiled(expr, vars);
        assertThat(interpreted)
                .as("Parity check for: %s", expr)
                .isEqualTo(compiled);
    }

    static Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        return imports;
    }

    // --- Literals ---

    @Test
    void integerLiteral() {
        assertParity("42");
    }

    @Test
    void longLiteral() {
        assertParity("42L");
    }

    @Test
    void doubleLiteral() {
        assertParity("3.14");
    }

    @Test
    void floatLiteral() {
        assertParity("3.14f");
    }

    @Test
    void stringLiteral() {
        assertParity("\"hello world\"");
    }

    @Test
    void booleanLiterals() {
        assertParity("true");
        assertParity("false");
    }

    @Test
    void nullLiteral() {
        assertParity("null");
    }

    // --- Variable access ---

    @Test
    void variableAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 42);
        assertParity("x", vars);
    }

    @Test
    void stringVariableAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "hello");
        assertParity("name", vars);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=Mvel3InterpreterTest -pl .`
Expected: FAIL — `Mvel3InterpreterVisitor` does not exist

- [ ] **Step 3: Implement visitor skeleton with literal and variable support**

```java
package org.mvel3.interpreter;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ParserBaseVisitor;

public class Mvel3InterpreterVisitor extends Mvel3ParserBaseVisitor<Object> {

    private final String expression;
    private EvalContext evalContext;

    public Mvel3InterpreterVisitor(String expression) {
        this.expression = expression;
    }

    public Object evaluate(ParseTree tree, EvalContext ctx) {
        this.evalContext = ctx;
        return visit(tree);
    }

    @Override
    public Object visitMvelStart(Mvel3Parser.MvelStartContext ctx) {
        return visit(ctx.mvelExpression());
    }

    @Override
    public Object visitMvelExpression(Mvel3Parser.MvelExpressionContext ctx) {
        return visit(ctx.expression());
    }

    @Override
    public Object visitPrimaryExpression(Mvel3Parser.PrimaryExpressionContext ctx) {
        return visit(ctx.primary());
    }

    @Override
    public Object visitPrimary(Mvel3Parser.PrimaryContext ctx) {
        if (ctx.literal() != null) {
            return visit(ctx.literal());
        }
        if (ctx.identifier() != null) {
            String name = ctx.identifier().getText();
            if (!evalContext.hasVariable(name)) {
                throw createException("Undefined variable: " + name, ctx);
            }
            return evalContext.getVariable(name);
        }
        if (ctx.LPAREN() != null) {
            return visit(ctx.expression());
        }
        throw createException("Unsupported primary expression: " + ctx.getText(), ctx);
    }

    @Override
    public Object visitLiteral(Mvel3Parser.LiteralContext ctx) {
        if (ctx.NULL_LITERAL() != null) return null;
        if (ctx.BOOL_LITERAL() != null) return Boolean.parseBoolean(ctx.getText());
        if (ctx.STRING_LITERAL() != null) {
            String text = ctx.getText();
            return text.substring(1, text.length() - 1);
        }
        if (ctx.DECIMAL_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                return Long.parseLong(text.substring(0, text.length() - 1));
            }
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                return Long.parseLong(text);
            }
        }
        if (ctx.FLOAT_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("f") || text.endsWith("F")) {
                return Float.parseFloat(text);
            }
            if (text.endsWith("d") || text.endsWith("D")) {
                return Double.parseDouble(text);
            }
            return Double.parseDouble(text);
        }
        if (ctx.HEX_LITERAL() != null) {
            String text = ctx.getText();
            if (text.endsWith("L") || text.endsWith("l")) {
                return Long.parseUnsignedLong(text.substring(2, text.length() - 1), 16);
            }
            return Integer.parseUnsignedInt(text.substring(2), 16);
        }
        if (ctx.CHAR_LITERAL() != null) {
            String text = ctx.getText();
            return text.charAt(1);
        }
        if (ctx.BigDecimalLiteral() != null) {
            String text = ctx.getText();
            return new java.math.BigDecimal(text.substring(0, text.length() - 1));
        }
        if (ctx.BigIntegerLiteral() != null) {
            String text = ctx.getText();
            return new java.math.BigInteger(text.substring(0, text.length() - 1));
        }
        throw createException("Unsupported literal: " + ctx.getText(), ctx);
    }

    protected InterpreterException createException(String message, ParserRuleContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        return new InterpreterException(message, line, column, expression, ctx.getText(), null);
    }

    protected InterpreterException wrapException(Exception e, ParserRuleContext ctx) {
        if (e instanceof InterpreterException ie) return ie;
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        return new InterpreterException(e.getMessage(), line, column, expression, ctx.getText(), e);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=Mvel3InterpreterTest -pl .`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/org/mvel3/interpreter/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: interpreter visitor skeleton with literals and variable access

Unified test harness runs same expressions through compiled and interpreted
paths, asserting identical results.

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

## Batch 2: Arithmetic and unary operators

After this batch: interpreter can evaluate arithmetic expressions with Java
type coercion semantics, matching the compiled path.

### Task 4: Binary arithmetic operators (+, -, *, /, %)

**Files:**
- Modify: `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — add `visitBinaryOperatorExpression`
- Create: `src/main/java/org/mvel3/interpreter/ArithmeticOps.java` — arithmetic type coercion utility
- Modify: `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — add arithmetic tests

**Interfaces:**
- Consumes: `Mvel3InterpreterVisitor` from Task 3
- Produces: `ArithmeticOps.add(Object, Object) → Object`, `.subtract()`, `.multiply()`, `.divide()`, `.modulo()` — static methods with Java-semantics type coercion

- [ ] **Step 1: Write failing arithmetic parity tests**

Add to `Mvel3InterpreterTest`:

```java
// --- Arithmetic ---

@Test
void integerAddition() {
    assertParity("1 + 2");
}

@Test
void integerSubtraction() {
    assertParity("10 - 3");
}

@Test
void integerMultiplication() {
    assertParity("4 * 5");
}

@Test
void integerDivision() {
    assertParity("10 / 3");
}

@Test
void integerModulo() {
    assertParity("10 % 3");
}

@Test
void doubleArithmetic() {
    assertParity("3.14 + 2.0");
}

@Test
void mixedIntDoubleArithmetic() {
    assertParity("10 + 3.5");
}

@Test
void parenthesisedArithmetic() {
    assertParity("(2 + 3) * 4");
}

@Test
void arithmeticWithVariables() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("a", 10);
    vars.put("b", 3);
    assertParity("a + b", vars);
    assertParity("a * b", vars);
    assertParity("a - b", vars);
}

@Test
void complexArithmetic() {
    assertParity("(10 * 5) * 2 / 3");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=Mvel3InterpreterTest#integerAddition -pl .`
Expected: FAIL

- [ ] **Step 3: Implement ArithmeticOps utility**

```java
package org.mvel3.interpreter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;

public class ArithmeticOps {

    public static Object add(Object left, Object right) {
        if (left instanceof String || right instanceof String) {
            return String.valueOf(left) + String.valueOf(right);
        }
        return numericOp(left, right, Op.ADD);
    }

    public static Object subtract(Object left, Object right) {
        return numericOp(left, right, Op.SUBTRACT);
    }

    public static Object multiply(Object left, Object right) {
        return numericOp(left, right, Op.MULTIPLY);
    }

    public static Object divide(Object left, Object right) {
        return numericOp(left, right, Op.DIVIDE);
    }

    public static Object modulo(Object left, Object right) {
        return numericOp(left, right, Op.MODULO);
    }

    public static Object negate(Object val) {
        if (val instanceof Integer i) return -i;
        if (val instanceof Long l) return -l;
        if (val instanceof Double d) return -d;
        if (val instanceof Float f) return -f;
        if (val instanceof BigDecimal bd) return bd.negate();
        if (val instanceof BigInteger bi) return bi.negate();
        throw new ArithmeticException("Cannot negate: " + val);
    }

    private enum Op { ADD, SUBTRACT, MULTIPLY, DIVIDE, MODULO }

    private static Object numericOp(Object left, Object right, Op op) {
        if (!(left instanceof Number l) || !(right instanceof Number r)) {
            throw new ArithmeticException(
                "Cannot perform arithmetic on " + typeName(left) + " and " + typeName(right));
        }
        if (l instanceof BigDecimal || r instanceof BigDecimal) {
            BigDecimal bl = toBigDecimal(l);
            BigDecimal br = toBigDecimal(r);
            return switch (op) {
                case ADD -> bl.add(br);
                case SUBTRACT -> bl.subtract(br);
                case MULTIPLY -> bl.multiply(br);
                case DIVIDE -> bl.divide(br, MathContext.DECIMAL128);
                case MODULO -> bl.remainder(br);
            };
        }
        if (l instanceof Double || r instanceof Double ||
            l instanceof Float || r instanceof Float) {
            double dl = l.doubleValue();
            double dr = r.doubleValue();
            return switch (op) {
                case ADD -> dl + dr;
                case SUBTRACT -> dl - dr;
                case MULTIPLY -> dl * dr;
                case DIVIDE -> dl / dr;
                case MODULO -> dl % dr;
            };
        }
        if (l instanceof Long || r instanceof Long) {
            long ll = l.longValue();
            long lr = r.longValue();
            return switch (op) {
                case ADD -> ll + lr;
                case SUBTRACT -> ll - lr;
                case MULTIPLY -> ll * lr;
                case DIVIDE -> ll / lr;
                case MODULO -> ll % lr;
            };
        }
        // Both are Integer (or smaller)
        int il = l.intValue();
        int ir = r.intValue();
        return switch (op) {
            case ADD -> il + ir;
            case SUBTRACT -> il - ir;
            case MULTIPLY -> il * ir;
            case DIVIDE -> il / ir;
            case MODULO -> il % ir;
        };
    }

    private static BigDecimal toBigDecimal(Number n) {
        if (n instanceof BigDecimal bd) return bd;
        if (n instanceof BigInteger bi) return new BigDecimal(bi);
        if (n instanceof Double || n instanceof Float) return BigDecimal.valueOf(n.doubleValue());
        return BigDecimal.valueOf(n.longValue());
    }

    private static String typeName(Object o) {
        return o == null ? "null" : o.getClass().getSimpleName();
    }
}
```

- [ ] **Step 4: Implement visitBinaryOperatorExpression for arithmetic**

Add to `Mvel3InterpreterVisitor`:

```java
@Override
public Object visitBinaryOperatorExpression(Mvel3Parser.BinaryOperatorExpressionContext ctx) {
    String op = ctx.getChild(1).getText();
    try {
        Object left = visit(ctx.expression(0));
        // Short-circuit for && and ||
        if ("&&".equals(op)) return toBoolean(left) && toBoolean(visit(ctx.expression(1)));
        if ("||".equals(op)) return toBoolean(left) || toBoolean(visit(ctx.expression(1)));

        Object right = visit(ctx.expression(1));
        return switch (op) {
            case "+" -> ArithmeticOps.add(left, right);
            case "-" -> ArithmeticOps.subtract(left, right);
            case "*" -> ArithmeticOps.multiply(left, right);
            case "/" -> ArithmeticOps.divide(left, right);
            case "%" -> ArithmeticOps.modulo(left, right);
            case "==" -> objectEquals(left, right);
            case "!=" -> !objectEquals(left, right);
            case "<" -> compareNumbers(left, right) < 0;
            case ">" -> compareNumbers(left, right) > 0;
            case "<=" -> compareNumbers(left, right) <= 0;
            case ">=" -> compareNumbers(left, right) >= 0;
            default -> throw createException("Unsupported operator: " + op, ctx);
        };
    } catch (InterpreterException e) {
        throw e;
    } catch (Exception e) {
        throw wrapException(e, ctx);
    }
}

private static boolean toBoolean(Object val) {
    if (val instanceof Boolean b) return b;
    if (val == null) return false;
    throw new IllegalArgumentException("Cannot convert to boolean: " + val);
}

private static boolean objectEquals(Object left, Object right) {
    if (left == null) return right == null;
    if (left instanceof Number l && right instanceof Number r) {
        return l.doubleValue() == r.doubleValue();
    }
    return left.equals(right);
}

@SuppressWarnings("unchecked")
private static int compareNumbers(Object left, Object right) {
    if (left instanceof Comparable l && right instanceof Comparable r) {
        if (left instanceof Number nl && right instanceof Number nr) {
            return Double.compare(nl.doubleValue(), nr.doubleValue());
        }
        return l.compareTo(r);
    }
    throw new IllegalArgumentException("Cannot compare " + left + " and " + right);
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=Mvel3InterpreterTest -pl .`
Expected: PASS for all arithmetic tests

- [ ] **Step 6: Commit**

```bash
git add src/main/java/org/mvel3/interpreter/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: arithmetic operators with Java type coercion semantics

Supports +, -, *, /, % with int, long, double, float, BigDecimal promotion.
String concatenation via +. Comparison and logical operators included.

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

### Task 5: Unary operators and ternary

**Files:**
- Modify: `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — add `visitUnaryOperatorExpression`, `visitTernaryExpression`
- Modify: `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — add unary and ternary tests

**Interfaces:**
- Consumes: `ArithmeticOps.negate()` from Task 4, `toBoolean()` from Task 4

- [ ] **Step 1: Write failing unary and ternary tests**

Add to `Mvel3InterpreterTest`:

```java
// --- Unary ---

@Test
void unaryNegation() {
    assertParity("-5");
}

@Test
void unaryNot() {
    assertParity("!true");
    assertParity("!false");
}

@Test
void unaryPlus() {
    assertParity("+5");
}

@Test
void unaryNegationWithVariable() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", 10);
    assertParity("-x", vars);
}

// --- Ternary ---

@Test
void ternaryTrue() {
    assertParity("true ? 1 : 2");
}

@Test
void ternaryFalse() {
    assertParity("false ? 1 : 2");
}

@Test
void ternaryWithExpression() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", 10);
    assertParity("x > 5 ? \"big\" : \"small\"", vars);
}

@Test
void nestedTernary() {
    assertParity("false ? true ? 9 : 5 : 1");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=Mvel3InterpreterTest#unaryNegation -pl .`
Expected: FAIL

- [ ] **Step 3: Implement visitUnaryOperatorExpression and visitTernaryExpression**

Add to `Mvel3InterpreterVisitor`:

```java
@Override
public Object visitUnaryOperatorExpression(Mvel3Parser.UnaryOperatorExpressionContext ctx) {
    String op = ctx.getChild(0).getText();
    Object value = visit(ctx.expression());
    try {
        return switch (op) {
            case "-" -> ArithmeticOps.negate(value);
            case "+" -> value;
            case "!" -> !toBoolean(value);
            case "~" -> {
                if (value instanceof Integer i) yield ~i;
                if (value instanceof Long l) yield ~l;
                throw createException("Cannot bitwise complement: " + value, ctx);
            }
            default -> throw createException("Unsupported unary operator: " + op, ctx);
        };
    } catch (InterpreterException e) {
        throw e;
    } catch (Exception e) {
        throw wrapException(e, ctx);
    }
}

@Override
public Object visitTernaryExpression(Mvel3Parser.TernaryExpressionContext ctx) {
    Object condition = visit(ctx.expression(0));
    if (toBoolean(condition)) {
        return visit(ctx.expression(1));
    } else {
        return visit(ctx.expression(2));
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -Dtest=Mvel3InterpreterTest -pl .`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/org/mvel3/interpreter/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: unary operators and ternary expression

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

## Batch 3: Property access, method calls, and string concatenation

After this batch: interpreter handles the full spike scope — property access through
the resolver chain, method calls via reflection, and string concatenation.

### Task 6: Property access and method calls

**Files:**
- Modify: `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — add `visitMemberReferenceExpression`, `visitMethodCallExpression`
- Create: `src/main/java/org/mvel3/interpreter/MethodInvoker.java` — method resolution and invocation
- Modify: `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — add property and method tests

**Interfaces:**
- Consumes: `PropertyResolver` chain from Task 2, `EvalContext` from Task 1
- Produces: `MethodInvoker.invoke(Object target, String name, Object[] args) → Object`

- [ ] **Step 1: Write failing property access and method call tests**

Add to `Mvel3InterpreterTest`:

```java
// --- Property access ---

@Test
void propertyAccessViaGetter() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    foo.setName("test");
    vars.put("foo", foo);
    assertParity("foo.name", vars);
}

@Test
void deepPropertyAccess() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    vars.put("foo", foo);
    assertParity("foo.bar.name", vars);
}

@Test
void booleanPropertyAccess() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    vars.put("foo", foo);
    assertParity("foo.bar.woof", vars);
}

// --- Method calls ---

@Test
void methodCallOnObject() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    foo.setName("test");
    vars.put("foo", foo);
    assertParity("foo.getName()", vars);
}

@Test
void methodCallWithArg() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    vars.put("foo", foo);
    assertParity("foo.toUC(\"hello\")", vars);
}

@Test
void chainedMethodCalls() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    foo.setName("xxx");
    vars.put("foo", foo);
    Bar bar = new Bar();
    bar.setName("yyy");
    vars.put("bar", bar);
    assertParity("foo.getName() + bar.getName()", vars);
}

// --- String concatenation ---

@Test
void stringConcatenation() {
    assertParity("\"hello\" + \" \" + \"world\"");
}

@Test
void stringConcatWithVariable() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("name", "world");
    assertParity("\"hello \" + name", vars);
}

@Test
void stringConcatWithNumber() {
    assertParity("\"value: \" + 42");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=Mvel3InterpreterTest#propertyAccessViaGetter -pl .`
Expected: FAIL

- [ ] **Step 3: Implement MethodInvoker**

```java
package org.mvel3.interpreter;

import java.lang.reflect.Method;
import java.util.Arrays;

public class MethodInvoker {

    public static Object invoke(Object target, String name, Object[] args) {
        Class<?>[] argTypes = Arrays.stream(args)
                .map(a -> a == null ? Object.class : a.getClass())
                .toArray(Class<?>[]::new);
        Method method = findMethod(target.getClass(), name, argTypes);
        if (method == null) {
            throw new IllegalArgumentException(
                "No method '" + name + "' on " + target.getClass().getName()
                + " with args " + Arrays.toString(argTypes));
        }
        try {
            return method.invoke(target, args);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke " + name + " on " + target.getClass().getName(), e);
        }
    }

    private static Method findMethod(Class<?> clazz, String name, Class<?>[] argTypes) {
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) continue;
            if (m.getParameterCount() != argTypes.length) continue;
            if (isAssignable(m.getParameterTypes(), argTypes)) return m;
        }
        // Retry with widened types (Integer → int, etc.)
        for (Method m : clazz.getMethods()) {
            if (!m.getName().equals(name)) continue;
            if (m.getParameterCount() != argTypes.length) continue;
            if (isLooselyAssignable(m.getParameterTypes(), argTypes)) return m;
        }
        return null;
    }

    private static boolean isAssignable(Class<?>[] params, Class<?>[] args) {
        for (int i = 0; i < params.length; i++) {
            if (!params[i].isAssignableFrom(args[i]) && !isBoxingMatch(params[i], args[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLooselyAssignable(Class<?>[] params, Class<?>[] args) {
        for (int i = 0; i < params.length; i++) {
            Class<?> p = boxType(params[i]);
            Class<?> a = boxType(args[i]);
            if (!p.isAssignableFrom(a) && !(Number.class.isAssignableFrom(p) && Number.class.isAssignableFrom(a))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isBoxingMatch(Class<?> param, Class<?> arg) {
        return boxType(param).isAssignableFrom(boxType(arg));
    }

    private static Class<?> boxType(Class<?> c) {
        if (c == int.class) return Integer.class;
        if (c == long.class) return Long.class;
        if (c == double.class) return Double.class;
        if (c == float.class) return Float.class;
        if (c == boolean.class) return Boolean.class;
        if (c == char.class) return Character.class;
        if (c == byte.class) return Byte.class;
        if (c == short.class) return Short.class;
        return c;
    }
}
```

- [ ] **Step 4: Implement visitMemberReferenceExpression and visitMethodCallExpression**

Add to `Mvel3InterpreterVisitor`:

```java
@Override
public Object visitMemberReferenceExpression(Mvel3Parser.MemberReferenceExpressionContext ctx) {
    Object target = visit(ctx.expression());
    if (target == null) {
        throw createException("Cannot access member on null", ctx);
    }

    // Check if it's a method call: expr.method(args)
    if (ctx.methodCall() != null) {
        String methodName = ctx.methodCall().identifier().getText();
        Object[] args = evaluateArguments(ctx.methodCall().arguments());
        try {
            return MethodInvoker.invoke(target, methodName, args);
        } catch (Exception e) {
            throw wrapException(e, ctx);
        }
    }

    // Property access: expr.identifier
    if (ctx.identifier() != null) {
        String propName = ctx.identifier().getText();
        return resolveProperty(target, propName, ctx);
    }

    throw createException("Unsupported member reference: " + ctx.getText(), ctx);
}

@Override
public Object visitMethodCallExpression(Mvel3Parser.MethodCallExpressionContext ctx) {
    String methodName = ctx.methodCall().identifier().getText();
    Object[] args = evaluateArguments(ctx.methodCall().arguments());

    // Try as a variable that is callable, or a static method on an imported class
    // For the spike, treat as a method on the first arg or a known context method
    throw createException("Standalone method calls not yet supported: " + methodName, ctx);
}

private Object resolveProperty(Object target, String name, ParserRuleContext ctx) {
    for (PropertyResolver resolver : evalContext.getResolvers()) {
        if (resolver.canResolve(target, name)) {
            return resolver.resolve(target, name);
        }
    }
    throw createException(
        "Cannot resolve property '" + name + "' on " + target.getClass().getName(), ctx);
}

private Object[] evaluateArguments(Mvel3Parser.ArgumentsContext argsCtx) {
    if (argsCtx == null || argsCtx.expressionList() == null) {
        return new Object[0];
    }
    return argsCtx.expressionList().expression().stream()
            .map(this::visit)
            .toArray();
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -Dtest=Mvel3InterpreterTest -pl .`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add src/main/java/org/mvel3/interpreter/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: property access and method calls via resolver chain

Property access through MapPropertyResolver → ReflectivePropertyResolver
chain. Method calls via reflection with boxing/unboxing support.

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

## Batch 4: Public API entry point and final parity validation

After this batch: `MVEL.eval()` is available as the public entry point. Full parity
test suite passes for all spike expression types.

### Task 7: MVEL.eval() entry point and comprehensive parity tests

**Files:**
- Modify: `src/main/java/org/mvel3/MVEL.java` — add `eval(String, Map)` static method
- Modify: `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — add comprehensive parity tests and test via `MVEL.eval()`

**Interfaces:**
- Consumes: `Mvel3InterpreterVisitor` from Task 3, `EvalContext` from Task 1
- Produces: `MVEL.eval(String expression, Map<String, Object> vars) → Object` — public API

- [ ] **Step 1: Write failing tests for MVEL.eval() entry point**

Add to `Mvel3InterpreterTest`:

```java
// --- Public API ---

@Test
void mvelEvalSimpleExpression() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", 10);
    vars.put("y", 20);
    Object result = MVEL.eval("x + y", vars);
    assertThat(result).isEqualTo(30);
}

@Test
void mvelEvalPropertyAccess() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    foo.setName("test");
    vars.put("foo", foo);
    Object result = MVEL.eval("foo.name", vars);
    assertThat(result).isEqualTo("test");
}

@Test
void mvelEvalTernary() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", 10);
    Object result = MVEL.eval("x > 5 ? \"big\" : \"small\"", vars);
    assertThat(result).isEqualTo("big");
}

@Test
void mvelEvalStringConcat() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("name", "world");
    Object result = MVEL.eval("\"Hello \" + name", vars);
    assertThat(result).isEqualTo("Hello world");
}

// --- Comprehensive parity ---

@Test
void comparisonOperators() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("a", 10);
    vars.put("b", 20);
    assertParity("a == b", vars);
    assertParity("a != b", vars);
    assertParity("a < b", vars);
    assertParity("a > b", vars);
    assertParity("a <= b", vars);
    assertParity("a >= b", vars);
}

@Test
void logicalOperators() {
    assertParity("true && true");
    assertParity("true && false");
    assertParity("false || true");
    assertParity("false || false");
}

@Test
void logicalShortCircuit() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", null);
    // Should not throw NPE due to short-circuit
    Object result = evalInterpreted("x == null || x.toString() != null", vars);
    assertThat(result).isEqualTo(true);
}

@Test
void complexExpression() {
    Map<String, Object> vars = new HashMap<>();
    Foo foo = new Foo();
    foo.setName("test");
    vars.put("foo", foo);
    vars.put("threshold", 3);
    assertParity("foo.name.length() > threshold ? \"long\" : \"short\"", vars);
}

@Test
void nullComparison() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("x", null);
    assertParity("x == null", vars);
    assertParity("x != null", vars);
}

@Test
void methodCallOnString() {
    Map<String, Object> vars = new HashMap<>();
    vars.put("name", "hello");
    assertParity("name.length()", vars);
    assertParity("name.toUpperCase()", vars);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=Mvel3InterpreterTest#mvelEvalSimpleExpression -pl .`
Expected: FAIL — `MVEL.eval()` does not exist

- [ ] **Step 3: Implement MVEL.eval()**

Add to `MVEL.java`:

```java
public static Object eval(String expression, Map<String, Object> vars) {
    ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expression);
    EvalContext ctx = new EvalContext(vars);
    return new Mvel3InterpreterVisitor(expression).evaluate(tree, ctx);
}
```

Add required imports:
```java
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.interpreter.Mvel3InterpreterVisitor;
```

- [ ] **Step 4: Run all tests to verify they pass**

Run: `mvn test -Dtest=Mvel3InterpreterTest -pl .`
Expected: ALL PASS

- [ ] **Step 5: Run the full project test suite to check for regressions**

Run: `mvn test -pl .`
Expected: No new failures beyond pre-existing errors

- [ ] **Step 6: Commit**

```bash
git add src/main/java/org/mvel3/ src/test/java/org/mvel3/interpreter/
git commit -m "feat: MVEL.eval() public entry point for interpreted execution

Closes the spike scope: literals, variable access, arithmetic, comparison,
logical, unary, ternary, property access, method calls, string concatenation.
All expressions run through unified parity tests against the compiled path.

Refs #481

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

## References

- [docs/specs/feat-interpreter-spike/2026-12-02-interpreter-spike-design.md] — design spec this plan implements
- [src/main/java/org/mvel3/parser/antlr4/Antlr4MvelParser.java:87-117] — parseExpressionAsAntlrAST branch point
- [src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java] — existing transpiling visitor (reference for visit method patterns)
- [src/main/java/org/mvel3/MVEL.java:188-234] — existing executeExpression methods
- [src/main/java/org/mvel3/Evaluator.java] — compiled evaluator interface
- [src/test/java/org/mvel3/MVELCompilerTest.java] — existing test patterns
- [src/test/java/org/mvel3/Foo.java] — test model class
- [src/test/java/org/mvel3/Bar.java] — test model class
- [GitHub #481] — tracking issue
