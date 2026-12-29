# Sandbox Policy

**Issue:** mvel/mvel#504 (replaces its design; see section 14)
**Date:** 2026-12-29
**Status:** Draft 4, after three rounds of review. The owner's decisions are in it. `decisions.md` says what became of each finding.
Nothing here is built.
**Assumes:** javac, bytecode and interpreter are all fed from one common IR. That work is separate; section 5 lists what
the sandbox needs from it.

## 1. Summary

A script is compiled under a `SandboxPolicy`, which lists what the script may use. Everything else is refused.

- **Common:** names are looked up in a description of what the policy grants, never in the Java classes. One check, on the
  common IR, decides whether a script is accepted. Limits on steps and depth are added to the same IR. So every
  environment gives the same verdict and the same messages.
- **Specific:** each environment adds the protection that only it can give, such as a check of the class file, or a
  separate heap on GraalVM.
- **No silent difference:** an environment declares what it guarantees and which features it lacks. If that does not fit
  the policy or the script, compiling fails and says why.

## 2. Who writes the script

| Trust | Example | What is needed |
|---|---|---|
| Trusted | Rules in the application's own repository | No policy. As today |
| Careless | A model writes a rule from the application's own prompt; a business user edits one | A policy, in any environment |
| Hostile | A model that has read web pages, mail or documents from others; a public form | A policy **and** a separate heap: the GraalVM environment, or a process of the application's own |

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
| No `eval` in production agents without a safe interpreter | The policy; for hostile scripts the GraalVM environment |
| Taint tracking on generated code | Not in the first version (15, later) |
| Isolation for each session, least privilege, fail secure | Sessions (8.3), grants of members, refusal by default |
| Static scan before execution; generation separated from execution by a gate | Source check and IR check in `compile`, before anything runs (7) |
| Strict limits, restricted network and files, never as root | Limits (8). Scripts have no network or files except through granted members. For a separate process: 10.3 |
| Log and audit all generation and runs | `SandboxListener` (12) |
| Human approval for elevated runs | By the application, between `compile` and running. For single calls: 15, later |
| Allowlist under version control | A policy is written in code, and has a fingerprint (12) |

Its neighbour ASI02 is about harm done with permitted tools. **A policy does not prevent that:** a script that may call
`transfer` may call it with the wrong amount. Limits on such calls belong in the host member.

## 5. What the sandbox needs from the common IR

To be agreed with the session that does the IR work.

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
| `.read("total")` | The getter, `is` method, record component or public field, found when the policy is built |
| `.write("discount")` | The setter or public field |
| `.call("addLine", String.class, int.class)` | Exactly that signature |
| `.construct(String.class)` | That constructor |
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
  something else. Comparing with `null` is always allowed.
- Declaring a variable grants reading it from a map, list or POJO context. Variables cannot be assigned to unless the policy
  names them in `writeVariables("discount")`, and only those are written back. An undeclared property of the context does not
  exist.
- `include` adds the grants and features of another policy, not its limits.

`build()` refuses grants for members of `Class`, `ClassLoader`, `Module`, `System`, `Runtime`, `Process*`, `Thread`,
`java.lang.reflect`, `java.lang.invoke`, `java.beans`, object deserialisation, script engines and MVEL's own compiler.
`policy.warnings()` lists granted members that return or take one of these. This helps authors. Safety does not depend on
it.

### 6.3 `VALUES`

A list of members, written out and versioned with MVEL. **It is the real attack surface, so the list gets a review of its own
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

- **direct**, if its work is small and bounded, or
- **guarded:** the IR calls MVEL's version, which charges steps while it works, and limits the length of strings and the
  scale and number of digits of numbers.

**A member is guarded if it goes through elements, or calls `equals`, `hashCode`, `compareTo` or `toString` on something.** That
includes `contains`, `indexOf`, sets and maps, sorting, `repeat`, arithmetic with `BigDecimal` and `BigInteger`, and what a
script's record gets from Java. Streams charge for each element at the source: `LongStream.range(0, 5000000000L).sum()` ran for
12.7 s without any code of the script in it. A method reference charges a step for each call, like a lambda.

