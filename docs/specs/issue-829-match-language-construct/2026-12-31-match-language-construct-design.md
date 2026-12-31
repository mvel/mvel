# match() as First-Class MVEL Language Construct — Design Spec

**Issue:** mvel/mvel#829
**Branch:** issue-829-match-language-construct
**Date:** 2026-12-31
**Scale:** L | **Complexity:** High

## Problem

The event-matcher engine works as a Java library API (`EventMatcher.create()`, `addRule()`,
`match()`). The structural pattern syntax (`{ source: "aws.ec2", detail.state: "running" }`)
is parsed by a hand-written `PatternParser` in mvel3-core, completely separate from the ANTLR
grammar.

The original design (#809) described `match()` as a first-class MVEL language construct, but
it was never implemented at the language level. You cannot write `match()` in an `.mvel` file,
the REPL, or any MVEL expression context.

## Solution

Add `match(event) { structural-pattern }` as a first-class expression in the MVEL language.
It evaluates to `boolean` — does the event match the structural pattern?

```mvel
match(event) {
  { source: "aws.ec2",
    detail: {
      state: "running" | "initializing",
      cpuUtilization: value > 90.0
    }
  } where detail.cpuUtilization + detail.memoryUtilization > 160
}
```

## Syntax

### Grammar form

```
matchExpression
    : MATCH '(' expression ')' '{' structuralPattern '}'
    ;

structuralPattern
    : '{' fieldPredicateList? '}' (WHERE expression)?
    ;

fieldPredicateList
    : fieldPredicate (',' fieldPredicate)*  ','?
    ;

fieldPredicate
    : identifier ':' fieldPredicateValue
    | identifier ':' '{' fieldPredicateList? '}'
    ;

fieldPredicateValue
    : stringLiteral ('|' stringLiteral)*
    | PREFIX '(' stringLiteral ')'
    | MATCHES '(' stringLiteral ')'
    | expression
    ;
```

### Predicate types

| Predicate form | Example | PredicateType |
|----------------|---------|---------------|
| String literal | `"aws.ec2"` | EXACT |
| `\|` alternation | `"running" \| "stopped"` | EXACT_OR |
| `prefix()` | `prefix("aws.")` | PREFIX |
| `matches()` | `matches("^[0-9]+$")` | REGEX |
| Expression | `value > 90.0` | EXPRESSION |

### Nested patterns

Field values can be nested structural patterns for hierarchical matching:

```mvel
match(event) {
  { detail: {
      state: "running",
      instance: { type: prefix("m5.") }
    }
  }
}
```

Nesting flattens to dotted field paths internally: `detail.state`, `detail.instance.type`.

### Where clause

The `where` keyword introduces a cross-field guard — a full MVEL expression evaluated
over the original (unflattened) event after all field predicates pass:

```mvel
match(event) {
  { patient.heartRate: value > 120,
    patient.bloodPressureSystolic: value > 180
  } where patient.heartRate + patient.bloodPressureSystolic > 310
}
```

### Expression context

`matchExpression` is an alternative in the `expression` rule (like `switchExpression`),
so it can appear anywhere an expression is valid:

```mvel
// In an if condition
if (match(event) { { source: "aws.ec2" } }) { ... }

// In a variable assignment
boolean isEc2 = match(event) { { source: "aws.ec2" } };

// In a lambda
events.filter(e -> match(e) { { status: "critical" } })
```

## Architecture

### Module boundary

The grammar and visitors live in `mvel3-core`. The matching engine (trie, alpha network,
`MatchingMachine`) lives in `mvel3-event-matcher`. The dependency arrow goes
event-matcher -> core (not the reverse).

```
mvel3-core                              mvel3-event-matcher
  Mvel3Lexer.g4    (MATCH token)          MatchExpressionSupport  (new)
  Mvel3Parser.g4   (matchExpression)        uses EventMatcher internally
  Mvel3ToJavaParserVisitor                  ConcurrentHashMap cache
    -> generates MethodCallExpr               by pattern string
       referencing MatchExpressionSupport
  Mvel3InterpreterVisitor
    -> direct predicate evaluation
       using StructuralPattern model
  org.mvel3.pattern.*  (existing model)
```

No compile-time dependency from core to event-matcher. The transpiler generates a string
reference to `MatchExpressionSupport`; event-matcher must be on the runtime classpath for
compiled mode.

### Compiled mode (transpiler)

The `MatchExpressionConverter` visits the `MatchExpression` parse tree node:

1. Walk the `structuralPattern` subtree
2. Reconstruct the pattern as a string (field names, predicate values, where clause)
3. Visit the event argument expression
4. Generate a JavaParser `MethodCallExpr`:
   ```java
   org.mvel3.eventmatcher.MatchExpressionSupport.matches(event, "{ source: \"aws.ec2\" }")
   ```

The generated code is a single static method call. No fields, no initialization blocks.

### MatchExpressionSupport (new class in mvel3-event-matcher)

```java
package org.mvel3.eventmatcher;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MatchExpressionSupport {

    private static final ConcurrentHashMap<String, EventMatcher<String>> cache =
        new ConcurrentHashMap<>();

    public static boolean matches(Object event, String pattern) {
        EventMatcher<String> matcher = cache.computeIfAbsent(pattern, p -> {
            EventMatcher<String> m = EventMatcher.create();
            m.addRule("_", p);
            return m;
        });
        return !matcher.match(toMap(event)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Object event) {
        if (event instanceof Map) {
            return (Map<String, Object>) event;
        }
        throw new IllegalArgumentException(
            "match() event must be a Map<String, Object>, got: " + event.getClass().getName());
    }
}
```

Internal caching ensures same pattern compiled once. Full optimised path (trie + alpha network)
for repeated evaluations.

### Interpreted mode (interpreter)

`Mvel3InterpreterVisitor` handles `matchExpression` directly in core:

1. Evaluate the event argument expression to get the event object
2. Walk the `structuralPattern` subtree to build a `StructuralPattern`
3. Flatten the event to field-path -> value pairs
4. Evaluate each `FieldPredicate` against the flattened values:
   - EXACT: string equality
   - EXACT_OR: string membership
   - PREFIX: `startsWith()`
   - REGEX: compiled `Pattern.matches()`
   - EXPRESSION: evaluate as MVEL expression with `value` bound to the field value
5. If all field predicates pass and a where guard exists, evaluate the where expression
   against the original event map
6. Return `true` if everything passes, `false` otherwise

No dependency on `mvel3-event-matcher`. The pattern model (`StructuralPattern`,
`FieldPredicate`, `PredicateType`, `WhereGuard`) is already in core.

The interpreter can cache the `StructuralPattern` built from the AST — the parse tree
is immutable, so the pattern object is reusable across invocations.

### PatternParser — unchanged

`PatternParser` remains for the string-based library API (`EventMatcher.addRule(string)`).
Two parse paths produce the same `StructuralPattern` model:

```
MVEL source -> ANTLR grammar -> AST -> visitor builds StructuralPattern
                                                       |
Pattern string -> PatternParser ---------------------->|
                                                       v
                                              StructuralPattern
```

Both must produce identical `StructuralPattern` instances for identical input. TCK tests
verify this by testing both modes against the same scenarios.

## Grammar Details

### Lexer additions (Mvel3Lexer.g4)

```antlr
MATCH : 'match';
WHERE : 'where';
PREFIX_KW : 'prefix';
```

`MATCHES` already exists. `WHERE` needs to be added (currently the `where` keyword is
only handled by `PatternParser`, not the ANTLR grammar).

`prefix` needs a keyword token to disambiguate `prefix("aws.")` as a pattern predicate
from a method call named `prefix`. Inside a `fieldPredicateValue` context, `PREFIX_KW '('`
is unambiguous.

### Parser additions (Mvel3Parser.g4)

```antlr
// Add to expression alternatives (alongside switchExpression)
| matchExpression                                           #MatchExpressionAlt

// New rules
matchExpression
    : MATCH '(' expression ')' '{' structuralPattern '}'
    ;

structuralPattern
    : '{' fieldPredicateList? '}' (WHERE expression)?
    ;

fieldPredicateList
    : fieldPredicate (',' fieldPredicate)* ','?
    ;

fieldPredicate
    : identifier ':' fieldPredicateValue        // leaf: field with value predicate
    | identifier ':' '{' fieldPredicateList? '}' // nested: field with sub-pattern
    ;

fieldPredicateValue
    : STRING_LITERAL ('|' STRING_LITERAL)*      // exact or alternation
    | PREFIX_KW '(' STRING_LITERAL ')'          // prefix match
    | MATCHES '(' STRING_LITERAL ')'            // regex match
    | expression                                // arbitrary expression predicate
    ;
```

### Ambiguity notes

- `match` as a keyword: `match` is not a Java keyword, but could collide with user
  identifiers named `match`. The parser disambiguates via lookahead: `MATCH '('` followed
  by an expression `)' '{'` with a structural pattern body is unambiguously a match
  expression. A method call `match(x)` has no trailing `{` with structural pattern syntax.

- `prefix` inside patterns: `PREFIX_KW '(' STRING_LITERAL ')'` is unambiguous within
  `fieldPredicateValue` because the alternatives are ordered: string literal/alternation
  first, then prefix, then matches, then general expression.

- Trailing comma: `fieldPredicateList` allows an optional trailing comma for
  multi-line readability.

## Visitor Details

### Mvel3ToJavaParserVisitor — MatchExpressionConverter

New converter class `MatchExpressionConverter` in
`org.mvel3.parser.antlr4.mveltojavaparser.expressions`:

1. Visit `matchExpression` context
2. Visit the event `expression` child to get a JavaParser `Expression`
3. Walk `structuralPattern` to reconstruct the pattern string:
   - Iterate `fieldPredicate` nodes
   - For each: emit `fieldName: predicateValue`
   - For nested patterns: emit `fieldName: { ... }`
   - For where clause: emit `where expression-text`
4. Produce a `MethodCallExpr`:
   ```java
   new MethodCallExpr(
       new NameExpr("org.mvel3.eventmatcher.MatchExpressionSupport"),
       "matches",
       new NodeList<>(eventExpr, new StringLiteralExpr(patternString))
   )
   ```

### Mvel3InterpreterVisitor

New `visitMatchExpressionAlt` method:

1. Evaluate event expression: `Object event = visit(ctx.matchExpression().expression())`
2. Build StructuralPattern from `ctx.matchExpression().structuralPattern()`
3. Flatten event to `Map<String, Object>`
4. Evaluate predicates (see Interpreted mode above)
5. Return `Boolean.TRUE` or `Boolean.FALSE`

Pattern building and event flattening logic goes in a new `StructuralPatternEvaluator`
utility class in `org.mvel3.pattern` (core module), reusable by both the interpreter
and future consumers.

## New Classes

| Class | Module | Purpose |
|-------|--------|---------|
| `MatchExpressionConverter` | mvel3-core | Visitor converter for transpiler |
| `MatchExpressionSupport` | mvel3-event-matcher | Static `matches()` with caching |
| `StructuralPatternEvaluator` | mvel3-core | Direct pattern evaluation for interpreter |

## Testing

### TCK test class

New `MatchExpressionTCKTest` in mvel3-core (not event-matcher) — tests the MVEL language
construct through the standard `MVEL.map().expression(...).build().eval(...)` API in both
compiled and interpreted modes.

### Themed scenarios

Each scenario demonstrates a predicate type or combination:

| Theme | Demonstrates |
|-------|-------------|
| Cloud event routing | Exact match, prefix, nested patterns |
| IoT sensor alerts | Expression predicates (`value > 85.0`), numeric thresholds |
| E-commerce order classification | `\|` alternation, nested patterns |
| Security audit | `\|` alternation, `matches()` regex |
| Healthcare monitoring | `where` cross-field guard, combined thresholds |

### Test structure

```java
@ParameterizedTest
@EnumSource(Mode.class)
void cloudRouting_ec2StateChange(Mode mode) {
    var result = eval(mode, """
        match(event) {
          { source: "aws.ec2", detail: { state: "running" } }
        }
        """,
        Map.of("event", Map.of("source", "aws.ec2",
                                "detail", Map.of("state", "running"))));
    assertThat(result).isEqualTo(true);
}
```

Where `Mode.COMPILED` and `Mode.INTERPRETED` run through the transpiler and interpreter
respectively.

### Parity enforcement

Every test runs in both modes. A test that passes in one mode and fails in the other is
a bug — the two evaluation paths must produce identical results for all inputs.

## Scope

**In scope:**
- `MATCH` and `WHERE` tokens in `Mvel3Lexer.g4`
- `matchExpression`, `structuralPattern`, `fieldPredicate`, `fieldPredicateValue` rules in `Mvel3Parser.g4`
- `MatchExpressionConverter` for transpiler
- `visitMatchExpressionAlt` in interpreter
- `MatchExpressionSupport` in event-matcher
- `StructuralPatternEvaluator` in core
- TCK tests with themed scenarios, both modes

**Out of scope:**
- Multi-arm match (switch-style `match(event) { pattern1 -> result1, ... }`)
- OOPath in patterns (recursive descent `..field`, collection filtering `./[pred]`)
- POJO events (only `Map<String, Object>` for now)
- Pattern composition (named patterns, `&`/`|` operators)
- `cidr()` predicate
- `exists` / `anything-but` semantics

## References

- mvel/mvel#809 — original event-matcher design
- `docs/specs/event-ruler/2026-12-31-event-matching-engine-design.md` — engine design spec
- `Mvel3Parser.g4` — current grammar
- `Mvel3Lexer.g4` — current lexer
- `PatternParser.java` — existing hand-written pattern parser
- `EventMatcher.java` — existing library API
- `MatchingMachine.java` — trie + alpha network engine
- `Mvel3ToJavaParserVisitor.java` — transpiler visitor
- `Mvel3InterpreterVisitor.java` — interpreter visitor
- mvel/mvel-lsp#44 — LSP syntax highlighting (blocked by this)
- mvel/mvel-lsp#45 — LSP completion (blocked by this)
- mvel/mvel#830 — Runner/REPL integration (blocked by this)
