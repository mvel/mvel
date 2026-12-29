# `VALUES`: What Every Script May Use

Draft 1, 2026-12-29, review under way. Issue #504. Fills in section 6.3 of the [design](2026-12-29-sandbox-policy-design.md). The list itself is
[`values.txt`](values.txt): members of Java 17 with their exact signatures. Nothing of this is built.

## The words in the list

| Word | Meaning | Charge |
|---|---|---|
| `direct` | Called as it is. Its work is small whatever the arguments | None |
| `length` | Work grows with a text or an array | Length of what is read and of the result |
| `search` | Looks for one text in another | Length of one times length of the other, before it starts |
| `number` | Large numbers | Digits, or digits squared for `multiply`, `divide`, `pow`, `sqrt`, `gcd` and conversion from and to text |
| `alloc` | Makes something larger | Allocation. A given capacity is only a hint, and is capped |
| `elements` | Goes through elements, or calls `equals`, `hashCode`, `compareTo`, `toString` on them | Everything it touches, shared parts each time |
| `stream` | Makes or changes a stream | Each element, at each stage |
| `function` | Takes, combines or calls a function | A step for each call |
| `refused` | Not available. Listed so that a reader sees it was looked at | |

All except `direct` are "guarded" in the words of the design: the script calls MVEL's version.

## Rules that the guarded versions need

1. **Functions made by the JDK are not handed out.** `identity()`, `andThen`, `naturalOrder()`, `Predicate.isEqual` and collectors
   are MVEL's own versions, which charge for each call.
2. **Collections made by a script are MVEL's subclasses of `ArrayList`, `HashMap` and so on.** They count keys with an equal hash, and
   remember their largest size. They are copied when they leave (8.3), so the host never sees them.
3. **A key is charged for all keys with the same hash,** unless its class is exactly `String`, a boxed number, `BigInteger` or
   `BigDecimal`. `HashMap` can sort those, but no others. `Set.of`, `Map.of` and `copyOf` are charged for all, since they do not sort.
4. **`iterator()` of a hash collection is charged for its largest size,** not its present one.
5. **Sizes are checked before the work,** from the arguments. Starting values, to be changed in the policy: numbers of 1,000 digits
   and a scale of ±10,000; 1,000 characters for a text that becomes a number or date.
6. **Arguments of type `CharSequence`, `Collection` or `Map`** can be objects of the host. The list then does not apply (6.3).
7. **Scripts may implement** the interfaces of `java.util.function` that are listed, `Comparator` and `Comparable`. No others.
8. **`toUpperCase()` and `toLowerCase()` use `Locale.ROOT`,** not the default of the machine. This differs from Java where that
   default is Turkish, for instance.

## What was measured

JDK 21, one run each, stopped after 6 s unless stated. "Not finished" means it was still running then.

| Script | Result | So |
|---|---|---|
| `f = Function.identity()`, then 33 times `f = f.andThen(f)`, then one call | Not finished | Rule 1 |
| The same with `Comparator.naturalOrder()` and `Predicate.isEqual` | Not finished | Rule 1 |
| 131,072 lists with equal hash as keys of a `HashMap` | Not finished | Rules 2, 3 |
| 60,000 `Period` with equal hash into a `HashSet` | 21 s | Rule 3: not only collections |
| 60,000 `Duration` or `Double` with equal hash into a `HashSet` | 0.05 s, 0.09 s | `HashMap` sorts these |
| `Set.copyOf` of 20,000 `Double` with equal hash | 0.4 s, grows with the square | Rule 3, last sentence |
| `keySet().iterator()` of a map that held 1,000,000 and has 1 | 1.5 ms each | Rule 4 |
| 33 times `e = Map.entry(e, e)`, then `hashCode()` | Not finished | `elements` |
| 1,000,000 elements through 500 times `boxed().mapToInt(..)` | 6 s | `stream`: each stage |
| `indexOf` in 100,000 characters, for 50,000 | 1.7 s | `search` |
| `new BigDecimal("1E+100000000").add(BigDecimal.ONE)` | Not finished | Rule 5 |
| `multiply`, 1,000 and 10,000 digits | 0.17 ms, 0.66 ms each | Rule 5 |
| `modPow`, 1,000 and 10,000 digits | 165 ms, not finished | Refused |
| `Integer.getInteger("x.y")` | Reads a system property | Refused |

## How the list was checked

- **Complete:** a script reads all public members of each type for Java 17 from the compiler and fails if one has no decision, or
  two. Java 25 has 99 members more, such as `List.reversed()`. They are refused until someone adds them. None was removed.
- **`direct` members attacked:** each was called with up to 300 combinations of hostile arguments: a text of 1,000,000 characters,
  collections of 1,000,000, numbers of 1,000 digits, extreme dates, `NaN`. That made about 100,000 calls. The best time of four was
  taken. None took more than 0.06 ms or allocated more than 100 kB, and none ended in an `Error`.
- **This found mistakes in the first version:** `ZoneId.ofOffset(String, ZoneOffset)` copies the text, and `new BigDecimal(double)`
  and `Duration.dividedBy(Duration)` were slow.
- **Not covered:** a few date members with a `TemporalUnit`, where every tried combination was refused by the JDK, and
  `Iterator.remove`. Guarded members cannot be attacked before they exist.

Both checks become build tests with the list (section 13 of the design).

## What users will miss

| Refused | Instead |
|---|---|
| `split`, `replaceAll`, `matches` | Nothing yet. A regular expression can take exponential time. A `split` on plain text would be MVEL's own function |
| `String.format`, date formats | Granted members of the host |
| `StringBuilder` | `+`, `join`, `Collectors.joining` |
| `LocalDate.now()`, random numbers | Variables from the host, which also makes a script repeatable |
| `subMap`, `headMap`, `listIterator`, `Arrays` beyond the basics | Loops and streams |
| `Date`, `Calendar`, `AtomicInteger`, `LinkedList`, `TreeSet` | `java.time`, plain variables, `ArrayDeque`, `TreeMap` |
