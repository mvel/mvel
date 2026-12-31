# HANDOFF — mvel

## Last Session (2026-12-31 — orientation, housekeeping)

Context-loading session only. No code changes. Verified build green, 71 tests passing. Closed #811 and #812 on GitHub (commits existed but slots don't push, so GitHub hadn't seen the `Closes` directives). Added scale/complexity labels to #813.

### Issues closed this session

- #811 — Field-level match counting (code fixed prior session, GitHub issue closed now)
- #812 — Regex injection via string concatenation (code fixed prior session, GitHub issue closed now)

### Current benchmarks (this run)

| Scenario | MVEL | Event Ruler | Ratio |
|----------|------|-------------|-------|
| Multi-field, 101 rules | 110K/sec | 857K/sec | 0.13x (~8x gap) |
| Exact match, 1000 rules | 1.76M/sec | 1.61M/sec | 1.09x |
| 100 rules scaling | 2.17M/sec | 2.96M/sec | 0.73x |
| 10,000 rules scaling | 3.05M/sec | 2.71M/sec | 1.13x |

### What's next

**#813 — Multi-field AND performance** is the immediate next task. The ~8x gap on multi-field matching. Current `MatchingMachine.match()` uses `Map<R, Set<String>>` to accumulate field matches per rule, then scans for completeness. No early termination, allocates HashSets per rule per event.

Proposed approach (from #813): candidate-set narrowing — start with all rules, intersect per field, short-circuit when empty.

### Test state

71 tests, all passing. BUILD SUCCESS.

### Queue state

Branch: `event-ruler`
Active: #809 — Event matching engine (Phase 1 complete, hardening done, Phase 2 performance ahead)

### Note on dependency

The `mvel3-event-matcher` pom uses `mvel3` as the artifactId for the core dependency (not `mvel3-core` — the directory name and artifactId differ).
