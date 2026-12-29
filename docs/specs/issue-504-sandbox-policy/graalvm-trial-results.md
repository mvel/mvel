# GraalVM Trial: Results

Run on 2026-12-29, after `docs/plans/2026-12-29-graalvm-isolate-trial.md` (steps 1, 2 and 4). Issue #504.

**In short:** both environments work with MVEL's own interpreter. Use an ordinary JVM process for hostile scripts on day 0. It passed every attack. An isolate inside the host's
process cannot be stopped during a long JDK call, and an isolate in a process of its own was not faster at reading host objects.

## Can it be stopped?

One `BigInt` operation that takes 34.5 s without a limit, and an endless loop. CPU limit 2 s, `SandboxPolicy.UNTRUSTED`, JavaScript.

| | Endless loop | One long operation |
|---|---|---|
| **A. Internal isolate** | Stopped after 2.0 s (1 run) | **Not stopped.** Came back after 37.7 s, when the operation was over (1 run) |
| **B. External isolate,** GraalVM's limit only | Stopped after 2.0 s (1 run) | **Not stopped.** 40.2 s (1 run) |
| **B. External isolate,** with our watchdog | Not run | Stopped after 3.0 to 3.1 s, 5 of 5. A new isolate then answered in 14 to 32 ms |

GraalVM reports the right error in all cases, only too late. **A does not give `HARD_STOP`;** it is kept for careless scripts (D6). After a kill, B's error says that the connection was
lost, so our code has to name the limit itself.

## C, the JVM process, under attack

Today's parser and interpreter in a JVM with a 1 GB heap, a watchdog at 3 s, a Unix socket, and a hand-written list of grants in the
host. 33 attacks, each run 5 times. **All passed all 5 runs.** After each one a correct script ran, no process was left over, a member that was
not granted was never called, and the host's heap was at 6 MB.

| Attack by a script | Ended by | Longest |
|---|---|---|
| Endless loop; `new BigDecimal("1E+100000000").toBigInteger()`; sum of 400,000 terms; 3,000 nested `<`; 100,000 nested parentheses | Watchdog | 3.03 s |
| List doubled without end | Memory, or the watchdog | 3.05 s |
| Array of 2 billion `long` | Memory | 0.15 s |
| Endless recursion | Stack | 0.42 s |
| Result of 268 million characters; result with 100 levels | Limits on messages | 1.44 s |
| A million rounds of reading host objects | Limit of 100,000 messages, or the watchdog | 3.01 s |
| A member that is not granted | Refused, the script gets an error | |

The other 21 attacks replace the process by one that ignores MVEL and sends what it likes: wrong handles, members and arguments;
frames with a wrong, negative or huge length; unknown types; 100,000 levels of nesting; a number with a huge scale; endless
messages, also without reading the answers; silence; half a message; exit; a child process; and a forged result. The host refused
them or killed the process, in 3.01 s at most. **The forged result was accepted,** as expected: the host cannot tell. It must not
trust what comes out.

6 of the script attacks and 10 of the others were run once more with limits of the operating system (`unshare`, `prlimit`,
`setpriv`), and passed. A probe under the same limits ran as `nobody`, could not reach a port of the host, could not write a file, and
saw no other process.

## Times

Median, with the 5th and 95th percentile. n = 20 for "new", 200 for "new script", 2,000 for the rest.

| | New, first result | New script, 20 reads | Known script, 1 read | Known script, 20 reads |
|---|---|---|---|---|
| Interpreter in the host's JVM | | 1.6 ms (1.6 to 2.0) | 0.003 ms | 0.017 ms (0.014 to 0.027) |
| A. Internal isolate, JavaScript | 7 ms (6 to 11) | | 0.008 ms | 0.038 ms (0.030 to 0.055) |
| B. External isolate, JavaScript | 16 ms (14 to 23) | | 0.086 ms | 0.84 ms (0.66 to 1.35) |
| **C. JVM process, MVEL** | **439 ms** (406 to 528) | **2.1 ms** (1.9 to 4.2) | **0.027 ms** | **0.74 ms** (0.64 to 1.12) |

Memory of the process: 156 MB for C, 134 MB for B. Both are inside the rule of thumb (20 reads in 5 ms, first result in 1 s).

What to take from it:

- **For a new script, compiling it is what costs.** The boundary adds about 0.5 ms to 1.6 ms of compiling and running.
- **For a script that runs again and again, C is about 40 times slower** than in the same JVM: 0.74 ms, or some 1,300 rules per
  second on one thread. For many facts, properties should be sent along at the start instead of read one by one.
- **B gains only at the start,** 16 ms against 439 ms. A spare process, started before it is needed, would hide that.

## An isolate for MVEL

Built afterwards, as the owner needs both environments. MVEL's own interpreter is wrapped in a Truffle language of about 40 lines, with
one added line in the interpreter that calls `TruffleSafepoint.poll`. It is built with plain `native-image` from published jars: 3 min
15 s, 4.6 GB of memory, a library of 90 MB. It runs under `UNTRUSTED`, internal and external.

| Script | Internal isolate |
|---|---|
| Arithmetic, loops, lists, lambdas, streams, reading a host object | Right result |
| A member that is not granted | Refused by the host |
| `while (true) {}`, limit 2 s | Stopped after 2.0 s |
| List doubled without end | Stopped by an error on memory, after 8.4 s. The next script ran |
| `new BigDecimal("1E+100000000").toBigInteger()`, limit 2 s | **Not stopped** in 45 s, when the test was ended |
| A script with a record | Failed: `ClassNotFoundException`. A native image cannot define classes |
| Endless recursion | Not tested: the array type in the script was not registered for reflection |

Each was run once. 100,000 nested parentheses were not tested, nor were the attacks on the external isolate with MVEL.

| MVEL | New, first result | New script, 20 reads | Known script, 1 read | Known script, 20 reads |
|---|---|---|---|---|
| Internal isolate | 12 ms (10 to 17) | 2.1 ms (2.0 to 3.3) | 0.009 ms | 0.073 ms (0.067 to 0.103) |
| External isolate | 20 ms (18 to 24) | 3.1 ms (2.5 to 5.2) | 0.069 ms | 0.72 ms (0.68 to 1.01) |

## Limits of this trial

- The first tables compare JavaScript with MVEL, so only large differences count. The table above has MVEL in all.
- The isolates were attacked with a few scripts, not with the whole list.
- The worker had no `SandboxPolicy`, so nothing inside the process held the script back. The host was protected by the process.
- **Reading files was not tested and not blocked.** `nobody` can still read what everyone may read. The product needs a file
  system of its own for the process, and starting other programs should be forbidden too.
- The limits of the operating system were set as `root` on Linux. How to set them without `root`, in a container, on macOS and on
  Windows is open.
- One machine, and one session.

## Versions

GraalVM Community 25.6.5.1 (JDK 25.0.5.1), `js-isolate-linux-amd64-community` 25.6.5.1. C and its host: OpenJDK 21.0.13.1, MVEL at `ee969bf`,
`-Xmx1g -XX:+UseSerialGC`. Linux 6.18, 4 cores, Intel Xeon 2.1 GHz. The test code was thrown away, as planned.
