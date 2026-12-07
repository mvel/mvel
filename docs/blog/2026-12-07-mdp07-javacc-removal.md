---
title: "Pulling out the JavaCC parser — 10,000 lines lighter"
date: 2026-12-07
author: mdp
entry_type: note
subtype: diary
series: issue-576-triage-mvelparsertest
projects:
  - mvel/mvel
refs:
  - "#576"
---

MVEL3 inherited its parser from a JavaParser fork that used JavaCC to generate
the lexer and parser. We replaced it with ANTLR4 months ago, but the JavaCC
infrastructure stayed around — the grammar, the generated parser, the support
classes, and the `MvelParser.Factory.USE_ANTLR` toggle that every test dutifully
set to `true`. Dead code that compiled, ran nothing, and obscured the actual
parsing path.

The trigger was #576: MvelParserTest had 98 disabled tests sitting on the
deprecated `DrlxParser`. Some tested features that ANTLR4 already covers.
Some tested DRL-only bindings (`$toy : expr`) that MVEL3 will never support.
And some — temporal operators, OOPath, HalfBinaryExpr, modify/with blocks —
document features we plan to build but haven't yet.

I triaged the 98 into three buckets: delete the ~45 that are covered or
irrelevant, port the ~53 that document future features into a new
`DrlCatchAllTest` as `@Disabled("future: <feature>")` reference tests, and
delete the entire JavaCC infrastructure underneath.

The deletions: `DrlxParser`, `JavaParserMvelParser`, `StaticMvelParser`,
`ParseStart`, `TokenTypes`, `JavaTokenHelper`, the `mvel.jj` grammar (6,520
lines on its own), all five javacc-support classes, and the
`ph-javacc-maven-plugin` execution from the POM. Three utility classes —
`Provider`, `StringProvider`, `StreamProvider` — had to move from generated
sources into actual source because `Antlr4MvelParser` uses them through
`Providers.java`.

`MvelParser.Factory` collapsed from a toggle with two branches to a one-liner
returning `Antlr4MvelParser`. Thirty-one test files had their `USE_ANTLR = true`
line removed.

Net: 54 files changed, 10,430 lines deleted, 508 added.

## The arithmetic bug hiding underneath

With the test suite clean, the remaining failures became visible: nine
`ArithmeticTest` cases that had been failing all along, masked by the volume
of disabled tests. All the same root cause.

The expression `1 / (var1 + var1) * var1` where `var1 = 1d` should produce
`0.5`. It produced `0`. The transpiler was generating:

```java
return 1 / ((Number) (var1 + var1)).intValue() * ((Number) var1).intValue();
```

The `CoerceRewriter` registers narrowing coercions — `Double` to `INT` via
`((Number) e).intValue()` — for cases where a boxed number needs to fit a
narrower target. The `MVELToJavaRewriter.rewrite()` method tries coercing
right-to-left first. For `1 / (var1 + var1)`, left is `int`, right is
`Double`, so it eagerly coerced `Double` down to `int`. Integer division:
`1 / 2 = 0`.

The fix: for arithmetic operators (`+`, `-`, `*`, `/`, `%`) where both sides
are standard numeric types (primitives or their boxes — not BigDecimal), skip
coercion entirely. Java handles numeric promotion automatically. `int / Double`
auto-unboxes the `Double` and promotes the `int` to `double`. The transpiler
was actively making it worse.

The DrlCatchAllTest is a living backlog. Each `@Disabled` test is a spec for
a future feature — temporal operators feed into #577, OOPath into #545,
and the pluggable operator design will eventually make `in`, `matches`, and
`str[startsWith]` work through imports rather than grammar extensions.
