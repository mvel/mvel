# HANDOFF — mvel

## Last Session

Built the interpreter spike: tree-walking `Mvel3InterpreterVisitor` over the ANTLR parse tree, with pluggable `PropertyResolver` chain, `ArithmeticOps` with Java-semantics type coercion, and `MVEL.eval()` public entry point. 100 parameterized tests pass — each runs as both COMPILED and INTERPRETED via `ExecutionMode` enum.

Researched MVEL2/JEXL3/BeanShell interpreter architectures before committing to a design. Key takeaway: accessor caching (MVEL2) is the performance differentiator, pluggable resolver chain (JEXL3) is the right abstraction, stateless visitor (BeanShell) enables thread safety. All three inform the design.

Design note from Mark: the interpreter should optimize for primitives, not box everything to `Object`. MVEL2 had specialized `IntAdd`/`IntSub`/`IntMult`/`IntDiv` nodes. JEXL3's all-boxing architecture is a primary contributor to its ~67K ops/s ceiling. Current spike boxes everything — primitive specialization is a known performance item. Strategy: specialize for `int` and `double` only (not every permutation). byte/short/char widen to int, float widens to double. Four paths: int fast, double fast, long, Object fallback. Critical: do NOT widen to BigDecimal/BigInteger aggressively (MVEL2's mistake). Follow Java semantics — BigDecimal only when an operand is already BigDecimal. int+int stays int. No surprise promotions. The compiled path's `CoerceRewriter` is the reference implementation for type coercion rules — audit `ArithmeticOps` against it to ensure both paths produce identical types for identical operations. Add parameterized coercion-specific tests that assert type parity (not just value parity) between compiled and interpreted.

Second design note: JSON data should work directly with typed schemas via the `PropertyResolver` chain, shared by both compiled and interpreted modes.

## Immediate Next Step

Lambda emulation — the architecturally hardest part. Build `InterpretedLambda` + `Proxy`-based SAM implementation. Go straight at boundary cases: captured variables, generics (not actually a wall — type erasure handles it), method references. Variable assignment + local scope are prerequisites for lambda bodies.

## References

- `docs/specs/feat-interpreter-spike/2026-12-02-interpreter-spike-design.md` — design spec
- `docs/plans/2026-12-02-interpreter-spike.md` — implementation plan (spike complete)
- `docs/interpreter-spike-brief.md` — original session brief
- `docs/blog/2026-12-02-mdp01-mvel3-interpreter-spike.md` — diary entry
- `JOURNAL.md` — design journal with prior art analysis
- `src/main/java/org/mvel3/interpreter/` — all interpreter code
- `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — parameterized test suite