MVEL's own runtime (`**`, ranges, OOPath, lazy iterables, inference) charges in the same way.

### 6.4 What comes in from the host

With `read("lines")` a script could otherwise empty the list with `order.lines.clear()`. So **every value is wrapped as it
enters, by its class at run time**, whichever member returned it: results of reads and calls, variables, parameters of
lambdas, elements of collections, and what is inside an `Optional`, an entry or a stream.

- Collections and maps become unmodifiable views. A script that casts `Object` to `List` gets the view as well.
- `.readMutable("lines")` gives a view that can also be written. Elements are wrapped on the way out, and checked by the rules
  of 8.3 on the way in.
- A getter that returns `ArrayList` appears in the description as `List`.
- Arrays are copied, and storing into such a copy is refused, since the change would be lost.
- Mutable JDK objects without a view, such as `Date`, `StringBuilder` and `Iterator`, are host objects. The dates in `VALUES` are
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

A build test fails if code of the runtime that takes a member name, a `Class` or an accessor reaches `java.lang.reflect` or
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
| Allocation | 64 MB | Estimated for arrays, strings and collections | No, except with a separate heap |
| Compiling | 5 s; 64 KB source; tree depth 200; 1 MB for a folded constant | The sizes before and during, the time on a thread of its own | Sizes yes, time no |

The numbers are starting values, to be measured. Every policy has limits. Data without a fixed order, such as `Set.of`, can
give another number of steps in another JVM.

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

**What leaves is data.** Otherwise the host runs script code later just by calling `toString()` or `hashCode()`.

| Way out | Rule |
|---|---|
| Result | Values and host objects as they are. A view leaves as the host collection behind it. Collections made by the script are copied, without shared parts, which costs steps |
| Arguments of host members, fields written, variables written back, elements put into a `readMutable` collection | The same. With `HOST_CALLBACKS` also lambdas and script objects, which work until the session ends |
| Exceptions | The host gets one of MVEL's, with class name, message and place copied as text. A script's own `getMessage()` never runs in the host. An exception that a host member threw is its cause; a script cannot add causes or suppressed exceptions to it |
| Lambdas, lazy iterables, script objects | Refused |

### 8.4 Static state

If a limit is hit while a class is being initialised, the JVM marks the class as unusable for good. One script could so
break it for all later ones. The first version therefore allows only compile-time constants as static fields of scripts,
and granted host classes are initialised when the policy is first used to compile.

## 9. Environments

| | Compiled (javac, bytecode) | Interpreter in the JVM | Interpreter on GraalVM |
|---|---|---|---|
| Verdict on a script | The same | The same | The same, except for features it lacks |
| Lacks | Nothing | Nothing | `HOST_CALLBACKS`; others until solved (10.3) |
| Second, independent check | Class file, restricted loader | Calls only members bound from the checked IR | The host checks each call that comes out of the isolate |
| Stopping a script | At its next check | At its next check | At its next check. Only an environment in a process of its own can stop one long call into the JDK, by killing the process |
| Memory | Estimate | Estimate | Limit on the heap. GraalVM calls it soft |
| Host classes | In the same JVM | In the same JVM | Not there |
| Cost | Fastest to run | No compile step | Slower access to host objects; JDK 22+ |
| Meant for | Trusted, careless | Trusted, careless | Not for hostile scripts inside the host's process (trial) |

**For hostile scripts** the trial recommends a fourth environment, an ordinary JVM as a separate process: see
`graalvm-trial-results.md`. The owner has not decided yet. If accepted, it takes the place of GraalVM in section 10, and
`HARD_STOP` means a process that can be killed.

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
| Environment | Those in this section | `SandboxEnvironment`, an interface: what it guarantees, which features it lacks, how it runs a checked script |
| Further rules, such as "at most three calls of `transfer`" | None | `SandboxRule`, an interface that sees the checked elements of a script and can add violations |
| Audit | None | `SandboxListener` (12) |

