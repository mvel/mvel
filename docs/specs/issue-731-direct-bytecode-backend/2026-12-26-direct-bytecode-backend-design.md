# Direct-to-Bytecode Backend

**Issue:** mvel/mvel#731 (refs mvel/mvel#619)
**Date:** 2026-12-26
**Status:** First slice implemented and opt-in (`-Dmvel3.bytecode=prefer`); the default is unchanged.
Sections 9 to 12 (file mode, Maven plugin, IntelliJ, VS Code) are proposals, not built.

## 1. Overview

MVEL3 compiles an expression by turning it into a JavaParser tree, printing that tree as Java source and
handing the source to javac. This document describes a second way from the same tree to a class file, which
skips the printing and javac:

```
MVEL source
  → ANTLR4 parser → JavaParser AST            (unchanged)
  → MVELToJavaRewriter                         (unchanged: MVEL sugar becomes plain Java constructs)
  → IrBuilder      attribution: types, exact members, conversions      (new)
  → Ir             typed intermediate representation                    (new)
  → IrEmitter      ASM: instructions, exception table, debug tables     (new)
  → class file
```

It is the shape Kotlin's compiler has (front end → IR → JVM back end), at a much smaller scale.

What it is for:

- **Positions.** The class file's line numbers are lines of the MVEL source, and its local variables carry
  their MVEL names. Nothing has to be mapped back from generated Java, because no Java is generated.
- **Speed of compilation.** No source is printed and reparsed, and javac's start-up cost is not paid for
  every expression.
- **One less dependency.** javac needs a JDK at run time (`jdk.compiler`). A unit the backend compiles needs
  only ASM, which `mvel3-core` already has.

What it is not: a replacement for javac today. The backend compiles what it knows and hands everything else
to the existing path, unit by unit (section 6).

## 2. What is implemented

In `mvel3-core`, package `org.mvel3.bytecode`:

| Class | Role |
|---|---|
| `ir.Ir` | The IR: classes, methods, statements and expressions with every type and member spelled out |
| `IrBuilder` | JavaParser AST → IR. Asks the symbol solver what names, calls and constructors refer to; works out conversions itself |
| `JvmTypes` | Solver types → erased JVM types; boxing, unboxing, numeric promotion |
| `ClassHierarchy` | Subtype questions about classes on the class path and classes under compilation; also answers ASM's common-superclass question for stack map frames |
| `IrEmitter` | IR → class file with ASM |
| `BytecodeCompiler` | Entry point: `Map<String, byte[]> compile(CompilationUnit, ClassLoader, String sourceFile)` |
| `UnsupportedConstructException` | "Not by this backend", thrown before any bytecode exists |
| `DirectBytecode` | The switch (`off` / `prefer` / `require`) and the statistics |

Wired in at `MVELCompiler.compileEvaluatorClass` and `compileEvaluatorClassWithPersistence`: the two places
where a single evaluator is compiled. `MVELBatchCompiler` still always uses javac.

Three small changes outside the package: `ClassManager.discard` (forget classes the JVM refused, so javac's
can be defined under the same name), `KieMemoryCompiler.persist` made public (class files of either compiler
are written the same way), and the calls in `MVELCompiler`.

## 3. The IR

The IR is a tree, close to Java, in which nothing is implicit:

- every expression has a JVM type (`org.objectweb.asm.Type`);
- every call names its owner class, name, descriptor and kind (static, virtual, interface, special);
- every conversion is a node: `Cast` for primitive conversions and checked casts, calls to `valueOf` and
  `xxxValue` for boxing and unboxing;
- every local has a slot;
- string concatenation, compound assignment, `++`, for-each and varargs are already taken apart.

Expressions: `Const`, `LocalLoad`, `LocalStore`, `LocalInc`, `FieldLoad`, `FieldStore`, `ArrayLoad`,
`ArrayStore`, `ArrayLength`, `NewArray`, `ArrayInit`, `Call`, `New`, `Dynamic` (invokedynamic), `Unary`,
`Binary`, `Compare`, `Not`, `And`, `Or`, `Conditional`, `Cast`, `InstanceOf`, `Concat`, `Seq` (statements,
then a value).

Statements: `Block`, `Group`, `ExprStmt`, `LocalDecl`, `If`, `Loop` (one node for while, do-while, for and
for-each), `Labeled`, `Break`, `Continue`, `Return`, `Throw`, `Try`, `Switch` (on int), `Synchronized`.

