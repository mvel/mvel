# HANDOFF — mvel

## Last Session

Branch: `issue-820-ir-interpreted-mode`

Fixed script class resolution in the IR walker. IrRuntime.resolveClass() and
resolveArrayType() now check runtime.classes() before Class.forName(). Added
ScriptLambdaProxy for lambdas targeting script-defined SAM interfaces (JDK
Proxy can't be used without a real interface Class). evalInstanceOf() walks
the ClassDef hierarchy for script classes. Boolean concat coercion fixed
(was rendering 1/0 instead of true/false). Frame size safety in
invokeIrMethod/Static for lambda bodies with firstFreeSlot=0.

Batches 1–5 complete. Batch 6 (Remaining gaps) has 8 tasks — see .plan.
TCK failures: ~70 (14F + 56E), of which 87 are TraitTest (ASM Type→Class).

## Immediate Next Step

Task 10: Lambda frame size in IrBuilder — lambda body MethodDef nodes have
firstFreeSlot=0 even though they have parameters. The invokeIr safety net
works but the root cause belongs in IrBuilder. Fixes
ScriptTypesTest.anInterfaceWithATypeParameterAndOneThatExtendsIt.

## Remaining Gaps (Batch 6, priority order)

| # | Task | Failures | Root cause |
|---|------|----------|------------|
| 10 | Lambda frame size in IrBuilder | 1+ | firstFreeSlot=0 for lambda MethodDefs |
| 11 | Object method resolution | 2+ | resolveVirtualMethod doesn't search Object methods (#835) |
| 12 | Private method dispatch | 1 | VIRTUAL vs SPECIAL for private methods |
| 13 | Switch semantics | 2–4 | default position, return-in-switch |
| 14 | IrInstance-to-Proxy bridging | 1 | Comparable cast on IrInstance (#835) |
| 15 | Script enum methods | 4+ | values()/valueOf()/clone() accessibility |
| 16 | PluggableOperator field | 2 | __operators field on evaluator wrapper |
| 17 | TraitTest ASM Type→Class | 86 | TraitProxy passes ASM Type where Class expected |

All have failing TCK tests — nothing can silently regress.

## References

- Diary: `docs/blog/2027-01-01-mdp01-objects-without-classes.md`
- Orientation: user will paste at session start
- Garden: `GE-20270101-d2d9fa` (varargs trap), `GE-20270101-77bca4` (Array.set coercion)
