# Design: Expression-level interpreted mode via IR walker

**Issue:** mvel/mvel#820
**Branch:** `issue-820-ir-interpreted-mode`
**Date:** 2026-12-31
**Related:** #763 (file-level IR interpreter), #783 (Ir.Dynamic support), #805 (IrBuilder fallback gaps), #498 (perf epic)

## Summary

Replace `Mvel3InterpreterVisitor` (which walks ANTLR AST directly) with `IrMethodExecutor` (which walks the typed IR). This brings the interpreted backend into the shared IR representation used by the bytecode and transpile backends.

**Before:**
```
MVEL → ANTLR AST → Mvel3InterpreterVisitor → result
```

**After:**
```
MVEL → ANTLR AST → JavaParser AST → IrBuilder → IR → IrMethodExecutor → result
```

All three backends share the front-end through IR. Each produces its own native output: Java source (transpile), JVM bytecodes (bytecode), evaluated values (interpreted).

## Architecture

### Pipeline

```
MVEL string
  ↓ Antlr4MvelParser
ANTLR ParseTree
  ↓ Mvel3ToJavaParserVisitor
JavaParser AST (with symbol solver)
  ↓ IrBuilder
Ir.ClassDef[] (fully typed IR)
  ├── IrEmitter     → byte[]   (bytecode backend)
  └── IrMethodExecutor → Object  (interpreted backend)
```

`IrMethodExecutor` lives in `org.mvel3.bytecode`, sibling of `IrEmitter`. Both are IR walkers — one emits bytecodes, one evaluates values.

### New classes

| Class | Package | Responsibility |
|-------|---------|---------------|
| `IrMethodExecutor` | `org.mvel3.bytecode` | Walks one method body's IR; `eval(Ir.Expr) → Object`, `exec(Ir.Stmt) → Signal` |
| `Signal` | `org.mvel3.bytecode` | Control flow return value: NORMAL, BREAK, CONTINUE, RETURN with optional value and target |
| `IrRuntime` | `org.mvel3.bytecode` | Shared state: local frame, class registry, MethodHandle cache, ClassLoader |
| `IrInstance` | `org.mvel3.bytecode` | Runtime representation of a script-defined class instance: classDef + field values |

### Modified classes

| Class | Change |
|-------|--------|
| `InterpretedEvaluator` | Add IR eval path with per-expression fallback to `Mvel3InterpreterVisitor` |

## Expression evaluation

`IrMethodExecutor.eval(Ir.Expr)` dispatches via `instanceof` chain, mirroring `IrEmitter.MethodEmitter.expr()`:

| IR Node | Eval action |
|---------|-------------|
| `Const` | Return `value` |
| `LocalLoad` | Return `frame[local.slot]` |
| `LocalStore` | `frame[local.slot] = eval(value)`; return value |
| `LocalInc` | Increment `frame[local.slot]` by delta; return pre/post value |
| `FieldLoad` | Resolve cached MethodHandle for field getter; invoke on `eval(receiver)` |
| `FieldStore` | Resolve cached MethodHandle for field setter; invoke with `eval(value)` |
| `ArrayLoad` | `Array.get(eval(array), eval(index))` |
| `ArrayStore` | `Array.set(eval(array), eval(index), eval(value))` |
| `ArrayLength` | `Array.getLength(eval(array))` |
| `NewArray` | `Array.newInstance(componentType, dimensions)` |
| `ArrayInit` | Allocate + fill from evaluated elements |
| `Call` | Resolve cached MethodHandle by (owner, name, descriptor); invoke with evaluated args |
| `New` | Resolve constructor MethodHandle; allocate + invoke `<init>` |
| `Dynamic` | Lambda/method-ref handler (Proxy-based, see below) |
| `Unary` | Evaluate operand; apply NEG or BIT_NOT |
| `Binary` | Evaluate left+right; apply arithmetic/bitwise op by type |
| `Compare` | Evaluate left+right; compare by type (int, long, float, double, reference) |
| `And`/`Or` | Short-circuit evaluation |
| `Not` | `!toBoolean(eval(operand))` |
| `Conditional` | `toBoolean(eval(condition)) ? eval(whenTrue) : eval(whenFalse)` |
| `Cast` | Evaluate operand; apply widening/narrowing/boxing conversion |
| `InstanceOf` | `testType.isInstance(eval(operand))`; optionally bind to local |
| `Concat` | StringBuilder over evaluated parts |
| `Seq` | Execute statements; return evaluated result expression |

