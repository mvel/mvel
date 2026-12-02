---
layout: post
title: "Why MVEL3 Needs an Interpreter (And What Three Predecessors Taught Us)"
date: 2026-12-02
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, interpreter, antlr, expression-language, design]
---

# Why MVEL3 Needs an Interpreter (And What Three Predecessors Taught Us)

MVEL3 has always been a compiler. Expression in, Java source out, javac, bytecode, run. That pipeline works well for hot paths — expressions evaluated thousands of times where compilation cost amortises. But CaseHub is moving toward LLM-generated expressions — candidates tested a handful of times, iterated, discarded. The compilation overhead for throwaway expressions is wasted.

I've been thinking about this for a while. The ANTLR parse tree is already there — both the interpreter and the transpiler share it. An interpreter is just a different visitor over the same tree. Instead of producing JavaParser AST nodes, it evaluates directly and returns `Object` values. No javac, no hidden classes, no Metaspace pressure.

![MVEL3 dual execution architecture — interpreter and compiler share the same ANTLR parse tree](images/interpreter-architecture.svg)

But I didn't want to build the naive version. JEXL3 is a pure tree-walking interpreter over a JJTree AST, and it benchmarks at around 67K ops/s. That's slow enough to matter. So before writing a line of code, we dug into the architectures of three interpreters that have been solving this problem for years.

## What MVEL2, JEXL3, and BeanShell got right (and wrong)

**MVEL2's stack executor** walks a linked list of `ASTNode` objects, each self-evaluating via `getReducedValueAccelerated()`. The key performance insight is accessor caching — resolve a property path once via reflection, build a cached accessor chain, and every subsequent evaluation skips resolution entirely. The `DynamicOptimizer` even profiles hot accessors and JIT-compiles them to raw bytecode via ASM. The problem: all of this is tightly coupled to MVEL2's custom parser. The `char[]` source positions, the parser callbacks in constructors — none of it transfers to an ANTLR-based architecture. The patterns transfer; the code doesn't.

**JEXL3** has a cleaner architecture — a proper visitor pattern with pluggable property resolution via `JexlUberspect`. The resolver chain strategy (PROPERTY → MAP → LIST → DUCK → FIELD → CONTAINER) is the right abstraction. But JEXL3 caches only one accessor per AST node (monomorphic inline cache), boxes everything through `Object` with no primitive specialisation, allocates a fresh interpreter instance per evaluation, and uses exceptions for control flow. Each of these is a measurable performance cost.

**BeanShell** got one thing exactly right: stateless AST nodes. Evaluation state (callstack, interpreter) is passed as method parameters, never stored on the node. The same parsed expression can be evaluated concurrently by different threads with no synchronisation. That's the design we adopted.

The synthesis: MVEL2's accessor caching concept (not its implementation), JEXL3's pluggable resolver chain, BeanShell's stateless evaluation model.

## The property resolver — why it's the key abstraction

We built the interpreter as `Mvel3InterpreterVisitor extends Mvel3ParserBaseVisitor<Object>` — a sibling of the existing `Mvel3ToJavaParserVisitor` that shares the same grammar and parser. The property access layer uses a `PropertyResolver` interface with an ordered resolver chain on the `EvalContext`.

![Property resolver chain — pluggable, ordered, shared by both execution modes](images/resolver-chain.svg)

This isn't just an interpreter concern — the compiled path already rewrites maps with accessors, and both modes will share the same abstraction. The immediate motivation: JSON data. If you're working with JSON objects that have typed schemas, the interpreter should let you access properties directly without mapping to Java types first. A `JsonSchemaPropertyResolver` slots into the chain without touching the visitor.

## What the spike covers

The entry point is `MVEL.eval("expression", vars)`. Parse, walk, return. Eight expression types: literals, variable access, arithmetic, comparison, logical, unary, ternary, property access, method calls, and string concatenation.

The test suite is parameterised — every test method runs as two JUnit test cases (`COMPILED` and `INTERPRETED`), asserting identical results:

```java
enum ExecutionMode {
    COMPILED {
        Object eval(String expr, Map<String, Object> vars) {
            return new MVEL().executeExpression(expr, getImports(), vars);
        }
    },
    INTERPRETED {
        Object eval(String expr, Map<String, Object> vars) {
            ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expr);
            return new Mvel3InterpreterVisitor(expr)
                .evaluate(tree, new EvalContext(vars));
        }
    };
}
```

Adding a new execution mode — cached interpreter, JSON schema context — requires only a new enum constant. Every test automatically runs against it.

## Lambdas — finding the walls

What's next is the genuinely hard part. In the compiled path, `(x) -> x + 1` becomes a real Java lambda via javac. The interpreter needs to emulate this — an `InterpretedLambda` holding the body parse tree and captured scope, with a `java.lang.reflect.Proxy` implementing the target functional interface when the lambda is passed to a Java method.

I initially assumed generics would be a wall — the interpreter can't infer generic type parameters the way javac can. But that's wrong. The interpreter works with runtime values, and type erasure means generics are already gone by the time the proxy's `apply(Object)` is called. The concrete `String` knows it's a `String`. No inference needed.

The boundaries may be further out than I expected. The next session goes straight at lambdas to find where they actually are.
