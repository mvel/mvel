## D1: Type representation

**Choice:** `MassFunction<T extends Enum<T>>` with `EnumSet<T>` for hypothesis subsets
**Alternatives:**
- Parallel arrays `(double[] masses, String[] hypotheses)` — simpler but no type safety, no subset representation
- Untyped `Map<Set<String>, Double>` — flexible but loses compile-time hypothesis checking
**Rationale:** Enum generics give compile-time type safety, natural `|` operator lowering to `EnumSet.of()`, and alignment with how the other imperfect types work. The frame of discernment is the enum's values.
**Trade-offs:** Hypotheses must be declared as Java enums — no dynamic hypothesis creation at runtime
**Sources:** Issue #611 comment (Dempster-Shafer syntax design), existing `Belief`/`Probability` records in `org.mvel3.imperfect`
**Exploration:** quick
**Status:** captured

## D2: Relationship to Belief

**Choice:** Separate types with Shadow-based bridges — Belief for binary, MassFunction for multi-hypothesis
**Alternatives:**
- MassFunction subsumes Belief (Belief deprecated) — unified but adds enum machinery overhead for the overwhelmingly common binary case
- No bridge at all — simpler but loses interop in mixed reasoning chains
**Rationale:** Belief is simpler for binary propositions, already wired into SubjectiveOpinion, BeliefCombine, BeliefDiscount, Shadow infrastructure, and OperatorRegistry. Binary case dominates in Drools rule engines.
**Trade-offs:** Two types to maintain for overlapping DS theory; users must choose the right one
**Sources:** Existing `Belief.java`, `SubjectiveOpinion.java`, `ShadowSchemaTest.java` (BeliefMass as @ShadowDimension)
**Exploration:** quick
**Status:** captured

## D3: Construction API

**Choice:** `evidence()` static factory taking `Map<EnumSet<T>, Double>`, MVEL syntax: `evidence([FLU: 0.6, COLD|ALLERGY: 0.3])`
**Alternatives:**
- `#` tag pattern like `0.6#probability` — doesn't map to multi-entry structures
- Builder pattern `MassFunction.builder().assign(FLU, 0.6).assign(COLD, ALLERGY, 0.3).build()` — verbose, less declarative
- Bracket-free `evidence(FLU: 0.6, ...)` — requires grammar changes for colon syntax in method arguments
**Rationale:** Map literal syntax `[k: v]` already exists in MVEL grammar. Rewriter lowers bare enum keys to `EnumSet.of()` and `|` between enums to `EnumSet.of(a, b)`. Zero grammar changes needed.
**Trade-offs:** Square brackets required around the map literal (minor syntactic overhead)
**Sources:** Mvel3Parser.g4 `mapEntry : expression ':' expression`, JavaParser.g4 bitwise-OR rule
**Exploration:** deep-analysis
**Status:** captured

## D4: Operator integration

**Choice:** `+` for Dempster's combination (via OverloadRewriter), `discount` infix operator, `#belief(H)`/`#plausibility(H)` via hash-tag static methods
**Alternatives:**
- `combine` keyword instead of `+` — more explicit but inconsistent with #611 design where `+` means "combine evidence"
- `and`/`or` operators — semantically wrong for DS combination (DS combination ≠ logical AND/OR)
**Rationale:** `+` follows the same pattern as `Quantity + Quantity → add()` — the type determines what `+` means. `#belief`/`#plausibility` follow existing `#` modifier pattern. `discount` carries over from BeliefDiscount.
**Trade-offs:** `+` is overloaded with another meaning; users must understand DS combination is not arithmetic addition
**Sources:** Issue #611 comment (combination syntax), `BeliefCombine.java`, `BeliefDiscount.java`
**Exploration:** quick
**Status:** captured

## D5: Shadow integration

**Choice:** `@ShadowDimension("ds")` annotation on MassFunction, available as a dimension in `@Imperfect(dimensions = {MassFunction.class})`
**Alternatives:**
- Standalone type with no Shadow integration — simpler but disconnected from the imperfect reasoning infrastructure
- Built-in dimension like `certainty` flag — less flexible, conflates binary and multi-hypothesis
**Rationale:** Shadow dimension system is how custom imperfect types integrate. Existing test in ShadowSchemaTest already demonstrates the pattern with a placeholder BeliefMass class.
**Trade-offs:** None significant — this is the designed extension point
**Sources:** `ShadowSchemaTest.java` lines 171-188, `ShadowDimension.java`, `ShadowSchema.java`
**Exploration:** quick
**Status:** captured
