# Sandbox Policy

**Issue:** mvel/mvel#504 (replaces its design; see section 14)
**Date:** 2026-12-29
**Status:** Draft 5. Drafts 1 to 3 were reviewed. The owner's decisions are in it. `decisions.md` says what became of each finding.
Nothing here is built.
**Assumes:** javac, bytecode and interpreter are all fed from one common IR. That work is separate; section 5 lists what
the sandbox needs from it.

## 1. Summary

A script is compiled under a `SandboxPolicy`, which lists what the script may use. Everything else is refused.

- **Common:** names are looked up in a description of what the policy grants, never in the Java classes. One check, on the
  common IR, decides whether a script is accepted. Limits on steps and depth are added to the same IR. So every
  environment gives the same verdict and the same messages.
- **Specific:** each environment adds the protection that only it can give, such as a check of the class file, a
  separate heap, or a process that can be killed.
- **No cost without a policy:** a script without one runs exactly as if the sandbox did not exist (9.4).
- **No silent difference:** an environment declares what it guarantees and which features it lacks. If that does not fit
  the policy or the script, compiling fails and says why.

## 2. Who writes the script

| Trust | Example | What is needed |
|---|---|---|
| Trusted | Rules in the application's own repository | No policy. As today |
| Careless | A model writes a rule from the application's own prompt; a business user edits one | A policy, in any environment |
| Hostile | A model that has read web pages, mail or documents from others; a public form | A policy **and** a separate process: `JvmProcess`, or `GraalIsolate` in a process of its own |

A model that has read text from strangers may be writing what a stranger told it to, so its output is in the last row.

A policy alone does not contain a hostile script. The JVM has had no boundary of its own since the Security Manager was
permanently disabled in JDK 24 (JEP 486), and a script in the same heap can exhaust it. `SECURITY.md` has to say this. A
way around a policy is a vulnerability. Exhausting the process is one only if the environment guaranteed otherwise.

## 3. What there is today

`ClassFilter` is a check of classes, and its Javadoc says that it is not a security boundary. It was tested in all three
targets before this design. The findings go to the maintainers directly and are not listed here. What the design takes
from them:

1. **A list of forbidden things is never complete.** Only a list of what is allowed can be.
2. **What cannot be resolved has to be refused.**
3. **There must be one check.** Two implementations of a rule give two answers.
4. **A class is too coarse a unit.** Grants are for members.
5. **MVEL's runtime is part of the check,** where it takes the name of a member from the script.
6. **Syntax calls members too.** A script need not write `close()` to call it.

## 4. What others learnt

| Seen | Lesson here |
|---|---|
| Jenkins: AST-transforming annotations ran code during compilation, before the sandbox (GHSA-6q78-6xvr-26fg) | Compiling is part of the attack surface (7.1) |
| Jinjava: the `for` tag read properties by a path that skipped the restrictions (GHSA-gjx9-j8f8-7j74) | Every way to reach a member goes through one check (7.3). |
| Jinjava: an exposed object led to an `ObjectMapper`, which made any class (GHSA-m49c-g9wr-hv6v) | Grants are for members (6) |
| n8n: a class field named `__sanitize` replaced the sanitiser (GHSA-hw8v-xxg5-vvvx) | Who wrote a node is a mark on it, not its name (5) |
| n8n: a function that a script could replace put code into generated source (GHSA-6xcw-7xm6-48c6) | What javac made is checked again (9.1) |
| GraalVM: only exported host members are visible; exposed ones are part of the attack surface | Grants by member; host members must be written with care |
| Elasticsearch Painless: an allowlist of members, and OS restrictions underneath | Two layers for hostile scripts |
| CEL in Kubernetes: cost in units that do not depend on the machine | Steps are the main limit, not time (8) |

The advisories and GraalVM's sandbox guide and changelogs were read on GitHub. JEP 486 and the Elastic and Kubernetes facts
are from search summaries, as those sites could not be reached.

**OWASP, Top 10 for Agentic Applications 2026, ASI05 "Unexpected Code Execution"** was read in full on genai.owasp.org. It names
JIT, deserialised objects, template engines and in-memory evaluation as ways to run code. What it asks for:

| ASI05 | Here |
|---|---|
| No `eval` in production agents without a safe interpreter | The policy; for hostile scripts a process of its own (10) |
| Taint tracking on generated code | Not in the first version (15, later) |
| Isolation for each session, least privilege, fail secure | A process for each script (10.2), grants of members, refusal by default |
| Static scan before execution; generation separated from execution by a gate | Source check and IR check in `compile`, before anything runs (7) |
| Strict limits, restricted network and files, never as root | Limits (8). Scripts have no network or files except through granted members. For a separate process: 10.4 |
| Log and audit all generation and runs | `SandboxListener` (12) |
| Human approval for elevated runs | By the application, between `compile` and running. For single calls: 15, later |
| Allowlist under version control | A policy is written in code, and has a fingerprint (12) |

Its neighbour ASI02 is about harm done with permitted tools. **A policy does not prevent that:** a script that may call
`transfer` may call it with the wrong amount. Limits on such calls belong in the host member.

## 5. What the sandbox needs from the common IR

To be agreed with the session that does the IR work. The [brief for that session](2026-12-29-ir-brief.md) is newer and more exact; where they differ, it holds.

1. **Every member is spelled out:** owner, name, descriptor, and the class that *declares* it. Today's `Call` has the first
   three.
2. **Lambdas and method references name their target as a member.** Today they are a `Dynamic` with a raw ASM handle, and a
   node that can hold any bootstrap method cannot be checked in general.
