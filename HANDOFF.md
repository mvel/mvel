# HANDOFF — mvel

## Last Session

Branch: `issue-820-ir-interpreted-mode`

Implemented Task 9: lambda and method reference support in the IR walker via
JDK Proxy. Also discovered and fixed varargs MethodHandle double-wrapping in
IrRuntime (unreflect on varargs methods returns VarArgs collectors that re-wrap
pre-constructed arrays — fix: asFixedArity). TCK failures: 122 → 104.

## Immediate Next Step

Int→Boolean/Char coercion in evalCast — 10 failures from the JVM's int
representation of boolean/char hitting Java's typed reflection API. Small,
self-contained fix.

## References

- Diary: `docs/blog/2027-01-01-mdp01-objects-without-classes.md`
- Orientation: user will paste at session start
- Garden: `GE-20270101-d2d9fa` (varargs trap), `GE-20270101-77bca4` (Array.set coercion)
