# HANDOFF — mvel

## Last Session (2026-12-31 — Tri-mode TCK + Backend Fixes)

Closed 5 issues, filed 1, and established tri-mode TCK for bytecode backend.

### Completed

- **#815** (XS/Low) — `StaticAnalysisAdvisor.suggestImport()` word-boundary
  matching. `isWholeWord()` prevents "Path" matching inside "Paths".
- **#816** (XS/Low) — `ExtensionManager.stopAll()` fires `onExtensionDetached()`.
- **#810** — Already implemented. Closed.
- **#794** — Already fixed (diagnostics returned in Result record). Closed.
- **#760** (S/Low) — `MvelFileInterpreter` now extracts imports from ANTLR AST
  and passes them to `EvalContext`. ClassFilter enforcement at import resolution.
- **Tri-mode TCK** — `Mode.BYTECODE` added. All `@EnumSource(ExecutionMode.class)`
  and `@EnumSource(Mode.class)` tests now run three ways automatically.
  7767 tests, 0 failures, 15 errors (genuine IrBuilder gaps), 69 skipped.
- **#820** filed — IR-based expression interpreter to replace
  `Mvel3InterpreterVisitor` with an IR walker (L/High).

### Deferred

- **#804** — JBang interactive shell. Blocked on JBang fork in MVEL org (#806).

### The 15 IrBuilder gaps (#805)

These are the genuine constructs IrBuilder can't yet compile. They show as
errors (not failures) in BYTECODE mode:

| Test | Construct |
|------|-----------|
| `DeclaredTypeTest.insideAndOfClassesOfTheScript[8,11]` | Script-defined type usage |
| `DeclaredTypeTest.ofAPatternInASwitch` | Pattern matching in switch |
| `DeclaredTypeTest.constantsOfOtherTypes` | Enum-like constants |
| `DeclaredTypeTest.ofAnArgumentThatALambdaMakes[1]` | Lambda argument types |
| `DeclaredTypeTest.aConstantInAConditional[7,16]` | Constants in ternary |
| `ModeParityTest.switchWithValuesOfDifferentTypes[3]` | Switch on mixed types |
| `ScriptTypesTest.aConstantOfAnEnumCanHaveItsOwnMethods[3]` | Enum constant bodies |
| `ScriptTypesTest.anInterfaceWithATypeParameterAndOneThatExtendsIt[3]` | Generic interface hierarchy |
| `ScriptTypesTest.anInnerClassUsesTheObjectAroundIt[3]` | Inner class field access |
| `ScriptTypesTest.anEnumHasTheMethodsOfAnyEnum[3]` | Enum standard methods |
| `ScriptTypesTest.anInterfaceWithConstantsAndDefaultPrivateAndStaticMethods[3]` | Interface constants |
| `ScriptTypesTest.anEnumInASwitchAndInCollections[3]` | Enum in switch |
| `ScriptTypesTest.anEnumWithFieldsConstructorsAndMethods[3]` | Enum with fields/ctors |

### Design insight: lambda cache cross-contamination

`DirectBytecode.mode()` is global (volatile static). When BYTECODE mode
sets REQUIRE and compiles an expression, `LambdaRuntime` persists the
result. A subsequent COMPILED-mode test for the same expression loads the
persisted bytecode instead of recompiling via javac. Fix: reset lambda
cache before each BYTECODE compilation in `MVELBuilder.compile(Mode)`.

### Queue state

Branch: `issue-500-mvel-repl`
Active: #805 — close IrBuilder fallback gaps (15 errors remaining)
Done: #794, #760
