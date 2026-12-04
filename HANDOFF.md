# HANDOFF — mvel

## Last Session

Completed #471 — Review migrated tests and Compatibility.md. Branch: `issue-471-review-migrated-tests`.

**What was done:**

1. **Grammar fix for reserved method names** — Override the `identifier` rule in `Mvel3Parser.g4` to include `CONTAINS`, `MATCHES`, `SOUNDSLIKE`, `STRSIM`, `FOREACH`, and `IN`. Previously `list.contains("x")` and `String.matches("[a-z]+")` failed because the lexer produced keyword tokens that the parser couldn't match in method-call position.

2. **49 disabled adapted tests re-enabled** — Rewrote MVEL2-only syntax to MVEL3/Java equivalents:
   - `contains` infix → `.contains()` method call (7 tests)
   - `~=` regex operator → `.matches()` (14 tests)
   - `empty` keyword → `.isEmpty()` (8 tests)
   - `foreach` → `for` (3 tests)
   - `function` declarations → inlined code (2 tests)
   - `foo.{...}` inline-with → `with (foo) { ... }` block (6 tests)
   - Other syntax rewrites: chor, hash concat, class literals (9 tests)

3. **14 new test methods added** — Filled gaps where the original migration silently dropped methods. 3 new `MVELCompilerTest` tests for `contains`/`matches` verification, 11 missing adapted test counterparts.

4. **Documentation fixes** — Wrong annotation corrected (`power-operator-type` → `integer-division`), missing `post-increment-expression` Compatibility.md entry added, 11 categories added to KnownCompatibility javadoc.

5. **Issues filed** — #505 (pluggable infix operators), #506 (with statement dotted expressions).

**Test counts:** 2280 total, 0 failures, 0 errors, 266 skipped (was 2266/304).

**Remaining 42 disabled adapted tests** are genuinely not portable: function declarations with closures (11), isdef (7), soundslike/strsim (6), with-block features (3), static-input-type (2), and various single-instance issues.

## What's Next in Queue

After #471 lands: #505 (pluggable infix operators) and #506 (with statement dotted expressions).

## Things to Watch Out For

**`with (foo.bar)` doesn't work.** The grammar's `withStatement` rule accepts only a bare `identifier`, not dotted expressions. Workaround: `var fooBar = foo.bar; with (fooBar) { ... }`. Tracked as #506.

**Pluggable operators design direction.** The user wants imported infix operators (e.g. `contains`) that activate on import — not grammar keywords. This keeps `contains` as a normal identifier by default and avoids ambiguity. Tracked as #505.

## Key Files

Grammar:
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — overridden `identifier` rule (line 208)
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Lexer.g4` — MVEL keyword token definitions

Compat test infrastructure:
- `src/test/java/org/mvel3/compat/mvel2/Compatibility.md` — behavioral differences documentation
- `src/test/java/org/mvel3/compat/mvel2/KnownCompatibility.java` — annotation for known differences
- `src/test/java/org/mvel3/compat/mvel2/Mvel3TestSupport.java` — MVEL2→MVEL3 test adapter

## References

- `docs/blog/2026-12-04-mdp01-compat-test-review.md` — session diary entry
