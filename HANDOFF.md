# HANDOFF — mvel

## Last Session (2026-12-13 — Interpreter Array Parity)

Completed #632, #661, #662, #631. All on stacked branches, not yet landed.

### What Was Built

**#632 — Interpreter: visitMvelArrayType and var[] support**
- `resolveArrayComponentType` extracts element type from `mvelArrayType` and Java-style `T[]`
- `listToTypedArray` converts List to typed array with `coerceArrayElement`
- `listToArray` infers common denominator type for `var[]` (Integer→int[], mixed numeric→double[], empty→Object[])
- Removed `assumeTrue(COMPILED)` guards from 4 TCK tests

**#661 — Interpreter: array collection methods**
- `tryDispatchArrayMethod` intercepts recognized methods before `MethodInvoker`
- Primitive arrays: filter, map, sorted, distinct, sum, count, reduce, min, max, average, anyMatch, allMatch, noneMatch, forEach
- Object arrays: filter, sorted, distinct, count, reduce, min, max, anyMatch, allMatch, noneMatch, forEach
- Chaining works because transform methods return typed arrays
- 14 new TCK tests in both modes

**#662 — Interpreter: primitive static dispatch (already worked)**
- Interpreter auto-boxes primitives, so `Integer.toString()` etc. dispatch via reflection
- Added 5 TCK tests proving parity. Closed as working.

**#631 — Multi-dimensional [T] syntax**
- Grammar already supported recursive `[[int]]` via `mvelArrayType : '[' typeType ']'`
- Transpiler's `convertMvelArrayType` already handled recursion
- Fixed interpreter: `listToTypedArray` now recursively converts nested Lists
- Fixed `resolveArrayComponentType` to account for multi-dim brackets (int[][] → component type int[])
- 3 new TCK tests: `[[int]]`, `[[String]]`, Java-style `int[][]`

### Branches (stacked from main)

1. `issue-632-interpreter-array-type` — #632
2. `issue-661-interpreter-array-methods` — #661 (stacked on #632)
3. `issue-662-primitive-static-dispatch` — #662 (stacked on #661)
4. `issue-631-multidim-array-type` — #631 (stacked on #662), includes diary entry

### What's Next

- #643 `ReifiedType — structured type representation from signature keys` — active in queue, not started
- Topic change from interpreter parity — fresh session recommended

### Notes

- Pre-existing compilation error in `VariableNameNormalizerVisitorTest.java` (missing `MvelModifierVisitor` class) — not from this session
- Diary entry at `docs/blog/2026-12-13-mdp05-interpreter-array-parity.md` on the #631 branch
- Also pending from prior session: close 12 landed/stale GitHub issues from the queue audit