3. **Every element says who asked for it: `USER` or `COMPILER`.** That includes types in casts and catches, class
   literals, classes and methods.
   - The mark is set where the JavaParser node is made, mostly in `MVELToJavaRewriter`: afterwards the two look alike.
   - It survives copies such as `BytecodeCompiler.solvable()`.
   - **It is `USER` if nobody set it,** so a forgotten place refuses a script and does not let one through.
   - If the script chose the member, the node is `USER` even if the compiler wrote it: `order.total` → `getTotal()`.
4. **Members named at run time have their own nodes:** dynamic get, set and call, OOPath steps, and the making of a trait
   proxy. None of them is an ordinary call to the runtime.
5. **What Java does silently is recorded** as information on the node: `toString()` in a concatenation, `iterator()` in
   for-each, `close()` in try-with-resources, `equals` and `compareTo` in comparisons. It need not become a call, so code
   without a policy stays the same.
6. **Line and column** of the MVEL source on every element. Today there is only a line.
7. **The set of node kinds is closed,** visited through an interface with a method for each kind. A new kind does not
   compile until the sandbox handles it.
8. **Nothing goes round the IR.** A unit with a policy never falls back to javac from the JavaParser tree, whatever
   `mvel3.bytecode` says. File mode produces the same marks as expression mode, though it does not use the rewriter today.
9. **Types come from a description** and need no `Class` (6.6). `SchemaTypeDeclaration` shows that the solver can do this.
10. **The chosen overload is final.** The source printed for javac casts the arguments so that javac has no choice.
11. **The same results.** For a `Comparable` host type, `r == q` calls `compareTo` when compiled and `equals` when
    interpreted today. One corpus for all environments needs one answer.

12. **None of this costs anything without a policy.** The marks of 3, the information of 5, the columns of 6 and the casts of 10 are made only if
    the unit has a policy, and are kept in a table beside the IR, not in fields of its nodes. Until the IR exists, marks are node data
    of JavaParser, written by a subclass of the rewriter that is used only with a policy. Items 1, 2 and 4 must give the same class
    files as before. Item 11 is a bug fix of its own, made before the comparison of 13 starts.

A target that does not meet these refuses to compile a unit with a policy.

## 6. The policy

### 6.1 In use

```java
SandboxPolicy pricing = SandboxPolicy.named("pricing-rules")
        .include(SandboxPolicy.VALUES)                       // strings, numbers, dates, collections
        .allow(Order.class, m -> m.read("total", "customer")
                                  .write("discount")
                                  .call("addLine", String.class, int.class))
        .allow(Customer.class, m -> m.read("name"))
        .build();

Evaluator<Map<String, Object>, Void, BigDecimal> rule =
        MVEL.<Object>map().var("order", Order.class).<BigDecimal>out(BigDecimal.class)
            .expression("order.total * 0.9B")
            .sandbox(pricing)
            .compile(Mode.INTERPRETED);                      // or COMPILED: the same scripts are accepted
```

A policy is immutable data, unlike `ClassFilter`, which is a function. So it can be printed, compared, sent to an isolate
and used in a cache key.

### 6.2 Grants

| Grant | Gives |
|---|---|
| `allow(T.class)` | The script may write the name of the type: in declarations, casts, `instanceof`, `catch`. No members |
| `.read("total")` | The getter, `is` method, record component or public field, found when the policy is built. If there is more than one, `build()` fails, and `.readFrom("active", "isActive")` says which |
| `.write("discount")` | The setter or public field, or the one named by `.writeTo("active", "setActive")` |
| `.call("addLine", String.class, int.class)` | Exactly that signature |
| `.construct(String.class)` | That constructor |
| `.constant("OPEN")` | An enum constant or static final field |
| `.implement()` | The script may implement or extend the type, also with a lambda. For host types this needs a feature (6.5) |
| `writeVariables("discount")` | The script may assign to that context variable |
| `allowOperator(Near.class)` | A registered infix operator |
| `allowSchema("com.acme.Order", m -> ..)` | A schema type of the host, which has no `Class` yet |

- A name or signature that does not exist makes `build()` fail.
- There is no grant for a package, since a package grows with each release of a library, and there are no deny rules.
- **Registering is not granting.** Operators, trait types, data accessors and imports are made known on the builder. The
  policy still decides whether a script may use them. An import only shortens a name.
- A type that is only the result of a granted member needs no grant. Using its members does.
- **A grant belongs to a type and a member.** `allow(Order.class, m -> m.read("name"))` covers `getName()` on objects that are
  an `Order`, wherever it is declared, and the methods that override it there. It does not cover another class that
  inherits the same `getName()`.
- **Members that syntax calls need a grant as well:** `iterator`, `close`, `toString`, `equals`, `hashCode`, `compareTo`. For host
  types they are granted with `call`. Without a grant they are refused, also for `==`, which would otherwise quietly mean
  something else. Comparing with `null` is always allowed. A class that has `equals` and `hashCode` from `Object` needs no grant for them:
  nothing of the host runs, and two objects are equal if they are the same one.
- Declaring a variable grants reading it from a map, list or POJO context. Variables cannot be assigned to unless the policy
  names them in `writeVariables("discount")`, and only those are written back. An undeclared property of the context does not
  exist.
- `include` adds the grants, features and requirements of another policy, not its limits.

