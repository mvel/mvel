# HANDOFF — mvel

## Last Session (2026-12-31 — hardening fixes for event matching engine)

Fixed two issues from the Phase 1 review: #811 (field-level match counting) and #812 (regex injection via RegexNode).

### What was built

**#811 fix — field-level counting in MatchingMachine:**
- Replaced `Map<R, Integer> matchCounts` with `Map<R, Set<String>> matchedFields`
- Removed `ruleFieldCount` — uses `ruleFields` (distinct fields) instead
- Survivors check: `matchedFields.containsAll(ruleFields)` instead of `count >= predicateCount`
- Prevents false negatives when trie deduplicates same-field results (prefix + exact on same field)

**#812 fix — RegexNode:**
- New `RegexNode<R>` in `expr/` package — compiles `Pattern.compile()` directly
- No more string concatenation into MVEL expressions
- Renamed `exprNodes` to `fieldEvaluators` with type `Map<String, List<AlphaNode<R>>>`

### Key files changed

- `mvel3-event-matcher/src/main/java/org/mvel3/eventmatcher/MatchingMachine.java` — field-level counting + regex routing
- `mvel3-event-matcher/src/main/java/org/mvel3/eventmatcher/expr/RegexNode.java` — new file
- `mvel3-event-matcher/src/test/java/org/mvel3/eventmatcher/MatchingMachineTest.java` — 3 new tests for field-level counting
- `mvel3-event-matcher/src/test/java/org/mvel3/eventmatcher/EventMatcherTCKTest.java` — 3 new regex tests including injection test

### Issues closed

- #811 — Field-level match counting
- #812 — Regex injection via string concatenation

### Test state

71 tests, all passing (was 65 last session, +6 new).

### What's next

**Multi-field AND performance (#813)** is the top priority. The 6x gap vs Event Ruler on multi-field matching. Cost drivers: HashMap boxing, HashSet allocation per trie query, no early termination. Event Ruler encodes multi-field AND in its automaton; MVEL intersects externally across three subsystems.

### Queue state

Branch: `event-ruler`
Active: #809 — Event matching engine (Phase 1 spike complete, hardening done, Phase 2 ahead)

### Note on dependency

The `mvel3-event-matcher` pom uses `mvel3` as the artifactId for the core dependency (not `mvel3-core` — the directory name and artifactId differ).
