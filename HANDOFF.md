# HANDOFF — mvel

## Last Session (2026-12-28 — #736 Batch 4 complete, 5 items done waiting)

Completed Batch 4 (DX+config) of #736 mvel3-maven-plugin. Batch 5 (parity) is blocked by #731 — bytecode backend can't compile file-mode .mvel classes. #736 is marked done on its branch; 5 done items (#730, #733, #734, #735, #736) waiting to land via `work end`.

### What was built

| Fixture | What it proves |
|---------|----------------|
| `smap-verification/` | SourceDebugExtension with MVEL stratum in .class bytecode |
| `stack-trace/` | Exception propagation, BeanShell catch handling, SMAP presence |
| `custom-source-root/` | Non-default source root via `<sourceRoots>` config |
| `test-compile/` | test-compile goal writes to target/test-classes |
| `multi-source-root/` | Two source roots with cross-root type resolution |
| `duplicate-type/` | Same FQN in .mvel and .schema.json causes collision error |
| `mvel-sugar/` | Null handling, arithmetic, branching in .mvel method bodies |

Also added:
- **Collision detection** in `MvelSourceDiscovery` — .mvel-vs-.mvel and .mvel-vs-.schema.json FQN collisions
- **Early-exit** in `MvelProjectCompiler.compile()` — stops on discovery errors instead of producing secondary errors

Total: 13 integration tests in mvel3-maven-plugin, all passing.

### Key decisions

- **Bytecode parity blocked:** bytecode backend fails with "unresolved ClassOrInterfaceDeclaration" on file-mode .mvel classes. Parity parameterisation deferred to after #731.
- **Feature flags not wired:** `features` Mojo parameter declared but no compiler API exists. Deferred — no current consumer.
- **BeanShell exception handling:** BeanShell unwraps `InvocationTargetException` automatically; catch `Exception` with instanceof check instead.

### Review fixes applied

- `MvelProjectCompiler`: early-exit on discovery errors
- `mvel-sugar/verify.bsh`: added classify(200) boundary assertion
- `multi-source-root/verify.bsh`: typed constructor lookup instead of parameter-count loop
- `MvelSourceDiscovery`: whitespace alignment

### For next session

| # | Title | Scale | Complexity | Status |
|---|-------|-------|------------|--------|
| 731 | Direct-to-bytecode backend | L | High | next in queue |
| 500 | MVEL REPL | L | High | queued |
| 737 | LSP server | XL | High | queued |

`work continue` picks up #731. 5 done items waiting to land — run `work end` when ready.

### Branch state

- `issue-736-mvel3-maven-plugin` — active branch, 13 commits ahead of where #736 started
- Pre-existing test failure: `MvelFileInterpreterTest.loadClassByFqn` (FQN mismatch, not related to this work)
- Pre-existing test failures: `SameAsJavacTest` 4 failures in mvel3-core (bytecode parity, not related)

## References

- Spec: `docs/specs/issue-736-mvel3-maven-plugin/2026-12-28-mvel3-maven-plugin-design.md`
- Diary: `docs/blog/2026-12-28-mdp03-maven-plugin-and-the-ir-question.md`
- Module: `mvel3-maven-plugin/` (13 tests)
