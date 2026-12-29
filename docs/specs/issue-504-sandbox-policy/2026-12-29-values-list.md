# `VALUES`: What Every Script May Use

Draft 4, 2026-12-29, after two rounds of review. Issue #504. Fills in section 6.3 of the [design](2026-12-29-sandbox-policy-design.md). The list itself is
[`values.txt`](../../../mvel3-core/src/main/resources/org/mvel3/sandbox/values.txt): members of Java 17 with their exact signatures. Nothing of this is built.

## The words in the list

| Word | Meaning | Charge |
|---|---|---|
| `direct` | Called as it is. Its work is small whatever the arguments | One step, and a fixed allocation if it makes an object |
| `length` | Work grows with a text or an array | Length of what is read and of the result |
| `search` | Looks for one text in another | Length of one times length of the other, with at least 1 for each, before it starts. `replace` counts the matches first, and is charged for the result |
| `number` | Large numbers | Digits, or digits squared for all but adding, comparing and shifting. A difference in scale counts as digits |
| `alloc` | Makes something larger | Allocation. A given capacity is only a hint, and is capped |
| `elements` | Goes through elements, or calls `equals`, `hashCode`, `compareTo`, `toString` on them | Everything it touches, shared parts each time |
| `stream` | Makes or changes a stream | Each element, at each stage |
| `function` | Takes, combines or calls a function | A step for each call |
| `refused` | Not available. Listed so that a reader sees it was looked at | |

All except `direct` are "guarded" in the words of the design: the script calls MVEL's version.

## Rules that the guarded versions need

1. **Functions made by the JDK are not handed out.** `identity()`, `andThen`, `naturalOrder()`, `Predicate.isEqual` and collectors
   are MVEL's own versions, which charge a step and a level of depth for each call. The same goes for `TemporalAdjusters`. Nested streams
   and walks through nested values count depth too. The consumer that `mapMulti` gives to a script is MVEL's, and is refused after the
   callback.
2. **Collections made by a script are MVEL's own code.** `new HashMap()` gives a subclass of `HashMap` that uses nothing of it: its
   entries are in MVEL's own table. The same goes for the other classes, for `Set.of`, `Map.of` and `copyOf`, and for all
   views and iterators, `subList` included, and for `Arrays.asList`, `nCopies`, `singleton*`, `empty*`, `Map.entry` and the results of
   streams. Most of the holes that the review found came from the insides of the JDK's collections:
   the table that never shrinks, the probing of `Set.of`, the sorting of keys by class, the messages of exceptions.
   - Each step through the table and each `equals` is charged where it happens, so keys with equal hashes need no special rule.
   - They keep the order in which things were added, so a script gives the same result on each run and each JVM.
   - When they leave, they are copied into the JDK's own classes (8.3), so the host never sees them. `HashMap` and `HashSet` leave as
     `LinkedHashMap` and `LinkedHashSet`, to keep the order. A `TreeMap` with a script's comparator leaves as a `LinkedHashMap`, or is
     refused if the host declared `TreeMap`.
   - **A `readMutable` map or set of the host** is copied into MVEL's table when first used. Changes are written back before each call to a
     host member and at the end, and the copy is made anew after such a call.
   - Script code can have variables of type `HashMap` or `ArrayList`, since no public method of these classes is final. But each JDK can add
     methods, which would see the empty superclass: `getFirst()` of Java 21 fails on a full list. A build test on each supported JDK
     fails if a public or protected method is not overridden.
3. **No collection that a running guarded member reads can change,** be it receiver, argument or source of a stream. Arrays are copied first.
   The lock also ends when a callback throws. A script's `equals` or `compareTo` that calls `put` on the same map is
   refused before anything changes, also through a view. In the JDK this can hang for good.
4. **MVEL makes the hashes** of objects without one of their own: a number in order for `new Object()`, arrays and lambdas, the name for enums. Otherwise a
   script has a source of random numbers.
5. **MVEL makes the messages of exceptions,** and never puts an object of the script into one. Those that
   a script makes are subclasses without the JVM's stack trace, which costs 16 kB at a depth of 1,000.
6. **Sizes are checked before the work,** from the arguments. Starting values, to be changed in the policy: numbers of 1,000 digits
   and a scale of ±10,000; 1,000 characters for a text that becomes a number or date.
7. **Every argument whose type is not final is checked** to be a value (6.3 of the design) before the call. A `Temporal`, `TemporalAdjuster` or
   `Collection` can be an object of the host, and its code would run without a grant.
8. **Scripts may implement** (`implement` in the list) `Comparator`, `Comparable`, `Runnable`, the interfaces of `java.util.function` that are listed, and those that
   `mapMulti` needs. No others.
9. **`toUpperCase()` and `toLowerCase()` use `Locale.ROOT`,** not the default of the machine. This differs from Java where that
   default is Turkish, for instance.
10. **Inheritance:** a class gets what is listed for its supertypes, but not their constructors or static members. What a class
    refuses stays refused, whatever its supertypes say.
