# Work Notes — mvel/mvel#618 (source-mapped-error-reporting)

## 2026-12-12 — Session: API audit and design

### What happened
- Did not implement anything on #618. Read the issue, determined it depends on #619 (whole-file compilation) which was deferred.
- Layer 1 (compilation error source mapping) could be scoped independently from Layers 2-3, but was not started.

### Context from this session
This session focused on the #625 public API audit:

1. **#625 audit completed** — 9 dimensions, 19 findings, organized into Tier 1/2/3. Epic issue updated. Spec written at `docs/specs/issue-625-audit-public-apis/2026-12-12-public-api-audit-design.md`.

2. **#619 design notes captured** — Key decisions:
   - `compile()` is always the terminal operation, `Mode` is a parameter (not a builder flag)
   - `MVEL.COMPILED`/`MVEL.INTERPRETED` instances go away
   - `.interpreted()` builder flag goes away
   - Transpilation is a layered lower-level API
   - File-mode entry point deferred — needs holistic project-compilation design, not single-file

3. **Tier 1 child issues created under #625 epic:**
   - #634 — Move runtime helpers out of MVEL.java
   - #635 — Builder convenience: defaults, .var(), Type.of()
   - #636 — Fix raw types across public API
   - #637 — Hide internal builder methods + improve error messages
   - #638 — Comprehensive APITest
   - #639 — Unify compile(Mode)

### Queue ordering concern
The Tier 1 issues (#634-#639) were appended to the end of the queue. They should be worked BEFORE other queue items (#628, #610, etc.). The epic should stay open — when Tier 1 completes, create Tier 2 issues, then Tier 3. Only close the epic when all tiers are done.

**Next session should:** Reorder the queue to put #634-#639 ahead of #628 and other non-epic items. Then start on #634 or #635.
