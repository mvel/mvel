# HANDOFF — mvel

## Last Session (2026-12-14 — Shadow Companion Architecture)

Completed #658 (shadow companion architecture). Branch: `issue-658-shadow-companion-arch`.

### What Was Built

**#658 — Shadow companion architecture — @Imperfect annotation**

Runtime layer (`org.mvel3.shadow` package, 7 classes):
- `Shadow` — dimension-first `Object[][]` storage, indexed by int constants
- `ShadowSchema` — deterministic index assignment (records: declaration order, non-records: alphabetical). Builder API + reflective `fromClass()`. Validates property names, deduplicates dimension tags, sorts canonically
- `ShadowRegistry` — schema cache (`Class→Schema`) + identity map (`IdentityHashMap<Object, Shadow>`) for POJO→Shadow fallback lookup
- `Shadowed` interface — fast path for POJOs that expose their shadow directly
- `@Imperfect(certainty, probability, dimensions)` — annotation triggering shadow generation
- `@ShadowDimension("tag")` — custom dimension type tag declaration
- `ShadowNotAttachedException` — thrown when registry path has no attached shadow

Compiled mode wiring:
- `CompilerParameters` — 18th record component `shadowRegistry`
- `MVELBuilder` — `shadowRegistry` field + setter, wired in `compile(Mode)` and `build()`
- `TranspilerContext` — `getShadowRegistry()` accessor
- `MVELTranspiler` — generates `__shadowRegistry` field + constructor on evaluator class (unified with `OperatorRegistry` in one constructor block)
- `MVELCompiler` — reflective constructor lookup (replaces two-overload pattern, scales to future registries)
- `MVELToJavaRewriter` — `tryShadowAccess()` as Priority 0 in HashTag dispatch. Checks receiver type (not inner expression type). Auto-discovers `@Imperfect` without registry. Throws `IllegalStateException` for non-Shadowed without registry.

Interpreted mode wiring:
- `InterpretedEvaluator` — `shadowRegistry` field + `withShadowRegistry()`
- `EvalContext` — `shadowRegistry` with parent-chain lookup (mirrors `FuzzySetProvider`)
- `Mvel3InterpreterVisitor` — `tryShadowAccessInterpreted()` inspects ANTLR parse tree before `visit(expression)`, extracts receiver from `MemberReferenceExpressionContext`. Uses `SHADOW_NOT_MATCHED` sentinel to distinguish "not matched" from "matched with null value"

29 tests total: 19 unit (ShadowSchema + ShadowRegistry) + 7 TCK (4 compiled + 3 interpreted) + 3 custom dimension unit tests.

### Issues Filed This Session

- **#663** — Shadow companion follow-ups (APT, .mvel, write path, thread safety, junction trees, null disambiguation, `double[]` optimization)
- **#664** — Shadow schema caching for auto-discovery path (XS/Low)
- **#665** — Shadow class resolution should use configured ClassLoader (XS/Low)

### Queue State

- #659 (prefix operators) was incorrectly marked done early in the session when it was actually blocked. It's still OPEN on GitHub. Now that #658 is done, #659 is unblocked. The queue may need manual correction.
- #655 (dempster-shafer-beliefmass) is the current active item — not started.

### Key Decisions

Design spec at `docs/specs/issue-658-shadow-companion-arch/2026-12-14-shadow-companion-architecture-design.md`. Six design decisions captured in workspace `specs/issue-658-shadow-companion-arch/decisions.md`:
- D1: Dimension-first `Object[][]` with PropertyLiteral indices
- D2: Dual-path `Shadowed` interface + `ShadowRegistry`
- D3: Builder API + reflective `fromClass()` with canonical ordering
- D4: Priority 0 in HashTag dispatch (receiver type check)
- D5: `@Imperfect` named booleans + `@ShadowDimension` for custom types
- D6: Read-only from MVEL for alpha

### Known Limitations

- No schema caching — `fromClass()` does full reflection on every call (#664)
- `resolveClassByName` uses system ClassLoader, not `CompilerParameters.classLoader()` (#665)
- Bare `name#cf` in interpreted mode doesn't work (interpreted uses MAP context, requires `diagnosis.name#cf`)
- Alpha limitations: single-threaded registry, strong references, no Drools working memory integration
