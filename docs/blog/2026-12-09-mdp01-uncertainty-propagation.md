---
layout: post
title: "± — Teaching MVEL3 That Measurements Have Doubt"
date: 2026-12-09
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [language-design, units, uncertainty, type-system, mvel3]
series: issue-605-uncertainty-propagation
---

# ± — Teaching MVEL3 That Measurements Have Doubt

Every physical measurement carries uncertainty. A thermometer reading of 20.0°C really means "somewhere around 20.0°C, give or take." Most expression languages ignore this — you get a number, and the error bar lives in a comment or a separate variable that drifts out of sync the moment you do arithmetic.

MVEL3 now tracks uncertainty as part of the type system:

```mvel
var a = 5.2m ± 0.1m;
var b = 3.0m ± 0.2m;
var sum = a + b;         // 8.2m ± 0.224m
sum#value                // → Quantity<Length>(8.2m)
sum#uncertainty          // → Quantity<Length>(0.224m)
```

The `±` operator creates an `UncertainQuantity<D>` — a value that knows its own measurement error and propagates it correctly through every arithmetic operation.

## Why this matters for Drools

The direct motivation is industrial rules. A sensor reading of `pressure > 100bar` where the sensor has ±2bar tolerance isn't a crisp boolean — it's a judgment call at 99bar. Today, rule authors handle this by manually widening thresholds or adding explicit tolerance checks. With `UncertainQuantity`, the measurement carries its uncertainty intrinsically. The comparison uses the central value (deterministic booleans, which Drools needs), but the uncertainty is available for rules that want to reason about confidence.

This also sets up #610 (fuzzy membership) and #611 (imperfect reasoning operators), where uncertainty and vagueness become first-class concepts in the rule language.

## The design — following the Point template

`UncertainQuantity<D>` follows the exact pattern established by `Point<D>` alongside `Quantity<D>`. All three are records with the same field shape — `siValue`, `unit`, `dims` — plus their type-specific fields. Each has its own arithmetic rules, its own overload function in the `OverloadRewriter`, and its own `#` modifiers via a utility class.

![Type hierarchy showing Quantity, Point, and UncertainQuantity as parallel records](images/uncertain-quantity-type-hierarchy.svg)

The interesting design decision was mixed precision. The measured value stays as `BigDecimal` — exact arithmetic matters for financial and engineering calculations. But the uncertainty is stored as `double`. This isn't a shortcut; it's principled. Uncertainty is inherently approximate (quoting more than two significant figures of uncertainty is meaningless), and the propagation formulas involve square roots — floating-point operations regardless of input precision. Using `BigDecimal.sqrt()` would pretend the result is exact when it fundamentally isn't. The same coercion strategy MVEL already uses for BigDecimal/BigInteger: use the right numeric type for the job.

## The ± operator — a new lexer token

I considered `~` as a binary operator, but it's already unary prefix in Java (bitwise NOT). `5.2m ~ 0.1m` would parse as `5.2m` followed by `~(0.1m)` — two separate expressions, not a binary operation. `±` (Unicode U+00B1) is unambiguous and universally understood for this purpose.

The grammar places `±` between additive and shift precedence, so `a + b ± c` parses as `(a + b) ± c`. The visitor lowers `expr₁ ± expr₂` to `UncertainQuantity.of(expr₁, expr₂)` — a factory call that validates matching dimensions and stores everything in SI units.

![Pipeline showing MVEL source through lexer, parser, visitor, and rewriter stages](images/uncertainty-propagation-pipeline.svg)

## Propagation rules

The arithmetic methods implement standard error propagation from measurement science:

- **Addition/subtraction:** quadrature — σ = √(σ₁² + σ₂²). Errors add in quadrature because independent random errors partially cancel.
- **Multiplication/division:** relative quadrature — σ = |result| × √((σ₁/v₁)² + (σ₂/v₂)²). The relative uncertainties combine, then scale to the result.
- **Scalar operations:** linear — σ = |scalar| × σ. Multiplying by a constant scales the error proportionally.

When a plain `Quantity` meets an `UncertainQuantity` in arithmetic, the `OverloadRewriter` promotes it via `UncertainQuantity.exact()` — wrapping with zero uncertainty. This keeps the common case (no uncertainty) on the fast path. Only when `±` appears does the uncertainty machinery activate.

## What's next

`UncertainQuantity` is the third value type in the units system, after `Quantity` and `Point`. The pattern is now well established — adding a fourth type (say, `RangeQuantity` for #606) is mechanical. The more interesting question is what happens when these types interact: an uncertain quantity at the boundary of a range, or a fuzzy membership value derived from an uncertain measurement. That's where #610 and #611 take over.