The IR knows nothing of JavaParser or of MVEL. That is deliberate: a later front end that builds IR straight
from the MVEL tree, feature by feature, needs no change behind it.

### Why the IR is built from the *rewritten* tree

`MVELToJavaRewriter` (about 3,800 lines) is where MVEL's meaning lives today: property access, null-safe
navigation, operator overloading, coercion, units. Building the IR after it means there is one definition of
that meaning for javac and for the backend, and the existing test suite checks the backend for free.

The cost: the backend compiles what the rewriter writes, including detours that exist only to satisfy
javac's syntax. Moving a piece of sugar from the rewriter to an IR-building pass is possible one feature at a
time and is not part of this change.

## 4. Building the IR (attribution)

The symbol solver answers: what does this name refer to, which method or constructor does this call resolve
to, what is this type. The builder decides everything else, following the Java Language Specification:

- **Operator types** — unary and binary numeric promotion, unboxing of operands, `+` on strings, the type of
  `? :`.
- **Assignment conversion** — widening, boxing, unboxing, an int constant into a `byte`/`short`/`char`.
- **Erasure casts.** A call to `List<String>.get` returns `Object` in the class file. Where the solver's type
  for an expression is more specific than the erased type of the member, the builder inserts a `Cast`.
- **Call owner.** The owner written into an invoke instruction is the static type of the receiver, as javac
  does it, not the class that declares the method: the declaring class may not be accessible where a
  subclass is.
- **Varargs** are packed into an array; a bare `null` is the array itself, `(String) null` its one element.
- **Compound assignment and `++`** evaluate the object, array and index of their target once, into
  temporaries.
- **Bridge methods.** `Double eval(Map)` does not override `Object eval(Object)` for the JVM. For every
  inherited method whose erased descriptor differs from that of the method overriding it, a bridge is added.
- **Lambdas** become a private synthetic method plus an `invokedynamic` on `LambdaMetafactory`. Locals of the
  enclosing method that the body uses are passed as leading parameters. The method is static unless the body
  uses `this`.
- **Method references** `Type::method`, `expr::method` and `Type::staticMethod` become method handles; a
  bound receiver is null-checked as javac does.

## 5. Emitting bytecode

- A boolean expression in a condition is compiled to jumps, not to a 0/1 value that is then tested.
  `float`/`double` comparisons choose `xCMPG` or `xCMPL` so that NaN compares false either way round.
- **try/finally** has no instruction of its own. The finally block is emitted once for each way out of the
  try: falling off the end, each catch, an exception nothing caught, and every `return`, `break` or
  `continue` that leaves it. The exception table range of the try is split around those copies so that a
  finally block is not guarded by its own try.
- `synchronized` is the same mechanism with `monitorexit` as the exit code.
- Stack map frames and stack sizes are computed by ASM (`COMPUTE_FRAMES`).
- Class file version 61 (Java 17), the project's baseline.

### Debug information

- `SourceFile`: the name given to `BytecodeCompiler.compile`. For expressions it is the evaluator's simple
  name with `.mvel`; in file mode it should be the `.mvel` file (section 9).
- `LineNumberTable`: from the position of each statement and of each call, field access, array access and
  arithmetic operation. A node the rewriter made without a position gets no entry and counts towards the line
  before it.
- `LocalVariableTable`: each parameter and each local of the source, from its declaration to the end of its
  block. Temporaries of the compiler are left out.

Checked in `DirectBytecodeTest.lineNumbersAndVariableNamesAreThoseOfTheMvelSource`: a four-line block whose
third line is blank yields line entries 1, 2 and 4, the division is on line 4, and the variables are
`__context`, `onHand`, `spare`, `layers`.

One thing direct bytecode does not change: an evaluator without lambdas is defined as a *hidden* class, and
the JVM leaves frames of hidden classes out of stack traces unless started with
`-XX:+UnlockDiagnosticVMOptions -XX:+ShowHiddenFrames`. With that flag a failing rule shows
`at org.mvel3.GeneratorEvaluator___5.eval(GeneratorEvaluator___5.mvel:3)`. Whether evaluators should stay
hidden is a separate decision.

## 6. The fallback rule

> The backend does not report errors. javac does.

Two consequences.

