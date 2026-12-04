---
layout: post
title: "Reclaiming Test Coverage from Compatibility Debt"
date: 2026-12-04
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, testing, grammar, antlr4, compat]
---

# Reclaiming Test Coverage from Compatibility Debt

The MVEL2 test suite was migrated to MVEL3 months ago. Each original test got an adapted counterpart — rewritten in MVEL3 syntax where possible, disabled with a reason where not. The migration left 80 disabled adapted tests and 304 skipped across the full suite. I hadn't looked at it since.

Reviewing it now turned up something better than documentation gaps: a real grammar bug that had been hiding test coverage behind a workaround.

## The `contains` problem

MVEL2 had `contains` as an infix operator: `list contains "foo"`. MVEL3 deliberately dropped that — we aligned with Java, so `.contains()` is the way. But the lexer still defined `CONTAINS` as a keyword token, and the parser's `identifier` rule didn't include it. Result: `list.contains("x")` failed with a parse error. The lexer saw `contains` and produced a `CONTAINS` token instead of `IDENTIFIER`. The parser couldn't match it in method-call position.

The adapted tests had been working around this with `list.indexOf("x") >= 0`. Every test that needed `contains` was rewritten to avoid calling it by name. Same for `matches` — `String.matches("[a-z]+")` was broken too.

![Grammar identifier fix — before and after](images/grammar-identifier-fix.svg)

The fix was straightforward: override the `identifier` rule in `Mvel3Parser.g4` to include `CONTAINS`, `MATCHES`, `SOUNDSLIKE`, `STRSIM`, `FOREACH`, and `IN`. These tokens can now be used as normal Java identifiers — method names, variable names, anything. The infix operator forms remain unsupported, which is intentional.

Three new tests in `MVELCompilerTest` verify `list.contains()`, `String.matches()`, and `contains` inside an if-block all work end to end.

## Porting the backlog

With `contains` and `matches` working as method names, the disabled test backlog opened up. Tests that were marked "not portable" were actually just blocked by the method name bug or by straightforward syntax differences that have clean MVEL3 equivalents:

| MVEL2 syntax | MVEL3 equivalent | Tests re-enabled |
|---|---|---|
| `list contains "x"` | `list.contains("x")` | 7 |
| `str ~= "[a-z]+"` | `str.matches("[a-z]+")` | 14 |
| `x == empty` | `x.isEmpty()` | 8 |
| `foreach (item : 10)` | `for (int item = 0; ...)` | 3 |
| `function f() { ... }; f()` | inline the body | 2 |
| `foo.{name = "x"}` | `with (foo) { name = "x"; }` | 6 |
| `a or b or c` | `a != null ? a : ...` | 1 |
| `'str' # num` | `"" + str + num` | 1 |
| `java.lang.String` (class literal) | `String.class` | 1 |

49 tests re-enabled, plus 14 new test methods added to fill genuine gaps where the original migration had silently dropped methods. The method-level comparison found 16 missing counterparts across 8 files — some were renames, the rest were genuine omissions.

![Compat test coverage before and after](images/compat-test-coverage.svg)

The 42 tests that remain disabled are genuinely not portable. They test MVEL2 features with no Java equivalent: `def`/`function` declarations with closures, `isdef` (runtime variable existence), `soundslike` (phonetic matching), `strsim` (Levenshtein), `this` as root-context reference, `convertable_to`, class aliasing, and the null-safe `?.` operator.

## `testModExpr` — a different kind of disabled

One test was disabled for performance, not compatibility. `testModExpr` compiled 500 separate evaluators to test `$y % 4 == 0 && $y % 100 != 0 || $y % 400 == 0` with different values. Each iteration created a new compiled expression from scratch. Restructured to compile once and evaluate 500 times — runs in under a second.

## Documentation cleanup

The review also caught:
- A wrong `@KnownCompatibility` annotation: `testMath34_Interpreted` was labelled `power-operator-type` but the expression `a+b-c*x/y-z` has no power operator — it's integer division.
- `post-increment-expression` was listed in the annotation javadoc but missing from `Compatibility.md`. MVEL3 transpiles `hour++` as `++hour` in expressions, returning the incremented value instead of the original.
- 11 categories documented in `Compatibility.md` were missing from the `KnownCompatibility.java` value enumeration.

## What surfaced for later

Two issues filed from this work:
- **#505** — Pluggable infix operators. I'd like to bring back `list contains x` as an imported operator, not a grammar keyword. Import it, it activates; don't import it, `contains` is a normal identifier. Type safety comes from the import declaration.
- **#506** — `with (foo.bar)` doesn't work. The grammar's `withStatement` rule accepts only a bare `identifier`, not a dotted expression. The workaround is a local variable, but the grammar should accept any expression.
