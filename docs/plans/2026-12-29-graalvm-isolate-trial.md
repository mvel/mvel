# GraalVM Isolate Trial Plan

**Focal issue:** #504. **Design:** `docs/specs/issue-504-sandbox-policy/2026-12-29-sandbox-policy-design.md`, section 10.

**Goal:** find out which environments can hold a hostile script, and which one is the default on day 0: a GraalVM isolate, or an
ordinary JVM as a separate process. Environments are pluggable (design, 9.3), so this picks a default and does not close a door.
The code is thrown away: it stays outside the Maven build and is not merged.

**Not needed:** the common IR and `SandboxPolicy`. The trial uses today's parser and interpreter.

**Status:** revised after a review and the owner's remark that limits and rules evolve and are tuned by users.

## Candidates

| | What it is | Who can stop it |
|---|---|---|
| **A. Internal isolate** | GraalVM isolate inside the host's process | Only GraalVM's own limits |
| **B. External isolate** | The same, as a process that GraalVM starts | GraalVM's limits, and our watchdog, which kills the process |
| **C. JVM process** | An ordinary JVM with MVEL's own interpreter (the "second route") | Our watchdog |

The watchdog is the same for B and C: CPU limit plus 1 s on the clock, then the process is killed and the host reports the limit.

## What is known already

GraalVM Community 25.6.5.1, and `oracle/graal` at `db58d65`, the commit it was built from.

| Fact | Seen in |
|---|---|
| Community has isolates, the limits, and `SandboxPolicy.UNTRUSTED` since 25.1.3 | `sdk/CHANGELOG.md`, GR-73792 |
| Community publishes ready isolates, such as `js-isolate-linux-amd64-community`, with a launcher for running it as a process | The jar on Maven Central |
| GraalVM builds isolates with a function that takes any language id. It runs `native-image` with `PolyglotIsolateGuestFeature`, which is in the Community download | `truffle/mx.truffle/mx_truffle.py`; the download |
| **`MaxCPUTime` acts only at Truffle's safepoints.** A long call into the JDK has none | `SandboxTimeLimitChecker.java`, `TruffleSafepoint.java` |
| GraalVM does not kill an external isolate itself | `ProcessIsolate.java` |
| A language has to declare `UNTRUSTED`. SimpleLanguage does not | `SLLanguage.java`, `PolyglotLanguage.java` |
| `UNTRUSTED` forbids the script to reach host lists, maps and arrays | `HostAccess.java` |
| The `polyglot` and `truffle-api` jars are Java 17 class files, so `mvel3-graalvm` can compile with `release 17` | The jars |

**Not known:** whether an isolate can be built for a language outside GraalVM's own build. No documentation was found.

## Steps

The cheapest step that can rule out a candidate comes first.

1. **Can the isolates be stopped?** With the published JavaScript isolate, as the question is about GraalVM, not MVEL. A and B run
   `while (true) {}`, then one `BigInt` operation that takes more than 10 s without a limit. For B the watchdog kills the process
   during that operation: what does the host see, and does a new isolate start? If A does not stop, it is out.
2. **A minimal C:** a JVM process with today's parser and interpreter, a heap limit, the watchdog, and one message,
   `call(handle, member, args)`, over a Unix socket. The host looks up the handle and checks a hand-written list of grants.
   All attacks, and its times.
3. **Report to the owner.** C needs no second interpreter. Step 4 is worth doing only if C is too slow for the intended use.
4. **An isolate for MVEL,** only if needed: first SimpleLanguage from source, with `UNTRUSTED` added, built with plain
   `native-image`; then a small `MvelLanguage` with what the attacks need; then MVEL's parser and solver in a native image. The
   same attacks and times.

## Attacks

| Attack | Why |
|---|---|
| `while (true) {}` | The easy case |
| `new BigDecimal("1E+100000000").toBigInteger()`, with 1 GB of heap and a CPU limit of 2 s | **Most important:** one long call into the JDK. Running out of memory does not count as stopped by the time limit |
| Source that keeps the parser busy | The same, before any script code runs |
| Lists doubled until memory is full; one very large array | Memory |
| Deep recursion; 100,000 nested parentheses in the source | The stack, also in the parser |
| Wrong handles, members and types; a million calls; an answer of 1 GB; deep nesting; broken messages | What the host accepts |

**Passed** means all of these, in 5 runs out of 5:

- within the limit plus 2 s, the calling thread of the host has an error from which our code can name the limit
- no thread and no process is left over, and the host's own memory stays under a fixed bound
- a correct script runs afterwards, in a new isolate or process if the old one died; which it was is recorded

For the product, B and C also get limits of the operating system: a user of their own, no network, no files to write. The
trial checks which of them can be set here, and says so.

## Times

Reported for each candidate that passes, beside the interpreter in the same JVM. Median and spread of at least 20 runs: the
first result from a new isolate or process, and from a warm one; one read on a host object, and a rule with 20 such reads;
memory for each; and the time from reaching the limit until the script has stopped.

**There is no pass or fail for speed.** Rule of thumb: a rule with 20 reads in 5 ms and a first result in 1 s seem usable.

## What follows from it

1. A candidate that fails an attack is not offered for hostile scripts, C too. If all fail, none is.
2. An isolate has to be buildable by us with Community Edition and published artifacts, without a patched GraalVM.
3. If C passes and its times are good enough for the owner, it is the default on day 0, as it runs MVEL's own interpreter unchanged.

## What comes out

`docs/specs/issue-504-sandbox-policy/graalvm-trial-results.md` with exact versions, commands and tables; the default in
`decisions.md` (D6); and sections 9 and 10 of the design corrected to what was seen.

## Risks

- GraalVM's options for isolates of other languages are internal and can change in any release.
- The external isolate is called experimental in GraalVM's documentation.
- Passing these attacks does not prove that the sandbox is safe. It shows that it does not fail at the obvious ones.
