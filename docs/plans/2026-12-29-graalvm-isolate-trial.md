# GraalVM Isolate Trial Plan

**Focal issue:** #504. **Design:** `docs/specs/issue-504-sandbox-policy/2026-12-29-sandbox-policy-design.md`, section 10.

**Goal:** decide how hostile scripts run: in a GraalVM isolate, or in an ordinary JVM as a separate process.
The result is a decision with numbers. The code is thrown away: it stays outside the Maven build and is not merged.

**Not needed:** the common IR and `SandboxPolicy`. The trial uses today's parser and a hand-written interpreter.

## What is known already

Checked on 2026-12-29 with GraalVM Community 25.6.5.1 and `oracle/graal` at `0cad82b8`.

| Fact | Seen in |
|---|---|
| Community has isolates, the limits, and `SandboxPolicy.UNTRUSTED` since 25.1.3 | `sdk/CHANGELOG.md`, GR-73792 |
| Community publishes ready isolates, such as `js-isolate-linux-amd64-community`: a native library of 144 MB, and a launcher for running it as a process | The jar on Maven Central |
| GraalVM builds isolates with a function that takes any language id: `register_polyglot_isolate_distributions`. Wasm uses it | `truffle/mx.truffle/mx_truffle.py` |
| What it runs is `native-image` with `PolyglotIsolateGuestFeature` and a few options. That class and `native-image` are in the Community download | The same file; the download |
| `engine.IsolateLibrary=/path` loads an isolate from a file, "for testing purposes only" | `PolyglotIsolateHostSupport.java` |
| The `polyglot` and `truffle-api` jars are Java 17 class files, so `mvel3-graalvm` can compile with `release 17` | The jars |

**Not known:** whether this works for a language outside GraalVM's own build. No documentation was found that describes it.

## Steps

Steps 1 and 3 do not depend on each other.

### 1. A language that is not ours

- [ ] **Control:** run `js-isolate-community` from Maven under `UNTRUSTED`, internal and external. It shows that machine and limits work.
- [ ] **SimpleLanguage as an isolate,** built with plain `native-image` and the options from `mx_truffle.py`, loaded with `engine.IsolateLibrary`.
- [ ] If that fails, the same with GraalVM's build tool `mx`.

**Stop** if neither works: go to step 5 with the second route only.

### 2. A small MVEL language

- [ ] `MvelLanguage` with literals, variables, arithmetic, comparison, `if`, `while`, lists, one read and one call on a host object.
- [ ] The host exports exactly one method, `call(handle, member, args)`. It looks up the handle, checks a hand-written list of
      grants, and converts. Nothing else of the host can be reached.
- [ ] It runs under `UNTRUSTED`, not a weaker policy.

### 3. MVEL's front end in a native image

- [ ] The ANTLR parser parses the scripts of the core TCK, with the same trees as in the JVM.
- [ ] The JavaParser solver resolves types from a description, without `Class` objects of the host.
- [ ] List what fails because of `defineClass`, `Proxy` or `Class.forName`, for lambdas, script records and script classes.

### 4. Attacks

Each one runs in the internal isolate, the external isolate and the second route. **Passed** means that the host goes on, gets an
error that names the limit, and can run the next script.

| Attack | Why |
|---|---|
| `while (true) {}` | The easy case |
| `new BigDecimal("1E+100000000").toBigInteger()` | **Most important.** One long call into the JDK. A limit that waits for the interpreter's next check cannot stop it. The design promises that an isolate does (section 9) |
| Source that keeps the parser or solver busy | The same, before any script code runs |
| Lists doubled until memory is full; one very large array | The heap limit is documented as soft |
| Deep recursion in the script, and 100,000 nested parentheses in the source | The stack, also in the parser |
| Wrong handles, members and types; a million calls; an answer of 1 GB; deep nesting | What the host accepts |

### 5. Numbers

For the internal isolate, the external isolate, the second route, and the JVM interpreter as the baseline:

- time until the first result, for a new isolate or process and for a warm one
- one read on a host object, and a rule with 20 such reads
- memory for each isolate or process, and size of the artifact
- time from the limit being reached until the script has stopped

Each number is the median of at least 20 runs, given with machine, versions and spread. For the second route a bare JVM process
with the same `call` over a Unix socket is enough.

## How it is decided

Written down before the first run. The numbers in 3 and 4 are proposals for the owner to confirm.

1. **An isolate has to pass every attack.** If only the external one does, the internal one is not offered for hostile scripts.
   If neither does, the second route is taken, whatever its speed.
2. **It has to be buildable by us** with Community Edition, from published artifacts, with a script that runs in CI. If it only works
   with a patched GraalVM, the second route is taken.
3. **A rule with 20 reads takes less than 5 ms** in a warm isolate. If not, reads are sent in blocks and it is measured once more.
4. **The first result takes less than 1 s** in a new isolate.
5. If isolate and second route both pass, **the isolate has to be clearly better in 3 or 4** to be worth a second
   interpreter in Truffle. Otherwise the second route is taken, since it runs MVEL's own interpreter unchanged.
6. If script classes do not work in the native image, that alone does not rule it out: the environment lacks `DECLARE_CLASSES`.

## What comes out

- `docs/specs/issue-504-sandbox-policy/graalvm-trial-results.md`: what ran, exact versions and commands, the tables, what failed.
- The decision in `decisions.md` (D6), and sections 9 and 10 of the design corrected to what was seen.

## Risks

- GraalVM's options for this are internal, and `engine.IsolateLibrary` is for testing. They can change in any release, and
  isolates changed in 25.6 and 25.7. The version is pinned, and what it costs to follow is part of the result.
- The external isolate is called experimental in GraalVM's documentation.
- Passing these attacks does not prove that the sandbox is safe. It shows that it does not fail at the obvious ones.