`build()` refuses grants for members of `Class`, `ClassLoader`, `Module`, `System`, `Runtime`, `Process*`, `Thread`,
`java.lang.reflect`, `java.lang.invoke`, `java.beans`, object deserialisation, script engines and MVEL's own compiler, and
of every type that extends one of these. It also refuses `getClass`, `wait` and `notify`, and members of the types in `VALUES` and of their
supertypes, which would work on values without being charged. All mistakes are reported at once.
`policy.warnings()` lists granted members that return or take one of these. This helps authors. Safety does not depend on
it.

### 6.3 `VALUES`

The list is in [`values.txt`](../../../mvel3-core/src/main/resources/org/mvel3/sandbox/values.txt), its rules and evidence in [a document of its own](2026-12-29-values-list.md). It is a list of members, written out and versioned with MVEL. **It is the real attack surface, so the list gets a review of its own
before it is built** (section 15, step 3). A new JDK method is not in it until someone adds it. It leaves out
`getClass`, `String.intern`, parallel streams, regular expressions (also the `matches` operator), and what reads the
default locale or time zone, the clock or random numbers.

**It applies only to values, not to every class that implements the interface.** A value is an object of a class listed in
`VALUES`, a wrapper (6.4), or something made in this session by the script or a member of `VALUES`. Any other object is a host
object, whichever interface it implements. If the type in the source is an interface or `Object`, this is checked on the
object when it is called.

Many of these members cannot be called directly, because a small script can make them do a huge amount of work: after 27
times `l = List.of(l, l)`, one `l.hashCode()` took 1.4 s, and each further line doubles it. `new BigDecimal("1E+100000000")
.toBigInteger()` was still running after 12 s. So each member of `VALUES` is marked as

- **direct**, if its work is small and bounded, which costs one step, or two if it is marked **slow**, or
- **guarded:** the IR calls MVEL's version, which charges steps while it works, and limits the length of strings and the
  scale and number of digits of numbers.

**A member is guarded if it goes through elements, or calls `equals`, `hashCode`, `compareTo` or `toString` on something.** That
includes `contains`, `indexOf`, sets and maps, sorting, `repeat`, arithmetic with `BigDecimal` and `BigInteger`, and what a
script's record gets from Java. Streams charge for each element at the source: `LongStream.range(0, 5000000000L).sum()` ran for
12.7 s without any code of the script in it. A method reference charges a step for each call, like a lambda.

For MVEL's own runtime (`**`, ranges, OOPath, lazy iterables, inference), units with a policy call separate versions that charge in
the same way. The ordinary ones are unchanged.

### 6.4 What comes in from the host

With `read("lines")` a script could otherwise empty the list with `order.lines.clear()`. So **every value is wrapped as it
enters, by its class at run time**, whichever member returned it: results of reads and calls, variables, parameters of
lambdas, elements of collections, and what is inside an `Optional`, an entry or a stream.

- Collections and maps become unmodifiable views. A script that casts `Object` to `List` gets the view as well.
- `.readMutable("lines")` gives a view that can also be written. Elements are wrapped on the way out, and checked by the rules
  of 8.3 on the way in. A change goes to the host's collection at once: everything that can fail or call code of the script comes first.
- **In a map or set of the host, a script can change only entries with simple keys:** all keys `String`, `Integer`, `Long`, `UUID` or
  one enum, in a `HashMap`, `LinkedHashMap`, `ConcurrentHashMap`, `HashSet`, `LinkedHashSet`, or a `TreeMap` or `TreeSet` without a comparator, not
  in subclasses. Otherwise a script could put in keys that make the host's own lookups slow or fail. For other maps grant a member that makes
  the change.
- A `LinkedList` comes in as a list that is also a `Deque`. Other deques can only be read.
- `ArrayList`, `HashMap` and the like, in any host member, variable or type argument, appear in the description as `List`, `Map` and so on,
  since a view is not an `ArrayList`.
- Arrays are copied. The copy belongs to the script, which may change it, as with `Arrays.sort(a)`. Only a direct store into what a member of the host gave, `order.items[0] = 1`,
  is refused when compiled, since the change would be lost.
- An `Iterator` of the host is wrapped too, without `remove()`. A stream of the host becomes one of MVEL's, whose elements are wrapped as they come. As the inner stream
  of a `flatMap` it is closed, as in Java; otherwise closing it stays with the host. A stream never leaves.
- Mutable JDK objects without a view, such as `Date` and `StringBuilder`, are host objects. The dates in `VALUES` are
  those of `java.time`.

### 6.5 Features

| Off unless granted | Why |
|---|---|
| `DYNAMIC` | Use of variables or members whose type is not known until the script runs. Without it an undeclared variable is a compile error in every mode |
| `DECLARE_CLASSES` | Needed for `.mvel` files; rarely for expressions |
| `HOST_CALLBACKS` | Lets the script pass lambdas and its own objects to host members, for types with `implement()` |

Not available in the first version: annotations, class literals, `synchronized`, `native`, finalizers, and static fields and
initialisers other than constants (8.4). Loops and lambdas are always available, since the limits bound them.

### 6.6 The description of types

From the policy MVEL makes a description of the granted types: members, supertypes, type parameters, functional methods and
constants. **All environments look up names, members and overloads in it, and never in the class.** It is the one thing that
makes them agree:

- What is not granted does not exist, so it cannot be named, and no class is loaded or initialised by naming it.
- If `f(Object)` is granted and `f(String)` is not, `f("x")` calls `f(Object)` everywhere.
- An isolate needs only the description, not the classes.
- `describe()` prints it.

## 7. The common check

