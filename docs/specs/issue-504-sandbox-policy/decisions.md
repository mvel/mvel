# Decisions

## D1: The policy is checked on the common IR
**Alternatives:** the parse tree (does not say which member `order.total` is); each target by itself (today: two answers).
**Trade-off:** depends on the IR work, and on marks set in the rewriter. A missing mark refuses.

## D2: Grants of members, nothing else
**Alternatives:** packages and deny rules (#504). A list of forbidden things is never complete.
**Trade-off:** more to write. `VALUES` and `describe()` make up for part of it.

## D3: The class file is checked against the policy
Draft 1 compared it with the IR. Two reviewers showed that this repeats a mistake of the IR check.
**Trade-off:** a table of what compilers add, to be kept for each JDK.

## D4: Environments declare guarantees, policies require them
The interpreter runs in the JVM or on GraalVM, each with what it does best (owner, 2026-12-29).
**Alternatives:** the lowest common level (wastes GraalVM); choosing silently (weaker protection without notice).

## D5: The whole pipeline runs in the isolate
**Alternatives:** compile in the host and send IR. The host would then parse hostile source.
**Trade-off:** types have to come from a description.

## D6: Both a JVM process and a GraalVM isolate
From the owner, 2026-12-29: both are needed, and an application picks. They share policy, messages and API.
**From the trial** (`graalvm-trial-results.md`): an isolate inside the host cannot be stopped during a long JDK call, so it does not give
`HARD_STOP`. Everything in a process of its own does.
**Trade-off:** two carriers to build and test. The messages and the host's checks exist once.

## D7: What leaves an evaluation is data
**Trade-off:** lazy results have to be consumed by the script.

## D8: Names are looked up in the policy's description of types, not in classes
**Alternatives:** resolve against classes, then check. The linker and the isolate, which see only grants, would then choose
other overloads than the compiler.
**Trade-off:** a policy can change which overload a call means. It is the same one everywhere, and `describe()` shows it.

## D9: The optional GraalVM module may need JDK 22+
Accepted by the owner, 2026-12-29. Compiled with `release 17` if the trial shows that this works, to keep Maven simple.

## D10: `==` on a host type needs a grant
**Alternative:** compare identity without one. A rule would take the wrong branch without a message, and a later grant would
change what existing scripts mean.

## D11: `ClassFilter` is removed
Accepted by the owner, 2026-12-29. It goes with `SAFE_PRESET` once `SandboxPolicy` works in every mode. Until then it is
deprecated, not hardened.
**Alternative:** keep it as a layer over the policy (#504). A function cannot be turned into data.

## D12: Scripts get read-only views of host collections
Accepted by the owner, 2026-12-29. `readMutable` gives a view that can be written.
**Alternative:** the collection itself. Reading a list would then allow changing it.

## D13: Audit listener and policy fingerprint (proposed)
From reading OWASP ASI05, which asks to log generation and runs. Not yet confirmed by the owner.
**Alternative:** leave logging to the application. It does not see steps, limits or which policy applied.

## D14: Limits, rules and environments are pluggable
From the owner, 2026-12-29: they will evolve, users will tune them, and day 0 needs rules of thumb. **Fixed:** an extension can refuse more, never grant, and limits are raised only in the policy.

## D15: No cost without a policy

**Decided by the owner, 2026-12-29.** The sandbox is a change to the script's IR, not a mode of the engine (9.4). It is tested by what is
exact: class files, a run without the sandbox's classes, allocated bytes, references between classes.

**Reviewed once.** The review corrected three things: the caches need to be separate, not only their keys, since `LambdaCatalog` compares the
body of a lambda and not its key; MVEL's runtime needs separate versions that charge; and scripts with and without a policy in one JVM do
influence each other through the JIT compiler. The corrections themselves have not been reviewed.

**Rejected:** a field `policy` that is null, looked at while running. It is cheap, but not free, and spreads through the engine, as
`ClassFilter` did.

## Not pursued: WebAssembly as a target of the IR

**Decided by the owner, 2026-12-29.** Nothing in the design or the IR depends on it. What was found is kept here.

IR → WebAssembly, run by a runtime in the JVM. A module can reach only its own memory and the functions it is given, so "an ungranted
member does not exist" would hold for the machine code as well, not only for our check.

**Tried** with Endive 1.3.1, a runtime in plain Java (class files for Java 11, successor of Chicory), on JDK 21, with modules written by
hand, one run each: an endless loop ended when its thread was interrupted after 2 s, interpreted and compiled to bytecode. Endless recursion
ended in an exception. `memory.grow` stopped at the limit. 10 million loop turns took about 1.2 s interpreted and 11 to 51 ms compiled.

**What it could give:** a hard stop and a memory limit within the host's own process, on any JVM. No other environment here has that.
GraalVM also publishes `wasm-isolate-community`, and WebAssembly is a language that it supports in its sandbox, unlike MVEL.

**What is missing:** strings, `BigDecimal`, dates and collections do not exist there. `VALUES` would have to be compiled to WebAssembly,
for example with TeaVM, which is not tried. Rule 2 of the values list (collections as MVEL's own code) is a step towards it. If values
stayed in the host, each operation would be a call to the host, and the long JDK calls would be back. Memory
that WebAssembly's garbage collection hands out seems to be on the host's heap in Endive, outside the memory limit (from its class names, not tested).

## From GraalVM's guide to sandboxing (2026-12-29, not yet reviewed)

Added to the design: `SandboxUsage.record()` to find limits, `SandboxPolicy.HOSTILE`, stack kept free for host members, and the limits of
`GraalIsolate` in 10.5. Kept different: GraalVM does not extend an export to overriding methods. A grant does (6.2), since the
script would otherwise depend on which subclass it gets.

## Review of draft 5

No blockers. Nine major findings, all taken over: environments are sealed and transports plug in below them; `SandboxRule` runs in
the host before each call; `HARD_STOP` does not cover host members; a message that breaks the rules ends the process; one process
for each script; concurrency and nesting; projects behind the boundary; `OS_CONFINED`; a clean start of the process.

## Review of draft 3

No blockers. Mutable views for `readMutable`, how views leave, mutable JDK objects, owners in the class file check, charging of
constructors, writable variables, `==`, and the second route are in draft 4 as the reviewer proposed. The list of `VALUES`
still needs its own review.

## Review of draft 2

| Finding | In draft 3 |
|---|---|
| **B1:** syntax calls host members without a grant | 6.2, 7.2 |
| **B2:** `VALUES` on interfaces opens every host class | 6.2, 6.3 |
| **B3:** host collections and arrays can be changed | 6.4, wrapping of all that enters |
| **B4:** loops inside the JDK are not charged | 6.3 |
| **B5:** the isolate cannot do all that the JVM can | 6.5, 9, 10.2, 10.3: declared features |
| M1: overloads differ by environment | 6.6, 5.10 |
| M2: the host trusted what the isolate reports | 10.2 |
| M3: exceptions, fields and write-back as ways out | 8.3 |
| M4: check in constructors cannot be built | 7.4 |
| M5: contexts | 6.2 |
| M6: looking up names in classes | 6.6 |
| M7: order of work | 15 |
| M8: `==` differs between modes today | 5.11 |
| Cut: `SEPARATE_PROCESS`, comparison with the IR, `unlimited()`, `project.call` | Done |
| Cut: `.mvel` projects and traits from version 1 | Not cut, since #504 now has to cover them. They come after expressions |

## D16: What the policy step settled

Agreed by the owner on 2026-12-29, with the [plan](../../plans/2026-12-29-sandbox-policy.md):

1. **A property with two candidates** (a public field and a getter, or `isActive()` and `getActive()`) makes `build()` fail. The modes read such a property
   differently today, so a silent choice would change what some script means. `readFrom` and `writeTo` name the member.
2. **Members of `VALUES` and of their supertypes cannot be granted,** since they would not be charged.
3. **Never granted:** also `getClass`, `wait`, `notify`, `Unsafe`, and every type that extends a forbidden one.
4. **The name is not part of the fingerprint.**
5. **`build()` reports all mistakes at once.**
6. **`constant("OPEN")`** grants enum constants and static final fields.

## D17: `==` uses `equals` in all modes

Decided by the owner, 2026-12-29. Today compiled scripts compare objects of `Comparable` classes of the application with `compareTo`, interpreted ones with `equals`. In future both use
`equals`; `<`, `<=`, `>` and `>=` go on using `compareTo`. Numbers, texts and `BigDecimal` keep MVEL's own rules. Done with the refactoring of the IR.

## D18: Collections of a script

Agreed by the owner, 2026-12-29; the [plan](../../plans/2026-12-29-sandbox-collections.md) has the reasons. Where the design and the values list say otherwise, this holds until they are changed (step 10 of the plan).

1. MVEL's own classes behind `List`, `Map` and so on, not subclasses of `HashMap` and `ArrayList`.
2. In a map or set of the host, a script can change only entries whose keys are `String`, `Integer`, `Long`, `UUID` or enum constants, all of one class, and only if it is a standard one of the JDK.
3. The limit of memory counts all that a script made, also what is garbage by now.

## Reviews of draft 1

| Finding | In draft 2 |
|---|---|
| **Security B1, B2:** members named while the script runs | 5.4, 7.3 |
| **Security B3:** exponential work in one granted call | 6.3, guarded members |
| **Security B4, feasibility B1:** class file check is circular | 9.1, 13.5 |
| **Feasibility B2, security M10:** calls that the compiler adds | 7.2, table of compiler members |
| **Feasibility B3, security M7:** constructors and static initialisers | 7.4, 8.4 |
| **API 1:** the example was refused by its own policy | 6.1, 6.5 |
| **API 2, 3:** no grant for types, constructors, operators, schemas | 6.2 |
| **API 4, 5:** sessions undefined, no way to load a project | 8.3, 11 |
| Security M1: a read grant allowed changes | 6.4 |
| Security M2: compiling has no budget | 7.1, 8.1, 9.1 |
| Security M3 to M6: nested budgets, foreign sessions, results, effects after the limit | 8.2, 8.3 |
| Security M8: state shared between projects | 7.3, 11 |
| Security M9: approval by a person | Deferred with the listener |
| Feasibility M1, M2, M11: marks and what the IR needs | 5 |
| Feasibility M3, M4: javac's additions, types the loader needs | 9.1 |
| Feasibility M5, API: costs as functions | Cut; guarded members instead |
| Feasibility M6: fallback is a global switch | 5.8 |
| Feasibility M8, M9: who opens the session; interpreter defines classes | 8.3, 9.2 |
| Feasibility M10: equal steps on every machine | 8.1, claim reduced |
| API 6 to 13: default limits, write-back, errors, positions, signatures, batch, imports | 6.2, 8.1, 8.2, 11, 12 |
| API 14: Maven plugin cannot take a policy | Deferred |
| API, cut or defer: `@MvelExport`, features for loops and lambdas, `allowUnsafe`, effects | Done |
