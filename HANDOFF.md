# HANDOFF — mvel

## Last Session

Branch: `issue-820-ir-interpreted-mode`

Four fixes to IR walker method dispatch and control flow:

1. ScriptLambdaProxy default method dispatch — evalCall now resolves
   default methods in the interface hierarchy (resolveInterfaceMethod)
   before falling through to SAM body. The old code dispatched ALL calls
   on a ScriptLambdaProxy to proxy.invoke(), breaking default methods
   like Rule.not().

2. Object method resolution on interfaces — IrRuntime.findMethod now
   checks Object.class when the owner is a Java interface (getSuperclass()
   returns null for interfaces, so toString/equals/hashCode were never
   found). Also added interface default method resolution in
   evalCallOnInstance for IrInstance.

3. Private method dispatch — evalCallOnInstance checks the owner class
   first; if the method is ACC_PRIVATE, uses it directly instead of
   virtual lookup. Private methods are not subject to virtual dispatch.

4. Switch default case positioning — rewrote execSwitch with two-pass
   logic: find matching case first, default only as fallback. The old
   code processed cases in source order, so default at the top matched
   immediately.

TCK failures: 65 (11F + 54E), down from 70 (14F + 56E). Tasks 10–13
from prior orientation all resolved (though Task 10 turned out to be a
misdiagnosis — the frame size was correct, the real bug was default
method dispatch on ScriptLambdaProxy).

## Immediate Next Step

Task 14: IrInstance-to-Proxy bridging for Comparable — when script
classes implement Java interfaces like Comparable, the IrInstance needs
to be wrapped in a JDK Proxy that bridges method calls back to the IR
walker. Currently throws ClassCastException.

## Remaining Gaps (priority order)

| # | Task | Failures | Root cause |
|---|------|----------|------------|
| 14 | IrInstance-to-Proxy bridging | 1 | Comparable cast on IrInstance (#835) |
| 15 | Script enum methods | 4+ | values()/valueOf()/clone() accessibility |
| 16 | PluggableOperator field | 2 | __operators field on evaluator wrapper |
| 17 | TraitTest ASM Type→Class | ~36 | TraitProxy passes ASM Type where Class expected |

Pre-existing failures (not IR-walker tasks):
- BytecodeTest (3) — EnumIrTest, SameAsJavacTest — bytecode backend
- DeclaredTypeTest (3–4) — anonymous classes, DrlNameExpr, generic return
- ModeParityTest (4) — int[].class, 0.0==-0.0, checked exceptions, otherStatements
- AssignmentTest (1) — HashMap cast to List
- ScriptClassTest.classes (1) — ArrayIndexOutOfBounds
- JavaRulesTest (2) — ASM Type→Class (same root cause as TraitTest)

## References

- Diary: `docs/blog/2027-01-01-mdp01-objects-without-classes.md`
- Orientation: user will paste at session start
- Garden: `GE-20270101-d2d9fa` (varargs trap), `GE-20270101-77bca4` (Array.set coercion)