**An extension can refuse more, never less.** A rule cannot accept what the policy does not grant, and there is no switch for
the check itself. An environment of someone else is trusted code of the application: MVEL believes what it says it
guarantees, and the documentation says so. The defaults have a version, which is part of `policy.fingerprint()`, so an update
that changes them shows in the log.

## 10. Interpreter on GraalVM

### 10.1 How it is used

```java
try (GraalIsolate isolate = GraalIsolate.create(limits -> limits.heap("128MB").cpuTime(Duration.ofSeconds(2)))) {
    var rule = MVEL.<Object>map().var("order", Order.class).<BigDecimal>out(BigDecimal.class)
                   .expression(fromAgent)
                   .sandbox(agentRules)
                   .environment(isolate)
                   .compile(Mode.INTERPRETED);
}

SandboxPolicy agentRules = SandboxPolicy.named("agent-rules")
        .include(SandboxPolicy.VALUES)
        .allow(Order.class, m -> m.read("total"))
        .require(Guarantee.SEPARATE_HEAP, Guarantee.HARD_STOP)
        .build();
```

`require` names what an environment has to guarantee: `SEPARATE_HEAP` or `HARD_STOP`. In another environment `compile` fails
and says what is missing. `Mode.COMPILED` with an isolate fails too. Where policy and isolate both limit something, the
lower limit counts.

### 10.2 What runs where

**The whole pipeline is in the isolate:** parser, compiler, IR check and interpreter. The host never parses hostile source. This
works because the isolate compiles against the description of types (6.6) and needs no host classes.

- **Values** are copied into the isolate, and `VALUES` runs there.
- **Host objects** stay outside, also collections. The script holds a number for each, valid for one session.
- **Each use of a host object is a message.** The host looks up the object, **checks the grant again**, converts the arguments
  and calls. Reads of host collections come in blocks, which are forgotten at the next call to the host, so the script sees
  the same as through a view.
- **Host operators** and data accessors are host members, and are called by message too.
- One isolate serves one trust domain. Scripts of two customers do not share one.

**The host trusts nothing that comes out:** calls, results, variables, violations, messages. It limits their number, size and
nesting itself. The verdict and the number of steps that an isolate reports are information; what protects the host is the
check of each message.

Every use of a host object crosses the boundary, so rules that read many properties are slower here. How much has to be
measured.

### 10.3 What is not known yet

GraalVM's documentation describes this for JavaScript, Python and Wasm:

- Isolates exist ready-made for those three only. A language of one's own can declare GraalVM's own
  `org.graalvm.polyglot.SandboxPolicy.UNTRUSTED`. No documentation was found on building its isolate, but GraalVM's own
  build has a general function for it, and the parts it uses are in the Community download.
- Oracle GraalVM has it, and from 25.1 Community Edition too. Isolates need JDK 22.
- GraalVM's `ISOLATED` is meant for trusted code with bugs, and only `UNTRUSTED` for untrusted code. A separate process for
  the isolate exists as an experimental feature.

**The trial has been run: `graalvm-trial-results.md`.** What follows is what was asked before it (`docs/plans/2026-12-29-graalvm-isolate-trial.md`), with MVEL's parser and type solver, and a Truffle interpreter for a handful of IR nodes:

| Question | If not |
|---|---|
| Can an isolate be built for a language of our own, on Community Edition? | Take the second route |
| Does it run under `UNTRUSTED`, with heap and CPU limits that stop a script? | Take the second route |
| Do ANTLR, the JavaParser solver and MVEL's runtime work in a native image? | Take the second route |
| How are classes, records and lambdas of a script represented? Today the interpreter defines real classes and proxies while running, which a native image normally cannot | The environment lacks `DECLARE_CLASSES` |
| Does a CPU limit also stop one long call into the JDK, or the parser? Section 9 assumes it | The external isolate, or the second route |
| What does one message to the host cost? | Larger blocks, or reading granted properties in advance |