### MethodHandle caching

External method/field dispatch uses cached MethodHandles. The cache is keyed by `(owner, name, descriptor)`. On first encounter:

1. `Class.forName(owner.replace('/', '.'))` using `IrRuntime.classLoader`
2. Find the `Method`/`Field`/`Constructor` matching name + descriptor
3. `MethodHandles.lookup().unreflect(method)` → MethodHandle
4. Cache in `IrRuntime.handleCache`

Subsequent calls hit the cache. This matches the design described in #763.

## Statement execution

`IrMethodExecutor.exec(Ir.Stmt)` returns a `Signal` — no sentinel exceptions:

| IR Node | Exec action |
|---------|-------------|
| `Block` | Execute statements in order; push/pop scope for local lifetime. Propagate non-NORMAL signals immediately. |
| `Group` | Execute statements without scope push |
| `ExprStmt` | `eval(expr)`; discard result; return NORMAL |
| `LocalDecl` | `frame[local.slot] = eval(init)` or null; return NORMAL |
| `LocalClass` | Register class definition in `IrRuntime.classes`; return NORMAL |
| `If` | `toBoolean(eval(condition))` → exec then or else; propagate signal |
| `Loop` | Execute init; loop on condition/body/update. BREAK targeting this loop → stop. CONTINUE targeting this loop → run update and re-check. RETURN → propagate. |
| `Labeled` | Execute body; if BREAK targets this label, consume and return NORMAL |
| `Break` | Return `Signal.breaking(target)` |
| `Continue` | Return `Signal.continuing(target)` |
| `Return` | Return `Signal.returning(eval(value))` |
| `Throw` | `throw (Throwable) eval(exception)` — actual Java throw |
| `Try` | Execute body in try/catch; match catches by exception type; execute finally unconditionally |
| `Switch` | Evaluate selector; match case keys; execute matching body; handle break signals |
| `Synchronized` | `synchronized(eval(lock)) { exec(body) }` |

### Signal design

```java
sealed interface Signal {
    Signal NORMAL = ...;
    record Breaking(Ir.JumpTarget target, Object value) implements Signal {}
    record Continuing(Ir.JumpTarget target) implements Signal {}
    record Returning(Object value) implements Signal {}
}
```

`JumpTarget` identity matching: `Break` and `Continue` carry a reference to their target's `JumpTarget` object. The loop/labeled statement that owns that target consumes the signal; other loops propagate it.

## Lambdas and method references (Ir.Dynamic)

`Ir.Dynamic` nodes carry the bootstrap method, SAM descriptor, and captured variables.

### Lambda expressions

1. Extract the SAM interface type and method name from the bootstrap args
2. Look up the lambda body `MethodDef` by name in the current class definition (IrBuilder names them `lambda$0`, `lambda$1`, etc.)
3. Capture current values of referenced locals from the frame
4. Create a `java.lang.reflect.Proxy` implementing the SAM interface
5. Proxy invocation handler: allocates a new frame, populates captured values + invocation args, calls `IrMethodExecutor` on the lambda body

### Method references

1. Resolve the referenced method to a MethodHandle (from the bootstrap args)
2. Create a Proxy implementing the SAM interface
3. Proxy invocation handler delegates to the MethodHandle directly

### Scope boundary with #783

Basic Proxy mechanism is part of #820. Edge cases — multi-capture, method references on script-defined classes, serializable lambdas, intersection cast targets — are #783 territory. Unsupported `Ir.Dynamic` patterns throw `UnsupportedOperationException`, triggering the per-expression fallback.

## Script-defined classes (IrInstance)

Script-defined classes stay as IR in the interpreted backend — no bytecode compilation.

### Class registration

When `exec()` encounters `Ir.LocalClass`, it registers the `Ir.ClassDef` in `IrRuntime.classes` keyed by internal name. The definition includes field layout, method bodies, constructor bodies, and superclass/interface info.

### Object creation

When `eval()` encounters `Ir.New` whose owner is a registered script class:

1. Allocate `IrInstance` with `Object[] fields` sized to the class's field count
2. Set `IrInstance.classDef` to the registered definition
3. Look up the constructor `MethodDef` by descriptor
4. Execute constructor body with a new frame (slot 0 = new instance)

### Method dispatch

When `eval()` encounters `Ir.Call` whose receiver is an `IrInstance`:

1. Look up `MethodDef` in instance's `classDef` by name + descriptor
2. If not found, walk superclass chain (superclass may be Java → switch to MethodHandle dispatch)
3. Execute method body with new frame (slot 0 = instance, remaining = args)

### Field access

When `eval()` encounters `Ir.FieldLoad`/`Ir.FieldStore` whose owner is a script class:

1. Check if receiver is `IrInstance`
2. Look up field index by name in class definition's field list
3. Read/write `instance.fields[index]`

### IrInstance at call boundaries

When an `Ir.Call` passes an `IrInstance` as an argument to external Java code that expects an interface type, `IrMethodExecutor` auto-wraps it in a Proxy at the call site. The Proxy implements the declared interface and routes method calls back through the walker. This is checked when the target method's parameter type is an interface and the argument is an `IrInstance` whose `classDef` declares that interface.

### Inheritance from Java classes

Interface implementation: Proxy-based (auto-wrapped at call boundaries as above). Concrete superclass extension: fallback path initially (expression-level scripts rarely extend concrete classes). Full support is #763 territory.

## Integration with InterpretedEvaluator

### New eval path

```
1. Build EvalContext with variable bindings (unchanged)
2. Convert ANTLR ParseTree → JavaParser AST (Mvel3ToJavaParserVisitor)
3. Wrap in CompilationUnit with symbol solver
4. IrBuilder.build(unit) → List<Ir.ClassDef>
5. Find eval method's MethodDef body in main class
6. Create IrRuntime with frame populated from EvalContext variables
7. IrMethodExecutor.execBody(methodDef.body) → result
```

### Fallback

```java
try {
    result = irEval(vars, ...);
} catch (UnsupportedOperationException e) {
    result = new Mvel3InterpreterVisitor(expression)
                 .evaluate(tree, evalCtx);
}
```

### IR caching

Steps 2-5 (parse → IR) are deterministic for a given expression + declarations. Cache the `List<Ir.ClassDef>` on the `InterpretedEvaluator` instance. Only frame population (step 6) changes per `eval()` invocation.

### Frame sizing

The `Object[] frame` is sized from `Ir.MethodDef.firstFreeSlot`, which tracks the next available slot after all declared locals (including synthetics and temporaries). This matches how IrEmitter sizes the JVM local variable table.

### Variable mapping

`EvalContext` variables are name-based (`Map<String, Object>`). IR locals are slot-based. Bridge: IrBuilder's `MethodDef.params` carry both name and slot. Build `Map<String, Integer>` from param names to slots, populate `frame[slot]` from `EvalContext.get(name)`.

## Migration strategy

1. Build `IrMethodExecutor` with full expression and statement coverage (excluding `Ir.Dynamic` edge cases)
2. Wire into `InterpretedEvaluator` with per-expression fallback
3. Run tri-mode TCK — expressions that the walker handles should produce identical results to compiled and bytecode modes
4. Track fallback rate — each fallback is a gap to close
5. Implement basic `Ir.Dynamic` (simple lambdas and method refs via Proxy)
6. Defer remaining `Ir.Dynamic` edge cases to #783
7. When fallback rate reaches zero, remove `Mvel3InterpreterVisitor`

## Gate

All existing interpreted-mode TCK tests pass via IR walker (zero fallbacks to `Mvel3InterpreterVisitor`).

## References

- `IrEmitter.java` — structural template for the walker's dispatch
- `IrBuilder.java` — IR construction from JavaParser AST
- `Ir.java` — IR node type hierarchy
- `InterpretedEvaluator.java` — entry point to be modified
- `Mvel3InterpreterVisitor.java` — to be replaced
- `BytecodeCompiler.java:55-76` — IrBuilder → IrEmitter pipeline to mirror
- Issue #763 — file-level IR interpreter (walker reuse)
- Issue #783 — Ir.Dynamic support
- Issue #805 — IrBuilder fallback gaps (3 remaining, blocked on javaparser-mvel#24)