**A unit the backend cannot compile is compiled by javac.** The builder throws
`UnsupportedConstructException` for a construct it does not handle and for anything the solver cannot
resolve. This happens before any bytecode is produced and leaves the tree untouched, so the caller prints and
compiles the same tree with javac. A user of `prefer` mode sees no difference except in speed and in debug
information.

**A program javac would reject must not get past the backend.** The backend has no diagnostics, so an invalid
program that it compiled anyway would *run* where it should fail to compile. Wherever the builder notices
that a program is invalid, it throws `UnsupportedConstructException` and javac produces the message. Checked
today: a variable declared twice, a private or otherwise inaccessible member or class, assignment to a final
field, a narrowing conversion that needs a cast, `new` of an abstract class, `var` without a usable type,
arithmetic on operands that are not numbers.

This is the weakest part of the design. The checks are the ones the existing tests exposed plus the obvious
neighbours; they are not a type checker. Known holes: definite assignment, unreachable code, checked
exceptions, and reference assignments that only generics forbid (`String s = rawMap.get(k)` compiles with a
cast inserted). Closing them means either a real checking pass over the IR or keeping javac in the loop for
validation; see section 13.

**Nothing is decided by a type that is not known.** The builder works with erased types and with what the
solver infers, and the solver infers less than javac. Given `var bin = new Bin<>("washer")`, javac knows that
`bin.content()` is a String; here it is an Object. Calling `print(bin.content())` with overloads for both would
silently print the wrong label. So the builder marks such values as vague, and where the type of a vague value
decides the meaning, the unit goes to javac: the choice of an overload, a conversion to a primitive, a
conditional whose other branch is a number. Passing the value on is fine.

The solver can also be wrong, not only silent: for `x -> print(x)` it at times picks `print(Object)` where x is
a String. Each choice it makes between overloads is therefore made a second time by `Overloads`, and if the two
differ the unit goes to javac.

**When the solver finds nothing**, `Overloads` chooses the method or constructor by reflection, in the three
phases of JLS 15.12.2. It judges a generic method by the bounds of its type variables, so it can accept a call
that javac, knowing the type arguments, would reject. That is one more way for an invalid program to run.

**A class the JVM refuses.** If the verifier rejects what the backend produced, that is a backend defect.
In `prefer` mode it is logged, counted separately ("refused by the JVM"), the class is discarded and javac
compiles the unit. In `require` mode it is thrown.

## 7. Switch and statistics

System property `mvel3.bytecode`:

| Value | Meaning |
|---|---|
| `off` (default) | Everything by javac, as before |
| `prefer` | Straight to bytecode where possible, javac otherwise |
| `require` | As `prefer`, but a unit the backend cannot compile is an error. For tests of the backend |

`DirectBytecode.statistics()` counts units compiled each way and the reasons for each fallback. With
`-Dmvel3.bytecode.report=<file>` the counts and one line per fallback are written when the JVM exits. Units
handed to javac are split into those javac compiled, which are gaps in this backend, and those it rejected too,
which are not valid programs.

## 8. Measured coverage

The differential test is the existing suite of `mvel3-core`, run twice on the same tree: once with the
backend off and once with `-Dmvel3.bytecode=prefer`. JDK 21.0.13, Linux, 2026-12-26.

| Run | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| backend off | 4115 | 0 | 0 | 72 |
| `prefer` | 4115 | 0 | 0 | 72 |

Coverage was measured with `prefer` before the backend's own newest tests were added, since some of those
hand units to javac on purpose (with them: 1746 of 1794 direct, 48 handed to javac).

| | Units | Direct | Handed to javac | of which javac compiled | of which javac rejected |
|---|---|---|---|---|---|
| first version | 1742 | 1616 (92.8%) | 126 | not counted | not counted |
| solver gaps closed | 1777 | 1735 (97.6%) | 42 | 13 | 29 |

The two rows are from different states of main, so the totals differ. Of the 1748 units that are valid
programs, 1735 (99.3%) were compiled directly. The JVM refused none.

What these numbers say and do not say:

- They count *units the test suite compiles*, not language features, and a unit falls back whole if one node
  in it is unsupported.
- A passing test shows that the backend's class gave the answer the test expects. The suite was not written
  to probe a bytecode generator; corner cases of the emitter that no test reaches are unchecked.
- The first `prefer` run had 6 failing tests. Three were backend defects: a typed `null` as a varargs
  argument, a method reference used through a raw type, and `assert`, which the first version dropped
  instead of handing to javac. Three were programs javac rejects that the backend accepted (a variable
  declared twice, and a private method called in two tests), which led to the rule in section 6.