**Second route:** an ordinary JVM as a separate process, with limits by the operating system, and the same messages over a socket.
It needs neither Truffle nor a native image, can define classes, and separates more strongly. It starts more slowly, and each
message costs more. 10.1 and 10.2 are the same for both, apart from the name `GraalIsolate`. The process runs as a user
of its own, never as root, without network and with no files to write. A native image would then be an
optimisation of the start-up time.

### 10.4 Building it

`mvel3-graalvm` is a module of its own. JDK 22+ is accepted for it (owner, 2026-12-29); MVEL stays on Java 17.

- **Its Java code is compiled with `release 17`** like all other modules, so Maven has one Java version. The
  `polyglot` and `truffle-api` jars of 25.6.5.1 are Java 17 class files. The isolate artifact needs 22 at run time.
- Tests that start an isolate are skipped below JDK 22. The Java 25 jobs in CI run them. `GraalIsolate.create` fails on an
  older JDK with a message that says so.
- The native image is built by a job of its own with GraalVM, and published for each platform.

## 11. `.mvel` files and projects

```java
ProjectCompilationResult result = MvelProjectCompiler.builder().sourceRoot(rules).sandbox(policy).build().compile();

SandboxedProject project = result.load();
BigDecimal bonus = (BigDecimal) project.invoke("acme.PayrollService", "bonus", employee);
```

- `invoke` makes the object, calls the method and lets the object go, in one session. Script objects do not live longer in the
  first version.
- `load()` is the only way from a result with a policy to classes. Backends refuse such a result if called directly, and
  `MvelFileInterpreter` takes the policy from the result, not as an argument that can be null.
- Every unit is checked under the policy of the project. A file cannot name or change it. Calls between units are free.
- Mixed trust means separate projects. What one may use of the other is granted like host members.
- The packages of a sandboxed project start with a prefix that the builder sets, so they cannot pass for classes of the
  host.
- Files are read only from inside the source root, after links are resolved. Schemas count as source and have its limits.
- Schemas in the source root are script types; those of the host need `allowSchema`.
- **Caches:** the fingerprint of the policy is part of `LambdaKey`, of the reuse of overloads in `LambdaCatalog`, of
  `ClassManager`, which is keyed by name alone, and of persisted classes, which are checked again when loaded.
  No registry or cache is shared between projects.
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

`policy.fingerprint()` is a hash of all grants, features and limits, and of the version of `VALUES`. So a log shows which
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
8. **Isolate:** messages with wrong numbers, members, types, order, size and nesting are sent to the host by hand.
9. **Cost,** with JMH: a policy may slow a loop over a list by 10 % at most (to be confirmed). Without a policy, class files
   stay the same, byte for byte.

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
2. **GraalVM trial** (10.3): done.
3. **Policy and description of types** (6.6), and the full list of `VALUES`, reviewed on its own.
4. **Expressions with the bytecode target:** source check, IR check, guarded members, wrapping, sessions and limits, the policy
   in all cache keys, violations and `describe()`. These belong together: `VALUES` is not safe without guards and limits.
5. Class file check and loader.
6. Interpreter in the JVM and javac, once they read the IR. Then `ClassFilter` and `SAFE_PRESET` are removed.
7. `.mvel` projects, with script classes; without schemas until 8.
8. Linker: dynamic access, OOPath, traits, schemas. Until then a script with a policy cannot use them.
9. GraalVM environment.

Until 5 is done, the policy is marked as experimental.

**Later:** marking members that change something outside, with a listener that can ask a person; costs for host members;
following data from untrusted sources, as in the CaMeL paper; the Maven plugin; static state.