```
source → [1] source check → parse, build IR → [2] IR check → [3] limits added → environment (section 9)
```

### 7.1 Source check

It sees what the IR no longer shows, and refuses early: length and number of tokens before parsing; depth of the **tree**,
since 8,000 times `+ 1` overflows the stack without a bracket; annotations, declarations, package names. It never allows
anything, as `order.total` does not say here which member it becomes.

### 7.2 IR check

**A unit is accepted only if every element is accepted.** What is not in the description is refused.

| Element | Accepted if |
|---|---|
| `USER` call, field, `new`, method reference | The policy grants that member |
| `COMPILER` call | It is in the **table of compiler members** for the construct that needs it: `Map.get` for a variable, `StringBuilder` for a concatenation, entry points of MVEL's runtime |
| Member called by syntax (6.2) | The receiver is a value or made by the script, or the type grants it. If only the running script shows which, the guarded version checks it |
| Type in a cast, `instanceof`, array or `catch` | The type is granted. The script cannot catch `Throwable` or an `Error` |
| Lambda | Its interface may be implemented; its body is checked like any code |
| Method declared by the script | Accepted, if it has a body. An abstract one is not enough: a trait proxy passes it on to a host object |
| Dynamic get, set, call; OOPath step; trait proxy | Checked while running (7.3) |

A reference to a guarded member, such as `String::repeat`, becomes a lambda that calls the guarded version.

### 7.3 Members named while the script runs

One linker, `SandboxLinker`, serves dynamic access, OOPath, traits, schema types and data accessors in all environments.

- It selects with MVEL's usual rules from **granted** members only. For the script, others do not exist.
- A wildcard in OOPath goes through granted reads only.
- A trait proxy passes on only members granted on the class of its target.
- The key of a `Map` is data and needs no grant, if the map is a value, a view or made by the script. A host class that
  implements `Map` is a host class. `map.key = value` needs a map that may be changed.
- It uses the `MetaModel` of the compilation, never a global one.

A build test fails if code of the runtime that can be reached from a unit with a policy, and that takes a member name, a `Class` or an accessor reaches `java.lang.reflect` or
a `DataAccessor` in any other way.

### 7.4 Limits in the IR

A check is added at the start of each loop turn and of each method and lambda written in the source. Every call to a host
member first looks whether the evaluation is over (8.2). This runs after `Flow`, so it does not disturb the rules on
reachable code. A constructor of the script is charged where `new` or a constructor reference calls it, since field
initialisers run before its body. `super(..)` is not charged, as its length is bounded by the class hierarchy. The depth is kept in a local variable, and restored in
`catch` and `finally` blocks and at the end of the session.

## 8. Limits

### 8.1 What is limited

| Limit | Default | How | Exact? |
|---|---|---|---|
| Steps | 1,000,000 | Loop turns, entries, and what guarded members charge | Yes; the same in all environments if the data has a fixed order |
| Depth | 256 | Entries and exits. A `StackOverflowError` counts as going over | Yes |
| Time | 1 s | Looked at every so many steps | No |
| Allocation | 64 MB | Estimated for arrays, strings and collections: the sum of all that was made, also if it is garbage by now | The same on each run, but not the real number of bytes; exact only with a separate heap |
| Compiling | 5 s; 64 KB source; tree depth 200; 1 MB for a folded constant | The sizes before and during, the time on a thread of its own | Sizes yes, time no |

**What a step is worth:** an operation on a collection charges so many steps that none stands for more than a microsecond, measured with large inputs. An
element that is read or compared is one step, 64 that are only moved in memory are one. Measured, most steps take below 0.1 µs. The
[collections plan](../../plans/2026-12-29-sandbox-collections.md) has the table and the one known exception.

The numbers are starting values, to be measured. Every policy has limits. Data without a fixed order, such as `Set.of`, can
give another number of steps in another JVM.

**A host member needs room on the stack.** A script could go deep and then call one, so that the overflow happens in the host's code
and leaves its objects half changed. So calls to host members have a lower depth limit than the script itself, 200 to start with.
Behind a boundary they run on the host's own stack.

**What no limit can stop** is a host member that takes long. It has to be written with care. And if the stack overflows just while
the JVM initialises a class of the host or the JDK, that class stays unusable; the depth limit makes this unlikely, not
impossible. The documentation says both.

### 8.2 Going over

The evaluation is marked as over and an internal `Error` is thrown. From then on every check throws, including the one before
each host call, so `finally { order.delete(); }` does nothing. When the evaluation ends, the mark is looked at again, so a
script cannot hide it. The host gets a `SandboxLimitException`, which is an `MVELException` and names the limit. Variables are
not written back; changes made to host objects before that remain.

### 8.3 Sessions

A budget belongs to a session on the current thread, in a plain `ThreadLocal`. Hosts do not handle sessions themselves:

- `evaluator.eval(ctx)` is one session.
- `project.invoke(..)` is one session, for `.mvel` classes (section 11).
- One inside the other: **what the inner one uses is charged to the outer one too.**

Sandboxed code checks to whom it belongs. A lambda or script object works only in the session that made it. Anywhere else,
such as on another thread or after the end, it is refused. So one script cannot spend the budget of another. This works with virtual threads. It does not work for reactive code that moves between
threads within one evaluation.

Collections of a script do not read the `ThreadLocal` at each call: each holds the meter of its session, which knows its thread and
whether it has ended. The static methods, such as `List.of`, get the session as an argument.

**What leaves is data.** Otherwise the host runs script code later just by calling `toString()` or `hashCode()`.