- The table is from JDK 21. On 2026-12-27 `mvn clean verify` with `prefer` was run over all modules on JDK 17,
  21 and 25: no failures, and the same counts on each (1868 units, 1818 direct, 19 compiled by javac, 31
  rejected by javac too, none refused by the JVM).

### In CI

Both workflows run the tests a second time with `prefer`, on JDK 17, 21 and 25 on Linux. The job summary shows
the coverage. The job fails if the JVM refuses a class, which no test would show because javac then compiles
the unit again, and if nothing was compiled directly. It does not fail when coverage drops. On main the run
does not hold back the snapshot, since the backend is off by default.

The 13 valid units that still went to javac:

```
   6  constructor reference (String[]::new)
   4  + between two values of unknown type (elements of a tuple made with <>)
   2  assert
   1  switch on a string
```

### What the solver gaps were

- MVEL's name nodes print as nothing with JavaParser's own printer, and the solver recognises a class named with
  its package by its printed text, so it looked for `.util.Arrays`. The builder now works on a copy of the tree
  that prints with MVEL's printer.
- Nodes the rewriter shares or does not attach have no way up to the compilation unit. In the copy every node
  has its parent.
- In `String::trim` MVEL's parser says String is a name, not a type, and the solver then looks for a `trim` that
  takes an argument. In the copy it is a type.
- `Arrays.stream(int[])` is ambiguous to the solver, and it does not find some nested generic calls. These go to
  `Overloads` (section 6).

The tree handed to javac is the original. The solver itself is not changed.

### Not supported yet (falls back)

`assert`; try-with-resources; switch on strings and enums, arrow-form switch with patterns or guards; switch
*expressions*; constructor references and `super::method`; anonymous and nested classes, records, enums and
interfaces as compiled units; inner-class creation; qualified `this`/`super`; cast to an intersection type;
record patterns.

### Differences from javac's output that are not defects

- String concatenation uses `StringBuilder`, not `invokedynamic` `makeConcatWithConstants`.
- No generic `Signature` attributes, so reflection on an evaluator class sees raw types.
- Constant expressions are not folded, except a negated literal.

## 9. File mode (mvel/mvel#619)

The file-mode design has a backend seam (`ProjectCompilationResult` → backend) and lists
"Direct-to-Bytecode (Future)". This section is the proposal for it. Nothing here is built, and none of it
touches the `issue-619-mvel-file-support` branch.

A `BytecodeBackend` in `mvel3-compiler` next to `TranspileBackend`:

1. For each `MvelCompilationUnit`, after the same rewriting the transpile backend applies, call
   `BytecodeCompiler` with `sourceFile` = the `.mvel` file name.
2. Units that throw `UnsupportedConstructException` go to `TranspileBackend`, per unit. For that to work the
   two backends must be able to compile against each other's classes within one project; with two-pass
   compilation the signatures exist before either runs.
3. Diagnostics stay with the front end and javac (section 6).

What file mode needs that expressions do not:

- **Several classes at once.** `ClassHierarchy.register` exists for this, but `BytecodeCompiler` registers
  one unit at a time. It needs a two-step API: build IR for all units, then emit.
- **Nested types, enums, records, interfaces, fields with initialisers, static methods.** Fields,
  initialisers and constructors are handled; the other declarations are not.
- **Generic signatures**, because other code will compile against these classes.
- **Schema-type companions**, which are generated as JavaParser trees and can go through the same builder.

Positions: the file-mode spec plans a `SourcePositionMap` and JSR-45 SMAP so that javac's line numbers can be
mapped back to `.mvel` lines. A class from this backend needs neither: its line numbers are the `.mvel`
lines and its `SourceFile` is the `.mvel` file. Classes that fell back to javac still need the SMAP, so in a
mixed project both mechanisms exist side by side and a debugger must cope with both (it does: SMAP is
resolved per class). The spec's plan to carry source ranges onto nodes the rewriters create helps this
backend directly, since the line table is only as good as the ranges on the tree.

## 10. Maven plugin

The file-mode spec already defines `mvel3-maven-plugin` with `compile` and `test-compile` goals writing class
files to `target/classes`. Additions this backend suggests:

