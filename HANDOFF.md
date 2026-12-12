# HANDOFF — mvel

## Last Session

Completed #644 (tuple type disambiguation) and #610 (fuzzy membership values). 3256 tests green, 0 regressions.

### What Was Built

**#644 — ANTLR4 tuple type disambiguation**
- Reordered `mvelStart` alternatives so `blockStatement+ EOF` precedes `mvelExpression SEMI? EOF`
- Set `PredictionMode.LL` in `parseExpressionAsAntlrAST`
- Both changes needed: reordering alone fails under SLL, LL alone fails due to InfixOperatorExpression ambiguity

**#610 — Fuzzy membership values as first-class type**
- `FuzzyValue` record in `org.mvel3.imperfect` with min/max/complement algebra
- `MembershipFunction` interface + `AbstractMembershipFunction` + 4 shapes
- `FuzzySetProvider` + `FuzzyOps.evaluate()` for membership evaluation
- Operator dispatch: `OverloadRewriter` for `&&`/`||`/comparisons, `MVELToJavaRewriter` for `!`
- `TranspilerContext.getFuzzySetProviderVar()` + `MVELTranspiler` pre-registers providers for MAP binding
- `visitHashTagExpression` in interpreter with full dispatch (static imports → fuzzy → error)
- `&&`/`||`/`!` in interpreter with FuzzyValue dispatch preserving boolean short-circuit
- `EvalContext` auto-discovers FuzzySetProvider from variables map
- TCK tests: 14 scenarios × 2 modes, climate control theme

### Design Decisions Surfaced

- **D9:** `#` modifier is coercion ("view through a lens") — `85#fahrenheit`, `50eur#usd`, `temperature#hot` are all the same concept
- **D10:** Dual syntax — `temperature#climate.hot` and `climate.hot(temperature)` coexist
- **D11:** Fuzzy sets should be qualified (`climate.hot`), not bare (`hot`)
- **D12:** `#` should support parameters: `temperature#climate.hot(0.7)`
- **Chained #:** `temperature#hot#degree()` already parses via InlineCastExpression grammar

### Issues Filed (10)

- #645 — object array collection methods
- #646 — infer tuple signature key from expression types
- #647 — upgrade TCK to themed tutorials
- #648 — epic: fuzzy and imperfect reasoning (parent for all below)
- #649 — defuzzification methods
- #650 — fuzzy rule aggregation
- #651 — weighted fuzzy operators
- #652 — runtime fuzzy set learning
- #653 — fuzzy value serialization for human + LLM
- #654 — grammar: qualified and parameterized # modifier

### Queue Reordered

Tier 1 (unblocks others): #654 → #639 → #636
Tier 2 (builds on tier 1): #611 → #653 → #634 → #635 → #637 → #638
Tier 3 (independent): #633 → #642 → #645 → #646 → #647 → #649-652

### What's Next

**#654 — qualified and parameterized # modifier** (active, S/Med). Grammar change to support `expression HASH qualifiedName ('(' expressionList? ')')`. Must land before #611 since all imperfect formalisms use qualified hash syntax.
