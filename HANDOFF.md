# HANDOFF — mvel

## Last Session

Branch: `issue-820-ir-interpreted-mode`

Implemented Task 8: IrInstance and script-defined class support for the IR
interpreted mode. Script classes that exist only as `Ir.ClassDef` can now be
instantiated, have their fields read/written, and have their methods called
through the IR walker — without any JVM class being loaded.

### What was done

8 of 10 planned tasks completed across 5 batches:

**Batch 1 (Foundation):**
- `Signal` sealed interface — NORMAL/Breaking/Continuing/Returning
- `IrRuntime` — frame management, MethodHandle cache, class registry, type resolution
- `IrMethodExecutor` — full expression eval: Const, LocalLoad/Store/Inc, Binary (all ops for int/long/float/double), Unary, Compare, And/Or/Not, Conditional, Cast (widening/narrowing/boxing/unboxing)

**Batch 2 (External dispatch):**
- MethodHandle resolution and caching in IrRuntime (owner+name+descriptor → cached MethodHandle)
- Call (static/virtual/interface), New, FieldLoad, FieldStore via MethodHandles
- ArrayLoad/Store/Length, NewArray, ArrayInit via `java.lang.reflect.Array`
- InstanceOf (with pattern-match binding), Concat, Seq

**Batch 3 (Statements):**
- Full statement coverage: Block, Group, ExprStmt, LocalDecl, If, Loop (for/while/do-while), Break, Continue, Labeled, Return, Throw, Try/Catch/Finally, Switch, Synchronized, LocalClass

**Batch 4 (Integration):**
- Wired IrMethodExecutor into InterpretedEvaluator with per-expression fallback
- MVELBuilder passes CompilerParameters to InterpretedEvaluator for IR building
- BytecodeCompiler.buildIr() exposed for IR-only compilation
- IR caching on InterpretedEvaluator (build once, eval many)
- Fallback statistics (irEvalCount, irFallbackCount)

**Batch 5 (Script classes) — this session:**
- `IrInstance` — field storage keyed by `owner.name`, default value initialization from hierarchy
- `evalNew()` on script classes: creates IrInstance, runs `<init>` body
- `evalCall()` on IrInstance: virtual dispatch from runtime type, static dispatch for SPECIAL
- `evalFieldLoad()`/`evalFieldStore()` on IrInstance: direct field access
- Static fields/methods via IrRuntime storage, class initialization on first use
- Concat delegates to script-defined toString()
- InterpretedEvaluator registers all IR ClassDefs in IrRuntime

### TCK Results

~4,000+ tests pass. ~105 failures concentrated in:
- DeclaredTypeTest (15 errors) — mostly lambda-related (8 of 15)
- TraitTest (43 errors) — trait proxying needs IrInstance interface support
- ModeParityTest (17 errors) — parity checks for above
- ScriptTypesTest (5 errors) — script types need lambda/record support
- ScriptClassTest (4 errors) — records, Comparable interface
- OperandTypesTest (7) — some edge cases with types
- AssignmentTest (2), ControlFlowTest (2), ImportTest (1), LiteralTest (1),
  JavaRulesTest (6), PluggableOperatorTest (2) — scattered edge cases

### Test suite

77 unit tests in `IrMethodExecutorTest` (including 9 new script class tests),
5 in `SignalTest`, 5 integration tests in `IrMethodExecutorIntegrationTest`. All pass.

## Immediate Next Step

**Task 9: Basic Ir.Dynamic support — lambdas via Proxy** (Batch 5 continued)
- Handle `Ir.Dynamic` for lambdas and method references
- Use `java.lang.reflect.Proxy` to implement SAM interfaces
- Should clear most of the 8 lambda-related DeclaredTypeTest failures

Then **Task 10: Full TCK verification** and fallback tracking.

## Filed This Session

- mvel/mvel#835 — IrInstance method dispatch should fall back to reflection for inherited Java methods

## Key Files

| File | Role |
|------|------|
| `mvel3-core/.../bytecode/Signal.java` | Control flow return value (sealed interface) |
| `mvel3-core/.../bytecode/IrRuntime.java` | Shared state: frame, MethodHandle cache, class registry, static fields |
| `mvel3-core/.../bytecode/IrMethodExecutor.java` | Recursive IR walker — eval(Expr)→Object, exec(Stmt)→Signal, script class dispatch |
| `mvel3-core/.../bytecode/IrInstance.java` | Script class instance: classDef + field map + default init |
| `mvel3-core/.../interpreter/InterpretedEvaluator.java` | Modified: IR eval path + fallback + class registration |
| `mvel3-core/.../bytecode/BytecodeCompiler.java` | Added: buildIr() static method |
| `mvel3-core/.../MVELBuilder.java` | Modified: passes CompilerParameters to InterpretedEvaluator |

## Execution Ruling

Task 7 integration deviated from spec: spec said `Mvel3ToJavaParserVisitor → IrBuilder` but IrBuilder needs a full CompilationUnit. Used `MVELCompiler.transpileToCompilationUnit()` instead. See `.notes/specs/issue-820-ir-interpreted-mode/execution-rulings.md`.

## References

- Plan: `.notes/plans/2026-12-31-ir-interpreted-mode.md`
- Spec: `docs/specs/issue-820-ir-interpreted-mode/2026-12-31-ir-interpreted-mode-design.md`
- Decisions: `.notes/specs/issue-820-ir-interpreted-mode/decisions.md`
- Work notes: `.notes/queue/issue-820-ir-interpreted-mode/WORK-NOTES.md`
- Issue: mvel/mvel#820
- Filed: mvel/mvel#835
- Related: #763 (file-level IR interpreter), #783 (Ir.Dynamic), #805 (IrBuilder gaps)