| Parameter | Default | Meaning |
|---|---|---|
| `backend` | `prefer` once this backend is trusted, `javac` until then | `javac`, `prefer`, `require` |
| `debug` | `true` | Emit line numbers, variable names and source file (the equivalent of `-g`) |
| `failOnFallback` | `false` | Fail the build if any unit needed javac; for projects that want one code path |
| `fallbackReport` | `target/mvel3/fallback.txt` | Which units javac compiled, and why |

Units that fall back should be listed as build *warnings* with file and reason, so the cost is visible.

Incremental builds get simpler for units the backend compiles (one `.mvel` in, known classes out, no
generated Java to track) but the constraint the file-mode spec names stays: pass 1 must see every file.

Open: `.java` → `.mvel` references need stubs or joint compilation whatever the backend is. Direct bytecode
does not help there.

## 11. IntelliJ

What a user should get: highlighting and completion in `.mvel` files, errors as they type, breakpoints on
`.mvel` lines, stepping, and variables shown by their MVEL names.

Editing support does not depend on the backend. It comes from the shared front end, either through a
language server (the file-mode spec's Stage 5) consumed by IntelliJ's LSP support, or a native plugin with
its own PSI. The language server serves both IDEs and is the cheaper start.

Debugging is where the backend matters:

- With line numbers that are `.mvel` lines and `SourceFile` naming the `.mvel` file, the debugger needs no
  line translation. It still needs to be told that a `.mvel` file can hold breakpoints and how to find the
  class for a line. In IntelliJ that is a line breakpoint type for the MVEL file type and a `PositionManager`
  that maps a `.mvel` position to the classes compiled from that file and back. Kotlin's plugin does this
  with its own position manager.
- Units that fell back to javac need the JSR-45 route of the file-mode spec. IntelliJ has JSR-45 support
  for JSP; whether a plugin can reuse it for `.mvel` is to be checked.
- Variables: the `LocalVariableTable` already carries MVEL names, so the Variables view needs no work for
  locals. Context variables read from a `Map` are locals too after extraction.
- Stepping into `MvelRuntime` helpers the rewriter inserts would be noise; a stepping filter for
  `org.mvel3.*` runtime classes belongs in the plugin.

Not verified: none of this has been tried in an IDE. The first experiment should be the smallest one — a
class from this backend with `SourceFile` set to a real `.mvel` file on a source root, and a plain Java
debugger session — to see what works with no plugin at all.

The Maven build must agree with the IDE: IntelliJ's own compiler will not know `.mvel`, so either the build
is delegated to Maven or a JPS builder plugin runs the same compiler.

## 12. VS Code

- Editing: the same language server, plus a TextMate grammar for highlighting. The grammar can be derived
  from the ANTLR lexer's token classes.
- Debugging goes through the Java debug adapter (JDWP). Line numbers and `SourceFile` are again already right
  for units this backend compiled. Whether the Java debugger extension accepts breakpoints in a non-Java
  file, and how it looks up source for a `SourceFile` that is not `.java`, has to be tested; if it does not,
  the alternatives are a small extension that contributes the breakpoint support or a dedicated debug
  adapter. This is unverified.

## 13. Next steps

In order of value:

1. **Solver gaps** — done for what the test suite contains (section 8). Left: inferring the type arguments of
   `<>`, which would settle most of what section 6 calls vague.
2. **A differential test in the build**: run the TCK in `require` mode over an explicit list of expressions
   known to be supported, so a regression in coverage fails CI instead of silently falling back.
3. **Bytecode verification in tests** with ASM's `CheckClassAdapter` (`asm-util`, test scope), so emitter
   defects show up as a precise message rather than a `VerifyError`.
4. **JDK 17 and 25** runs — done, in CI (section 8).
5. **Decide the validation strategy** (section 6): an IR checking pass, or javac kept as validator in
   development builds.
6. **`MVELBatchCompiler`** on the backend.
7. **The unsupported constructs** in section 8, by frequency in real rule bases.
8. **File mode**: the two-step multi-unit API, generic signatures, nested declarations (section 9).
9. **Move sugar lowering into IR passes**, starting where the rewriter's Java detour costs most
   (null-safe navigation and operator dispatch are the likely candidates).
10. **Compile speed** has not been measured. The two Maven runs above, one after the other on the same
    machine, took 2:01 (off) and 1:08 (`prefer`) of wall time, tests and build together. That is one run
    each and not a benchmark.
