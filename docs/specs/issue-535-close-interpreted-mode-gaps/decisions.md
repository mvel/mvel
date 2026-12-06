## D1: Implementation ordering strategy

**Choice:** Dependency-first — solve #544 (block routing) first, then #543 (imports), then remaining issues
**Alternatives:**
- Easy-wins-first (#536-539, then medium, then #544/#543) — gives visible progress fast but defers highest-value insight; some medium issues may depend on #544 too
- Parallel streams (independent vs dependent tracks) — more complex coordination, only useful with multiple workers
**Rationale:** #544 is the linchpin — investigation revealed it's a parse routing fix (not "Hard" visitor implementation), and solving it first gives the truest picture of what every other issue actually requires. #543 has tests that fail on blocks, not imports — solving #544 first reduces #543's apparent scope.
**Trade-offs:** If #544's visitor code has latent bugs, they surface early and could slow initial progress. But discovering those early is better than late.
**Sources:** `Mvel3InterpreterVisitor.java` (complete visitor methods), `InterpretedEvaluator.java` (parse routing), `Mvel3Parser.g4` (mvelStart rule), TCK test `assumeTrue` messages
**Exploration:** quick
**Status:** captured

## D2: Block statement fix approach (#544)

**Choice:** Extend `mvelStart` grammar rule with `blockStatement+ EOF` as a third alternative
**Alternatives:**
- New `mvelBlock` rule referenced from `mvelStart` — slightly more modular but adds indirection for the same result
- Brace-wrap in Java code (`InterpretedEvaluator` detects semicolons and wraps with `{}`) — works but puts semantic logic in Java rather than the grammar where it belongs
**Rationale:** Grammar is fully MVEL-owned (no upstream concern). The semantic gap between "single expression" and "block of statements" should be expressed in the grammar, not worked around in Java. This is the right architectural layer for the fix.
**Trade-offs:** Grammar changes affect both COMPILED and INTERPRETED paths — need to verify no regression in COMPILED mode's existing block handling.
**Sources:** `Mvel3Parser.g4:13-16` (mvelStart rule), `Mvel3Parser.g4:209` (block rule requiring braces), `MVEL.java:189` (interpreted bypass of containsBlockSemicolon)
**Exploration:** quick
**Status:** captured
