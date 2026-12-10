# Work Notes — mvel/mvel#609: type-safe tuples

## 2026-12-10 — Session 1

### Status
Not started. This item was activated when #617 was marked done. No work has been done on tuples.

### What was completed this session
Three currency transpiler follow-ups to #608, all done:
- **#615** — CurrencyOps.convert() return type resolution: added imports for simple names, cached known resolved types in an IdentityHashMap for synthetic AST nodes
- **#616** — Hash-tag disambiguation precedence: verified existing code already enforces currency-first precedence, added regression tests with collision fixtures (PH currency + RateModifiers.ph)
- **#617** — Compile-time cross-currency addition error: added extractCurrencyAlias to OverloadRewriter, throws at transpile time for provably different currencies, passes through for dynamic/unknown sources

### What's next
#609 — type-safe tuples. No investigation has been done yet. Start fresh.

### Context for next session
The OverloadRewriter and MVELToJavaRewriter were modified this session. Key additions:
- `knownResolvedTypes` IdentityHashMap on MVELToJavaRewriter — caches types for programmatically created nodes
- `extractCurrencyAlias()` on OverloadRewriter — extracts concrete currency from expression
- `isCurrencyQuantityType()` on OverloadRewriter — checks if a ResolvedType is Quantity<Currency>
- `leftType` added to OverloadRewriter.Holder

All branches are stacked: issue-615 → issue-616 → issue-617. Done items land at work-end.
