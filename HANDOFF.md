# HANDOFF — mvel

## Last Session

Branch: `issue-820-ir-interpreted-mode`

Scaffolded only — no code changes. Branch created from main for #820
(replace Mvel3InterpreterVisitor with IR walker). Needs brainstorming
before implementation.

Prior session landed #805 (IrBuilder fallback gaps, 15 → 3 errors).
Remaining 3 blocked on javaparser-mvel#24 (solver can't resolve local
class generics).

## Immediate Next Step

Brainstorm the IR interpreter architecture. Key questions:
- How much of IrBuilder can be reused vs needs a separate IR construction path
- How to handle Ir.Dynamic (lambdas, method refs) in the walker
- Fallback strategy during migration (keep Mvel3InterpreterVisitor as fallback?)
- Gate: all interpreted-mode TCK tests pass via IR walker

## References

- Issue: mvel/mvel#820
- Related: #763 (IR file interpreter), #783 (Ir.Dynamic), #498 (perf epic)
- Current interpreter: `Mvel3InterpreterVisitor` in `org.mvel3.parser.antlr4`
- IR layer: `org.mvel3.bytecode.ir.Ir`, `IrBuilder`