11. **`getMessage()` works on exceptions that the script made.** On one from the host it gives a fixed text.

## What was measured

JDK 21, one run each, stopped after 6 s unless stated. "Not finished" means it was still running then.

| Script | Result | So |
|---|---|---|
| `f = Function.identity()`, then 33 times `f = f.andThen(f)`, then one call | Not finished | Rule 1 |
| The same with `Comparator.naturalOrder()` and `Predicate.isEqual` | Not finished | Rule 1 |
| 131,072 lists with equal hash as keys of a `HashMap` | Not finished | Rule 2 |
| 60,000 `Period` with equal hash into a `HashSet` | 21 s | Rule 2 |
| 60,000 `Duration` or `Double` with equal hash into a `HashSet` | 0.05 s, 0.09 s | The JDK sorts these, but no others |
| `new HashMap(16, 1e-30f)`, then 24 times `put` | Out of memory at 1 GB | Refused |
| `replace("a", ..)` in 10,000 characters with 20,000 for each | 200 million characters | `search` |
| `Set.of(e, e)`, where `e` is 21 times `List.of(e, e)` | An exception with a message of 10 million characters | Rule 5 |
| `Set.copyOf` of 40,000 `Integer`, each 80,000 apart | 0.9 s, though all hashes differ | Rule 2 |
| A script's `equals` that changes the map in use (by the reviewer) | `HashMap` never returns | Rule 3 |
| `Set.copyOf` of 20,000 `Double` with equal hash | 0.4 s, grows with the square | Rule 2 |
| `keySet().iterator()` of a map that held 1,000,000 and has 1 | 1.5 ms each | Rule 2 |
| 33 times `e = Map.entry(e, e)`, then `hashCode()` | Not finished | `elements` |
| 1,000,000 elements through 500 times `boxed().mapToInt(..)` | 6 s | `stream`: each stage |
| `indexOf` in 100,000 characters, for 50,000 | 1.7 s | `search` |
| `new BigDecimal("1E+100000000").add(BigDecimal.ONE)` | Not finished | Rule 6 |
| `multiply`, 1,000 and 10,000 digits | 0.17 ms, 0.66 ms each | Rule 6 |
| `modPow`, 1,000 and 10,000 digits | 165 ms, not finished | Refused |
| `Integer.getInteger("x.y")` | Reads a system property | Refused |

## How the list was checked

- **Complete:** a script reads all public members of each type for Java 17 from the compiler and fails if one has no decision, or
  two. Java 25 has 99 members more, such as `List.reversed()`. They are refused until someone adds them. None was removed.
- **`direct` members attacked:** each was called with up to 300 combinations of hostile arguments: a text of 1,000,000 characters,
  collections of 1,000,000, numbers of 1,000 digits, extreme dates, `NaN`. That made about 108,000 calls. The best time of four was
  taken. None took more than 0.06 ms or allocated more than 100 kB, and none ended in an `Error`.
- **This found mistakes in the first version:** `ZoneId.ofOffset(String, ZoneOffset)` copies the text, and `new BigDecimal(double)`
  and `Duration.dividedBy(Duration)` were slow.
- **Not covered:** a few date members with a `TemporalUnit`, where every tried combination was refused by the JDK, and
  `Iterator.remove`. Guarded members cannot be attacked before they exist.

Both checks become build tests with the list (section 13 of the design).

## Review of draft 1

Five blockers, seven major, six medium findings, all taken over. The blockers: load factors; collections that change while in use;
the result of `replace`; `Set.add` in the wrong group; exceptions that print their arguments. The main change is rule 2: draft 1 kept
the JDK's tables and tried to charge for them from outside. Added on the reviewer's advice: `TemporalAdjusters`, `OffsetDateTime`, `Runnable`,
five exception types.

## Review of draft 2

The same reviewer found four of 18 findings still partly open, and ten smaller points, none a blocker. All taken over: host collections
that a script may change, locking of arguments, exceptions without stack trace, adjusters, `concat` and `mapMulti`, hashes of enums, `TreeMap` on
the way out, and new methods of later JDKs. **Draft 3 has not been reviewed.** Draft 4 only adds the word `implement`. What remains is best found with code.

## What users will miss

| Refused | Instead |
|---|---|
| `split`, `replaceAll`, `matches` | Nothing yet. A regular expression can take exponential time. Proposed: a `split` on plain text, as MVEL's own function |
| `String.format`, date formats | Granted members of the host |
| `StringBuilder` | `+`, `join`, `Collectors.joining` |
| `LocalDate.now()`, random numbers | Variables from the host, which also makes a script repeatable |
| `subMap`, `headMap`, `listIterator`, `Arrays` beyond the basics | Loops and streams |
| `Date`, `Calendar`, `AtomicInteger`, `LinkedList`, `TreeSet` | `java.time`, plain variables, `ArrayDeque`, `TreeMap` |
