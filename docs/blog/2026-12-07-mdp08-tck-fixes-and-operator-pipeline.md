---
layout: post
title: "TCK Parity Fixes and the Operator Pipeline Proving Ground"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [tck, operators, transpiler, overload-rewriter, infix-operators, soundex, triage]
---

# TCK Parity Fixes and the Operator Pipeline Proving Ground

Four issues today, pushing MVEL3 past the point where the remaining test
gaps are low-hanging fruit. What's left now is genuinely hard — cross-repo
javaparser changes, grammar extensions, fundamental design decisions.

## The TCK skip sweep

Issue #575 started with 14 disabled or skipped tests. I wanted to know which
ones were real bugs versus which were fundamental limitations of the transpile-
to-Java architecture. The answer: half and half.

Seven turned out to be fixable. The interesting ones:

**BigDecimal null comparison** was the most subtle. When one side of `==` is a
map-context variable (typed `Object`) and the other is `BigDecimal`, the
`OverloadRewriter` generates `.compareTo()` — which won't compile because
`compareTo` takes `BigDecimal`, not `Object`. The fix casts the argument when
the types don't match, and wraps equality operators in a null-safe conditional:

```java
(e1 == null || e2 == null ? e1 == e2 : e1.compareTo((BigDecimal) e2) == 0)
```

The cast is conditional — only applied when the right type differs from the
subject type, so the common case (`BigDecimal` vs `BigDecimal`) generates clean
code with no unnecessary casts.

**Post-increment in blocks** was a stale-local-variable problem. `{ int y = x++;
y + x; }` returned 10 instead of 11 because `postIncrementMap` updates the map
but the local `x` stays at 5. The fix inserts `x += 1` after the containing
statement to keep the local in sync. Had to guard against `ReturnStmt` — adding
a sync after a return is unreachable code.

**Nested list literals** were never being recursively rewritten — `[[1,2],[3,4]]`
produced `Arrays.asList([1, 2], [3, 4])` with MVEL syntax inside Java. One
`rewriteNode(element.getValue())` call before constructing the outer list fixed
it. While touching list literals, I wrapped `Arrays.asList()` in
`new ArrayList<>()` so list literals return mutable lists — matching MVEL2 semantics.

The remaining seven need deeper work: generic type erasure in map context, static
method hiding across inner classes, with-block syntax extensions, and a JAR
classloader issue. Filed as #582.

## Proving the operator pipeline

Issue #579 was about validating that the `@InfixOperator` annotation system
works for real operators, not just unit-test stubs. The DrlCatchAllTest had ~19
disabled tests for temporal, `in`, `matches`, and `str[op]` operators. The
question was whether these could be ported to use MVEL3's pluggable operator
imports.

The answer is yes, and it was simpler than I expected. Each operator is a class
with an annotated static method:

```java
@InfixOperator("after")
public class AfterOperator {
    public static boolean after(@Left long left, @Right long right,
                                @Arg Long minDist, @Arg Long maxDist) {
        if (minDist == null) return left > right;
        long distance = left - right;
        return distance >= minDist && distance <= (maxDist != null ? maxDist : Long.MAX_VALUE);
    }
}
```

The MVEL expression `a after(3L, 10L) b` parses via ANTLR into an
`InfixOperatorExpr`, the rewriter looks up `"after"` in the `OperatorRegistry`,
and generates `AfterOperator.after(a, b, 3L, 10L)`. Compile. Run. Done.

![Operator pipeline](images/579-operator-pipeline.svg)

The `str` operator was the most satisfying port. In Drools, `str[startsWith]`
uses bracket syntax where the bracket content is a parameter string dispatched
internally. In MVEL3, the same thing works with the existing `()` args syntax:
`name str("startsWith") "M"`. One operator class, one `switch` on the parameter,
same semantics:

```java
@InfixOperator("str")
public class StrOperator {
    public static boolean str(@Left String left, @Right Object right,
                              @Arg String operation) {
        return switch (operation) {
            case "startsWith" -> left.startsWith((String) right);
            case "endsWith"   -> left.endsWith((String) right);
            case "length"     -> left.length() == ((Number) right).intValue();
            default -> throw new IllegalArgumentException("Unknown: " + operation);
        };
    }
}
```

One thing that needed fixing along the way: the rewriter threw
`IndexOutOfBoundsException` when fewer inline args were provided than the method
declared `@Arg` parameters. The fix bounds the loop and fills missing args with
`null`, letting operators use boxed types with null-checks for optional parameters.

