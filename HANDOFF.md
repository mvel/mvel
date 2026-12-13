# HANDOFF — mvel

## Last Session

Completed #633, #645, #646. Landed all three to main. Queue audit and restructure.

### What Was Built

**#633 — JavaParser printer ConditionalExpr precedence**
- Fixed in javaparser-mvel (branch: fix/633-condexpr-parens-printer on spike/511-extension-mode)
- Removed EnclosedExpr workaround from MVELToJavaRewriter.wrapNullSafeInternal

**#645 — Object array collection methods**
- New ObjectArrayMethodRewriter for reference arrays → Arrays.stream() → Stream<T>
- Chaining support, typed toArray(T[]::new), min/max with Comparator.naturalOrder()

**#646 — Infer tuple signature key from expression types**
- rewriteTupleExpr infers key from literal types (StringLiteralExpr → String, etc.)
- Post-pass overrides inferred key with declared type key

### Queue Restructure

Audited all 41 open GitHub issues not in the queue:
- 10 issues already landed but not closed (#514, #516, #522, #532, #541-544, #550, #578) — close these
- 2 MVEL2 issues (#391, #396) — close as N/A
- 30 MVEL2 legacy issues (#292-#390) — batch triage needed

Added 15 issues to queue, reordered for warm-cache work:
- Interpreter parity first (#632, #661, #662)
- Type system (#631, #643)
- Grammar quick wins (#587, #506, #590)
- Transpiler (#562, #614)
- Fuzzy L1 (#649-652, #660)
- Fuzzy L2 (#659, #655-658)
- TCK tutorials (#647) last

Filed 2 new parity issues:
- #661 — interpreter array collection methods
- #662 — interpreter primitive static dispatch

### CLAUDE.md Updates

Added testing quality standard: assert on state, themed examples, TCK by default, interpreted/compiled parity required.

Added issue listing format to work skill (soredium, synced).

### What's Next

Next session: `work continue` picks up #632 (interpreter: visitMvelArrayType/var[]).

Also pending: close the 12 landed/stale GitHub issues identified in the audit.
