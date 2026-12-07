## D1: Limitation triage scope

**Choice:** Triage each of the 16 known limitations individually — fix 3 now, move 2 to Mvel2UnportedTest, defer 11 as separate issues
**Alternatives:**
- Fix all 16 — branch spans too many subsystems, several require cross-repo javaparser-mvel changes
- Relabel only — misses achievable fixes and leaves the issue count inflated
**Rationale:** Keeps the branch focused on achievable work while properly categorizing what remains. The 3 fix-now items (instanceCheckStringNotInteger, nestedEnumFromJar, bigDecimalVariableCoercion) are isolated and S/M effort. The 11 deferred items require cross-repo changes, grammar extensions, or fundamental design decisions.
**Trade-offs:** 11 limitations remain disabled with new issues filed; not all resolved on this branch
**Sources:** mvel/mvel#581, context gathering of all 36 disabled tests
**Exploration:** quick
**Status:** captured
