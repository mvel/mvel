# HANDOFF — mvel

## Last Session

Branch: `issue-820-ir-interpreted-mode`

Built IrMethodExecutor — a recursive IR walker that evaluates `Ir.*` nodes
directly, replacing `Mvel3InterpreterVisitor` for the interpreted backend.
Wired into `InterpretedEvaluator` with per-expression fallback.

### What was done

7 of 10 planned tasks completed across 4 batches:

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

### TCK Results

4,000+ tests pass. ~205 failures concentrated in:
- DeclaredTypeTest (96 errors) — script-defined types need IrInstance
- TraitTest (43 errors) — trait proxying needs IrInstance
- ScriptClassTest (16 errors) — script classes need IrInstance
- ScriptTypesTest (10 errors) — script types need IrInstance
- ModeParityTest (18 errors) — parity checks for above
- OperandTypesTest (7) — some edge cases with types
- AssignmentTest (3), ControlFlowTest (2), ImportTest (1), LiteralTest (1),
  JavaRulesTest (6), PluggableOperatorTest (2) — scattered edge cases

### Test suite

68 unit tests in `IrMethodExecutorTest`, 5 in `SignalTest`,
5 integration tests in `IrMethodExecutorIntegrationTest`. All pass.

## Immediate Next Step

**Task 8: IrInstance and script-defined class support** (Batch 5)
- Create `IrInstance` class with `Object[] fields` and method dispatch
- Handle `Ir.New` for script classes, `Ir.Call` on IrInstance, field access
- This should clear ~160 of the ~205 remaining failures

Then **Task 9: Basic Ir.Dynamic via Proxy** for lambdas/method refs.

Finally **Task 10: Full TCK verification** and fallback tracking.

## Key Files

| File | Role |
|------|------|
| `mvel3-core/.../bytecode/Signal.java` | Control flow return value (sealed interface) |
| `mvel3-core/.../bytecode/IrRuntime.java` | Shared state: frame, MethodHandle cache, class registry, type resolution |
| `mvel3-core/.../bytecode/IrMethodExecutor.java` | Recursive IR walker — eval(Expr)→Object, exec(Stmt)→Signal |
| `mvel3-core/.../bytecode/IrInstance.java` | NOT YET CREATED — next task |
| `mvel3-core/.../interpreter/InterpretedEvaluator.java` | Modified: IR eval path + fallback |
| `mvel3-core/.../bytecode/BytecodeCompiler.java` | Added: buildIr() static method |
| `mvel3-core/.../MVELBuilder.java` | Modified: passes CompilerParameters to InterpretedEvaluator |

## Execution Ruling

Task 7 integration deviated from spec: spec said `Mvel3ToJavaParserVisitor → IrBuilder` but IrBuilder needs a full CompilationUnit. Used `MVELCompiler.transpileToCompilationUnit()` instead. See `.notes/specs/issue-820-ir-interpreted-mode/execution-rulings.md`.

## References

- Plan: `.notes/plans/2026-12-31-ir-interpreted-mode.md`
- Spec: `docs/specs/issue-820-ir-interpreted-mode/2026-12-31-ir-interpreted-mode-design.md`
- Decisions: `.notes/specs/issue-820-ir-interpreted-mode/decisions.md`
- Issue: mvel/mvel#820
- Related: #763 (file-level IR interpreter), #783 (Ir.Dynamic), #805 (IrBuilder gaps)