| Way out | Rule |
|---|---|
| Result | Values and host objects as they are. A view leaves as the host collection behind it. An iterator is refused. Collections, `Optional`, entries and arrays made by the script are copied, without shared parts, which costs steps. Their nesting is limited |
| Arguments of host members | The same, but a view for reading leaves as one that the host cannot change either, at any depth, or as a copy if the parameter is of a type that no view has. Otherwise the member could put the collection where the script may change it. A view from `readMutable` leaves as the collection itself. With `HOST_CALLBACKS` also lambdas and script objects, which work until the session ends |
| Fields written, variables written back, elements put into a `readMutable` collection | The same as for a result, but a view for reading leaves as a copy |
| Exceptions | The host gets one of MVEL's, with class name, message and place copied as text. A script's own `getMessage()` never runs in the host. An exception that a host member threw is its cause; a script cannot add causes or suppressed exceptions to it |
| Lambdas, lazy iterables, script objects | Refused |

### 8.4 Static state

If a limit is hit while a class is being initialised, the JVM marks the class as unusable for good. One script could so
break it for all later ones. The first version therefore allows only compile-time constants as static fields of scripts,
and granted host classes are initialised when the policy is first used to compile.

## 9. Environments

**All of these are provided, and an application can use several at once:** compiled rules of its own beside a process for what an
agent writes. The policy and the script stay the same.

| | Compiled, in the host | Interpreter, in the host | `GraalIsolate` | `JvmProcess` |
|---|---|---|---|---|
| Verdict on a script | The same | The same | The same, except for features it lacks | The same, except for features it lacks |
| Lacks | Nothing | Nothing | `HOST_CALLBACKS`, `DECLARE_CLASSES` | `HOST_CALLBACKS` |
| Second, independent check | Class file, restricted loader | Calls only members bound from the checked IR | The host checks each message | The host checks each message |
| Heap, host classes | Shared with the host | Shared with the host | Of its own | Of its own |
| Stops a script | At its next check | At its next check | At its next check. In its own process: at once | At once |
| Start, and 20 reads, in the trial | | 0.02 ms | 12 ms, 0.07 ms. In its own process 20 ms, 0.72 ms | 439 ms, 0.74 ms |
| Needs | Java 17 | Java 17 | JDK 22+, a native library for each platform | Java 17 |
| Best for | Speed, own rules | Scripts that run once | Many careless scripts, with a heap of its own | Hostile scripts |

`GraalIsolate` has two modes: `inProcess()` is fast, and `ownProcess()` can be killed. Its heap limit stopped one script in the
trial, but only after 8 s.

**A hostile script needs an environment that can be killed.** The trial showed why: inside the host, one long call into the JDK held
the thread of the host for 37.7 s with a limit of 2 s. Guarded members (6.3) prevent such calls in a script that keeps to the
policy, but the parser runs before any check, and a mistake in the list must not be enough to stop the host.

### 9.1 Compiled

**The class file is checked against the policy**, not against the IR. If the IR check has a mistake, a forbidden member is in
the IR as well. It covers members, types, exception handlers, constants, `invokedynamic` bootstraps and their handles,
monitors, and that there is a limit check in each loop, in each method and
lambda written in the source, and at each `new` of a script class. Allowed are granted members and the table of compiler
members, to which javac's own additions are added: bridges, `$values`, switch map classes, `StringConcatFactory`. Each is
tied to its shape: `ordinal()` only in a switch map class.

- The owner named in the class file must be a type that grants the member, or a subtype of one. Resolving it only shows which
  method that is; it never widens a grant.
- javac runs with `--release 17` and `-proc:none`. The table is tested on JDK 17, 21 and 25.
- The class file cannot show whether script or compiler wrote a call, so a call to a runtime entry point passes here.

**The restricted loader** works on types only. Sandboxed classes get a loader and package of their own. The loader finds the types that the checked class file names,
those in its signatures and stack map frames, and what the JVM needs for linking.

**javac is not for hostile source.** A short source can keep it busy for long, and it cannot be stopped from outside.

### 9.2 Interpreter in the JVM

- Members are called through handles bound from the checked IR, never looked up by name, except by the linker.
- Its `catch (Throwable)` blocks let the internal `Error` through.
- Classes that a script declares are real classes, made by `InterpretedClass`. The class file check and the restricted loader
  apply to them too.

Truffle on the same heap may make the interpreter faster, but adds no protection. It counts as this environment.

### 9.3 What can be changed, and what cannot

Good limits and good practice will change, and applications differ. So MVEL ships rules of thumb, and they can be replaced:

| | Day 0 | Changed by |
|---|---|---|
| Limits | The defaults in 8.1 | The policy; an application can set its own defaults |
| Policies | `VALUES` | Policies of the application or of a library, put together with `include` |
| Environment | The four in this section | `SandboxTransport`, an interface: how to start the other side, exchange bytes with it and kill it, and what that guarantees |
| Further rules, such as "at most three calls of `transfer`" | None | `SandboxRule`, an interface that is asked before each call of a host member |
| Audit | None | `SandboxListener` (12) |

**An extension can refuse more, never grant.**

- `SandboxEnvironment` itself is sealed, since an environment that parses and checks could leave the check out. Others plug in
  below it, with a `SandboxTransport`. MVEL keeps the messages, the host's checks and the watchdog. MVEL believes what a transport
  says it guarantees, so a transport is trusted code of the application.
- `SandboxRule` runs in the host, in every environment. It sees member, arguments and the number of calls so far, and can only refuse.
  It is set on the builder, and its name and version are part of the audit event.
