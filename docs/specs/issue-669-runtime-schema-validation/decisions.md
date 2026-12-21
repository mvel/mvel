## D1: Validation timing — one-time vs per-access

**Choice:** One-time fingerprint check at evaluator instantiation
**Alternatives:**
- Per-access string comparison on every `shadow.get()`/`shadow.set()` — catches mid-session class evolution, but adds overhead to the hot path for a scenario the compilation pipeline already handles (changed POJO → recompile → new indices)
- Strategy pattern (default fingerprint, opt-in per-access) — adds complexity for a case that doesn't arise in practice; if the POJO changes, the pipeline rebuilds everything
**Rationale:** The compilation pipeline ensures that when a POJO changes, MVEL expressions are recompiled with fresh indices. The only real failure mode is deploying a stale compiled expression against a changed POJO. A one-time check at instantiation catches this with zero hot-path cost.
**Trade-offs:** Does not detect mid-session class evolution — acceptable because that scenario requires recompilation anyway.
**Sources:** #658 spec (D-A constraint), `MVELToJavaRewriter.java:1062-1063` (baked indices)
**Exploration:** quick
**Status:** captured

## D2: Fingerprint format — canonical string vs hash vs version counter

**Choice:** Canonical string fingerprint (e.g. `"age,name,severity|cf,prob"`)
**Alternatives:**
- Content hash (int/long) — compact but collision silently passes a changed schema, producing the exact silent-wrong-data bug this feature prevents
- Schema version counter — no collision risk but not deterministic across JVM restarts (breaks persisted compiled expressions) and false-positives on identical-content rebuilds
**Rationale:** Silent wrong data is the one failure mode we can't tolerate. A collision in a hash, however unlikely, would defeat the purpose. The canonical string is compared once per evaluator lifecycle — a ~50-char string comparison is negligible. The string also provides a readable diagnostic on mismatch ("expected X but schema has Y").
**Trade-offs:** Slightly larger constant in generated code (~50 chars) vs an int. Negligible given it's one string per evaluator class, not per expression.
**Sources:** `ShadowSchema.java` property/dimension ordering
**Exploration:** deep-analysis
**Status:** captured