Sixteen end-to-end tests now exercise the full pipeline — basic operators, OR
composition, parameterized operators, negation, list literals as the right
operand. Eight remaining DrlCatchAllTest entries are blocked on time-unit args
(#577) or half-expression grammar extensions.

The operator pipeline is now proven for real-world operators. The next step is
temporal units, which will need the operators to work with `Duration` values
instead of raw longs.

## Operators as importable functions

MVEL2 had `soundslike`, `strsim`, `isdef`, and `convertable_to` as hardcoded
grammar keywords. `"Robert" soundslike "Rupert"` was baked into the parser.
MVEL3 dropped them when aligning with Java syntax — the right call, but it
left 14 tests disabled with no replacement.

The infix syntax comes back later via the pluggable operator pipeline (#505).
But the implementations don't need to wait for that.
`soundslike("Robert", "Rupert")` is a plain static method call. No grammar
changes, no transpiler work, no `@InfixOperator` wiring — just a utility class
with four methods.

![Two paths to MVEL2 operators](images/580-operator-availability.svg)

I ported MVEL2's Soundex implementation — Knuth's algorithm, about 35 lines —
into a package-private `Soundex` class. The similarity function is MVEL2's
positional character comparison, not Levenshtein or Jaro-Winkler. `isdef`
becomes `map.containsKey()` with an explicit context parameter.
`convertableTo` checks `Class.isInstance` plus a widening-primitive lookup
table that follows JLS 5.1.2.

Code review caught a division-by-zero in `strsim` — two empty strings produce
`0f / 0f = NaN` instead of `1.0f`. The kind of bug that never surfaces in test
cases but would propagate silently through threshold comparisons in production.

## Triaging the last 36

The original issue (#581) claimed 45 remaining skipped tests. The actual count
is 36 — previous issues had already fixed more than expected. I went through
every `@Disabled` annotation outside DrlCatchAllTest and Mvel2UnportedTest and
categorized each one.

Seven are mechanical moves — tests for `def` function declarations, single-quote
strings, and class aliasing that genuinely can't port to MVEL3's Java-aligned
syntax. Four are blocked on the pluggable infix operator pipeline (#505). Three
are `with`-block edge cases that need both test code and implementation.

The interesting finding was in the 16 "known limitations." I'd assumed most of
these were deep transpiler problems. Some are — nullsafe access needs
javaparser-mvel fork changes, void-method-as-expression needs return-type
detection, dynamic deop is fundamentally incompatible with static compilation.
But three looked achievable: `String instanceof Integer` could be transpiled to
`false` when types are provably incompatible, the nested-enum-from-jar issue
seemed like a classloader configuration gap, and int-to-BigDecimal coercion
should just need a `BigDecimal.valueOf()` wrapper.

![Triage outcomes](images/581-triage-outcomes.svg)

## How the predictions landed

Two out of three predictions were wrong — but in the best possible way.

`instanceCheckStringNotInteger` doesn't need a transpiler fix at all. The
`@Disabled` annotation claimed "String cannot be instanceof Integer at compile
time," but the map context types `pi` as `Object`, not `String`. `Object
instanceof Integer` is perfectly valid Java. The test passes as-is once you
remove the annotation. Same story with `bigDecimalVariableCoercion` — the
annotation said "int-to-BigDecimal assignment is not valid Java," but `new
BigDecimal(5)` calls a constructor that takes `int`. Valid Java since JDK 1.1.

The lesson: `@Disabled` annotations written at the time of the MVEL2→MVEL3
port assumed the transpiler would generate type-specific code. But the map
context pipeline extracts variables as `Object`, and many of the
"impossible Java" scenarios only exist when types are specific. The annotation
author was reasoning about the wrong generated code.

The nested-enum-from-jar issue, on the other hand, is deeper than I expected.
The transpiler correctly generates `EventRequest.Status.ACTIVE` in its first
pass — but `MVELToJavaRewriter` treats `Status` as a property access and
rewrites it to `EventRequest.getStatus().ACTIVE`. The symbol solver can't see
into the external JAR to know that `Status` is a nested enum. And even if it
could, the in-memory javac has no classpath entry for the JAR's classes. Two
separate systems need wiring, not one. Filed as #594.

The `with`-block edge cases split cleanly. `with2` — variable capture inside
a with body — already works; `executeCoercionTwice` has been testing exactly
this pattern all along, using `$value` from the outer scope. The other two are
genuine grammar limitations: leading-dot syntax (`.aValue` as shorthand for
the target's property) produces a parse error because `.` isn't a valid
statement opener in the ANTLR4 grammar (#595), and `with` as an inline
expression returning the modified target has no Java equivalent without code
restructuring (#596).

All 36 tests are now addressed. Twenty-five remain `@Disabled` with tracking
issues and clear annotations. Every one tells you what blocks it and where
the fix lives.


































































































































































































































































































































































































































































































































































