- Limits can be raised, but only in the policy, where a review sees it. There is no global setting.
- **Limits are found by measuring.** `SandboxUsage.record()` is a listener that notes the highest number of steps, depth, allocation and
  time over many runs of trusted scripts, and prints limits to start from. GraalVM has the same as `sandbox.TraceLimits`.
- There is no switch for the check. The defaults have a version, which is part of `policy.fingerprint()`.

### 9.4 Without a policy

**A script without a policy costs nothing extra when it runs. This is a requirement (owner, 2026-12-29), not a goal.** Compiling adds one
test for each unit, and one reference in the builder and its parameters.

**The sandbox is in the script, not in the engine.** With a policy, the IR is changed before it runs: checks of limits, calls of
guarded members and wrapping of values are nodes of their own. Without a policy these nodes are not there. So neither the
compiled class nor the interpreter ever asks "is there a policy?".

| Where a cost could hide | How it is avoided |
|---|---|
| Compiled class | Byte for byte the same as before |
| Interpreter | No test in loops, calls or lookups, once `ClassFilter` is removed (15, step 6); today it is asked at each member. The nodes that check bring their own code, also `TruffleSafepoint.poll` in 10.5 |
| Dynamic access | Units with a policy get other nodes, which call `SandboxLinker`. The ordinary nodes are unchanged |
| Runtime: ranges, OOPath, lazy iterables, inference | Units with a policy call separate versions that charge. The ordinary classes are unchanged |
| Collections, numbers, text | Without a policy, the JDK's own |
| Errors | The internal `Error` extends a neutral class of the interpreter, which is thrown on by a `catch` clause of its own. Other errors behave as today |
| Caches | Units with a policy have a `LambdaCatalog`, a directory for persisted classes and a `ClassManager` of their own, keyed with the fingerprint. The ordinary ones are unchanged and never see them |
| Start and memory | Sandbox classes are loaded when the first policy is made. No threads, no `ThreadLocal`, no static tables before that |
| Dependencies | None new in `mvel3-core`. The boundary environments are modules of their own |

**If one application uses both,** they run on the same interpreter and runtime classes. The JVM optimises these by what it sees of all
scripts, so sandboxed scripts can influence the speed of ordinary ones, as any other script can. Compiled scripts have classes of
their own, but share the runtime. Where this matters, sandboxed scripts belong in an environment with a boundary.

## 10. Environments with a boundary

`GraalIsolate` and `JvmProcess` are used in the same way and share everything except how messages travel.

### 10.1 How they are used

```java
try (SandboxEnvironment env = JvmProcess.create(c -> c.heap("128MB").time(Duration.ofSeconds(2)).spares(1))) {
    var rule = MVEL.<Object>map().var("order", Order.class).<BigDecimal>out(BigDecimal.class)
                   .expression(fromAgent)
                   .sandbox(agentRules)
                   .environment(env)          // or GraalIsolate.inProcess(..), GraalIsolate.ownProcess(..)
                   .compile(Mode.INTERPRETED);
    BigDecimal bonus = rule.eval(Map.of("order", order));
}

SandboxPolicy agentRules = SandboxPolicy.named("agent-rules")
        .include(SandboxPolicy.VALUES)
        .allow(Order.class, m -> m.read("total"))
        .require(Guarantee.SEPARATE_HEAP, Guarantee.HARD_STOP, Guarantee.OS_CONFINED)
        .build();
```

| Guarantee | Means | Given by |
|---|---|---|
| `SEPARATE_HEAP` | The script cannot fill the heap of the host or touch its classes | All three |
| `HARD_STOP` | The host has its thread back when the time is over, except while one of its own members runs | `JvmProcess`, `GraalIsolate.ownProcess` |
| `OS_CONFINED` | No network, no files, no other programs | The same two, only if every one of these limits is set |

**A policy for hostile scripts should require all three.** `SandboxPolicy.HOSTILE` does just that, and is added with `include`, so
nobody has to remember the list.

If the policy requires what the environment does not give, `compile` fails and says what is missing. `Mode.COMPILED` fails too.
Where policy and environment both limit something, the lower limit counts. `time` is time on the clock. It covers compiling and
each run on its own, not starting the process.

### 10.2 What runs where

**The whole pipeline is behind the boundary:** parser, compiler, IR check and interpreter. The host never parses hostile source.
This works because it compiles against the description of types (6.6) and needs no classes of the host.

- **Values** are copied, and `VALUES` runs behind the boundary.
- **Host objects** stay in the host, also collections. The script holds a number for each, valid for one session.
- **Each use of a host object is a message.** The host looks up the object, **checks the grant again**, converts the arguments
  and calls. Reads of host collections come in blocks, which are forgotten at the next call to the host, so the script sees
  the same as through a view.
- **Host operators** and data accessors are host members, and are called by message too.
- **By default a process or isolate serves one script,** for all its runs. `reuse(true)` shares it between scripts of one trust domain,
  which can then forge each other's results. Scripts of two customers never share one.
- **It runs one session at a time.** `processes(n)` sets how many there are. Others wait, up to the time limit. A nested `eval` needs
  a free one, or fails at once. An evaluator keeps its source, and is compiled and checked again if its process was lost.

**The host trusts nothing that comes out:** calls, results, variables, violations, messages. It limits their number, size and
nesting itself. The verdict and the number of steps that come back are information; what protects the host is the check of
each message. **A result can be forged,** and an application has to treat it like input from the script's author.

