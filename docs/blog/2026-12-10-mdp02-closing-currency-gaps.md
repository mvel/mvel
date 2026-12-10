---
layout: post
title: "Closing the Currency Gaps"
date: 2026-12-10
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, units, currency, transpiler, type-system]
---

# Closing the Currency Gaps

The [previous entry](2026-12-10-mdp01-currency-exchange-rates.md) ended with three follow-up issues filed against the currency transpilation pipeline. All three are about the same thing: moving error detection from runtime to compile time.

## The type resolution hole

The most interesting fix was #615. When the hash-tag rewriter transforms `50eur#usd` into `CurrencyOps.convert(eur("50"), USD.INSTANCE, fx)`, it creates a `MethodCallExpr` node programmatically — it isn't parsed from source. JavaParser's type solver works by walking the AST back to the compilation unit, finding imports, and resolving classes. But a programmatically created node doesn't carry that provenance. `calculateResolvedType()` throws, the exception is caught by a broad `UnsolvedSymbolException` handler wrapping the entire `rewriteNode` method, and the binary expression's right-hand type stays null. No type means no overload detection. The `+` operator passes through as literal Java `+`, which won't compile.

The obvious fix was switching from fully-qualified `NameExpr("org.mvel3.units.currency.CurrencyOps")` to a simple name with an import. That lets the type solver find the class. But it wasn't sufficient — the programmatically created `MethodCallExpr` still fails to resolve through JavaParser's normal resolution chain.

The fix that worked: an `IdentityHashMap<Expression, ResolvedType>` on the rewriter that caches known types for synthetic nodes. The hash-tag rewriter already knows the return type — it checked `calculateResolvedType()` on the inner expression to determine this was a currency exchange. That resolved type is `Quantity<Currency>`, which is also the return type of `CurrencyOps.convert()`. Cache it, and when `processBinaryExpr` tries to set the right-hand type, it finds the cached value and skips the resolution call entirely.

This pattern generalises. Any rewriter phase that creates synthetic AST nodes and needs downstream phases to know their types can use the same map. The IdentityHashMap is the right choice — we're keying on the exact object instance, not structural equality between AST nodes.

## Compile-time currency mismatch

The #617 fix is more satisfying from a user perspective. `100usd + 50eur` now fails at transpile time with a message telling you to use `#` for explicit conversion. The detection is pragmatic — it extracts the currency alias from the operand expression (the method name for a literal like `usd("100")`, the target unit for a `CurrencyOps.convert()` call) and compares. If both sides have known, different aliases, it's an error. If either side is a variable or expression whose currency can't be determined statically, it passes through to the runtime `validateAdd()` guard.

![Currency safety: three layers of protection](images/615-617-currency-safety-layers.svg)

The three layers stack cleanly. Layer 1 catches what the transpiler can prove. Layer 2 ensures the overload rewriter can see through synthetic nodes. Layer 3 handles everything dynamic. No single layer needs to be complete.

## The precedence non-issue

#616 turned out to be a verification exercise. The concern was that if a tag name like `ph` matched both a currency alias and a rate modifier, the wrong interpretation might win depending on method resolution order. Looking at the actual code, the existing loop exhaustively checks all methods with the tag name and sets `isCurrencyExchange` if any returns `Quantity<Currency>`. Order doesn't matter. I added regression tests for the collision scenario and moved on. Sometimes the best outcome is confirming the design was already right.