**A message that the checked script could not have sent** means that the other side was taken over. It ends the session, kills the
process or closes the isolate, and is reported as `BOUNDARY_VIOLATION`.

**Reads cost most** for a rule that runs again and again. Properties that a checked script reads for certain can be sent along when
it starts. The host still checks each grant. They are forgotten at the first call or write.

### 10.3 The messages

One small format for both, with one reader in the host: `compile(description, limits, source)`, `verdict`, `eval`,
`call(handle, member, args)`, `answer`, `result`, `failed`.
Values are tagged: null, boolean, numbers, text, handle, list. There is no Java serialization. The reader limits the length of a
message, the nesting, the number of items, and the digits and scale of numbers before it allocates anything. This format is
the attack surface of the host, so it is fuzzed (13).

### 10.4 `JvmProcess`

An ordinary JVM with MVEL's own interpreter, started from the host's `java.home` and a class path with MVEL only. The module is
`mvel3-process`, on Java 17. Messages go over a Unix socket.

- **A watchdog in the host** kills the process, and all that it started, when the time is over. The host's thread gets a
  `SandboxLimitException` that names the limit. The next script gets a new process.
- **It starts clean:** no environment variables, no inherited files, its output discarded or capped. The socket is in a private
  directory and accepts one connection. The trial used the host's class path and an open socket, so this is still to be shown.
- **Spares:** a process takes about 0.4 s to start, so one can be started before it is needed.
- **The operating system** limits it as well: a user of its own, never root, no network, no files to write, only MVEL and the JDK
  to read, and no starting of programs. The trial did the first four on Linux as root. Files that everyone may read, and
  programs, are not solved, nor other systems and running without root. A `SandboxTransport` can use a container or another tool
  instead. If a limit cannot be set, `create` fails unless the application allows it by name, and then `OS_CONFINED` is not given.
- Killing all that the process started is complete only with a PID namespace or a container.

### 10.5 `GraalIsolate`

GraalVM Community from 25.1 has isolates and `org.graalvm.polyglot.SandboxPolicy.UNTRUSTED`. Its `MaxCPUTime` acts only when the
interpreter looks, so `inProcess` does not give `HARD_STOP`, and `ownProcess` gets the watchdog of 10.4.

**No second interpreter is needed.** The trial put MVEL's own interpreter into a thin Truffle language and built its isolate with the
published jars and plain `native-image`, on Community Edition. The interpreter needs one addition: the nodes that check
limits (9.4) also call `TruffleSafepoint.poll`.

- **What it lacks:** `DECLARE_CLASSES`. A script with a record failed, since a native image cannot define classes while it runs.
- **All reflection has to be listed when the image is built.** An array type that was not listed failed. The list is generated
  from `VALUES`; a script never needs reflection on anything else behind the boundary.
- The options for building it are GraalVM's internals, so the version is pinned.

From GraalVM's own [guide](https://www.graalvm.org/latest/security-guide/sandboxing/), read in the source of the version we tested:

- **Oracle offers this sandbox for JavaScript and WebAssembly.** MVEL as a language in it is our own work, and nobody else vouches
  for it.
- **`ownProcess` relies on `engine.IsolateMode=external`, which GraalVM calls experimental.** So `JvmProcess` is the recommended choice for
  hostile scripts.
- **One exported method carries all messages (10.3).** `UNTRUSTED` forbids host lists, maps and iterables, and we pass none.
- **Limits that must be set:** besides heap and CPU time also the stack kept free for calls to the host, the depth of the tree, the
  number of threads (1), and the size of the output.
- `MaxCPUTime` does not count waiting, and `MaxHeapMemory` does not prevent an `OutOfMemoryError`. The watchdog and the size of the isolate's heap do that.
- **Reading memory by timing (Spectre):** GraalVM protects code that it compiles while running. MVEL's interpreter is compiled in
  advance, so we cannot assume that this covers it. Scripts have no clock, which makes such an attack harder. Where secrets are in the
  host's memory, use a process of its own.
- Its rules may change with each major version, so the tests of 13 run again before an update.

- The module is `mvel3-graalvm`. JDK 22+ is accepted for it (owner, 2026-12-29). Its Java code is compiled with `release 17` like
  all others, since the `polyglot` and `truffle-api` jars are Java 17 class files.
- Tests that start an isolate are skipped below JDK 22; the Java 25 jobs in CI run them. On an older JDK the factory methods fail
  with a message that says so.
- The native library is built by a job of its own with GraalVM, and published for each platform.

## 11. `.mvel` files and projects

```java
ProjectCompilationResult result = MvelProjectCompiler.builder().sourceRoot(rules).sandbox(policy).build().compile();

SandboxedProject project = result.load();
BigDecimal bonus = (BigDecimal) project.invoke("acme.PayrollService", "bonus", employee);
```

- `invoke` makes the object, calls the method and lets the object go, in one session. Script objects do not live longer in the
  first version.
- `.environment(env)` on the project builder sends the contents of the files across. Parsing, checking and `invoke` then happen there.
  `MVELBatchCompiler` refuses an environment with a boundary.
- `load()` is the only way from a result with a policy to classes. Backends refuse such a result if called directly, and
  `MvelFileInterpreter` takes the policy from the result, not as an argument that can be null.
- Every unit is checked under the policy of the project. A file cannot name or change it. Calls between units are free.
- Mixed trust means separate projects. What one may use of the other is granted like host members.
- The packages of a sandboxed project start with a prefix that the builder sets, so they cannot pass for classes of the
  host.
- With a policy, files are read only from inside the source root, after links are resolved. Schemas count as source and have its limits.
- Schemas in the source root are script types; those of the host need `allowSchema`.
- **Caches:** a project with a policy has caches of its own (9.4). The fingerprint of the policy is part of every key in them, of the
  reuse of overloads, and of persisted classes, which are checked again when loaded. Projects with a policy share no registry or
  cache with any other.
- **Batch:** `MVELBatchCompiler.add()` refuses a rule with violations; the batch goes on.

## 12. Errors, and scripts written by models

| | Type |
|---|---|
| Refused when compiling, or by the linker | `SandboxViolationException extends MVELException`, with a list of violations |
| Over a limit | `SandboxLimitException extends MVELException`, with the limit |
| In projects | `MvelDiagnostic` with a new `Phase.SANDBOX` and codes such as `SANDBOX_MEMBER` |

- **All violations come at once,** as each round with a model costs a call. Each has code, line, column, member and the
  granted members of that type: *`order.delete()` is not available. Available on Order: `total`, `customer`, `discount =`,
  `addLine(String, int)`*.
- **The script's author learns nothing else.** Whether a class exists but is not granted, or does not exist, is told only to
  the host, which can look it up afterwards without initialising the class.
- **`policy.describe()`** prints what a script may write, in MVEL's syntax, to put into the prompt. The model is told what is
  enforced.

**Audit.** A `SandboxListener` on the builder hears of each script that is accepted or refused, and of each run that ends or hits
a limit. It gets the hash of the source, the fingerprint of the policy, the environment, the violations and the steps
used. It gets the source only if the application asks, since a script may contain personal data. It runs in the host after
the event, cannot change a verdict, and if it throws, that is reported and nothing else changes.

Steps and violations from behind a boundary are marked as reported, cut to a length and escaped.

`policy.fingerprint()` is a hash of all rules in the policy, though not of its name, including `require` and `writeVariables`, and of the versions of `VALUES`
and the defaults. So a log shows which
rules applied, and a review shows that they changed.

## 13. How it is tested

1. **One corpus, all environments.** Scripts to be accepted, with their result, and scripts to be refused with a given code.
   Verdict, result and number of steps have to be equal everywhere. Scripts that need a feature are marked with it.
2. **Every finding behind section 3**, every advisory in section 4 with an equivalent here, and every probe of the reviews is
   in it.
3. **Each kind of IR node** has a script that reaches a forbidden member only by it.
4. **Forgotten marks:** marks are removed at random. Scripts may then be refused, never accepted.
5. **Each layer alone.** With the IR check off, the class file check has to refuse each forbidden member, and the loader each
   type outside its set. What each cannot see is written down.
6. **Random programs** under a policy that grants a part of what they use. An agent records the host members really called.
7. **Limits:** scripts that go over from `finally`, a lambda, a constructor, a `sort`, a nested evaluation and a shared list.
8. **Boundary, both environments:** messages with wrong numbers, members, types, order, size and nesting are sent to the host by
   hand, and the reader is fuzzed.
9. **Cost with a policy,** with JMH: it may slow a loop over a list by 10 % at most (to be confirmed).
10. **No cost without a policy (9.4).** These fail the build:
    - class files differ from a stored set for that JDK, for the whole corpus. The set changes only in a reviewed commit;
    - in a new JVM, the corpus fails when the package of the sandbox is removed from the class path;
    - in a new JVM with `-Xint`, after warm-up, compiling or evaluating allocates more than the stored value for that JDK;
    - a class of the interpreter, the runtime, the IR or the caches refers to the sandbox, or gains a field or a branch for a policy.
      The few exceptions are in a reviewed list.

    These catch the known ways to break the rule; reviews cover the rest. Time is compared with JMH before each release, against the last
    version without a sandbox. It always varies a little, so this can only show that no difference is found.

## 14. What changes for #504 and `ClassFilter`

| #504 | Here |
|---|---|
| `allowPackage`, `denyClass`, `denyMethod` | Grants of members only |
| Limits only in the interpreter | Limits in every environment |
| Each path decides when to enforce | One check; environments add to it |
| `ClassFilter` kept as a layer over the policy | Deprecated now; removed with `SAFE_PRESET` when `SandboxPolicy` works in every mode |

## 15. Order of work

1. **Now, without the IR:** deprecate `ClassFilter` and `SAFE_PRESET`, and say in the Javadoc and `SECURITY.md` that they are not a
   security boundary. They are not hardened, since they will be removed.
2. **GraalVM trial** (`graalvm-trial-results.md`): done.
3. **Policy and description of types** (6.6), and the full list of `VALUES`: done, in `org.mvel3.sandbox`. Nothing enforces a policy yet.
4. **Expressions with the bytecode target:** source check, IR check, guarded members, wrapping, sessions and limits, the policy
   in all cache keys, violations and `describe()`. These belong together: `VALUES` is not safe without guards and limits.
5. Class file check and loader.
6. Interpreter in the JVM and javac, once they read the IR. Then `ClassFilter` and `SAFE_PRESET` are removed.
7. `.mvel` projects, with script classes; without schemas until 8.
8. Linker: dynamic access, OOPath, traits, schemas. Until then a script with a policy cannot use them.
9. The boundary: messages, then `JvmProcess`, then `GraalIsolate`.

Until 5 is done, the policy is marked as experimental.

**Later:** marking members that change something outside, with a listener that can ask a person; costs for host members;
following data from untrusted sources, as in the CaMeL paper; the Maven plugin; static state.
