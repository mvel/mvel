# Plan: texts, numbers, dates, arrays, functions and streams of a sandboxed script

**Issue:** mvel/mvel#504. **Status:** draft 3, after two reviews, whose findings are all taken over (last sections). The owner agreed to both open points and to all ten steps, which are built (last sections).
**Based on:** [design](../specs/issue-504-sandbox-policy/2026-12-29-sandbox-policy-design.md) 6.3, 6.4, 8 and the [values list](../specs/issue-504-sandbox-policy/2026-12-29-values-list.md).
Continues the [plan for the collections](2026-12-29-sandbox-collections.md); its decisions on memory (3) and on what a step is worth (4: at most 1 µs) hold here too.

## In short

The collections count what a script does with them. This plan does the same for the rest of what every script may use: `"a".repeat(n)`, `BigDecimal.divide`, `Arrays.sort`, `list.stream().map(..)`. For each
**guarded** member of [`values.txt`](../../mvel3-core/src/main/resources/org/mvel3/sandbox/values.txt) there will be a version of MVEL's own that checks the arguments, charges, and only then does the work.

As before this is plain Java in `org.mvel3.sandbox.runtime`, tested by calling it. It needs no IR, **nothing uses it yet**, and scripts without a policy are not touched.

| In this plan | Not in this plan |
|---|---|
| `String`, the boxes, `Math`, `BigInteger`, `BigDecimal`, `java.time`, `UUID`, `Optional*`, `Objects`, `Arrays` | How the IR calls it. "What the IR has to do" below lists what is needed |
| The interfaces of `java.util.function`: `andThen`, `identity()` and so on | Records and classes of the script |
| `Stream`, `IntStream`, `LongStream`, `DoubleStream`, `Collectors`; streams of the host | Opening a session for `eval` |
| Exceptions that a script makes | `**`, ranges and other operators of MVEL's own runtime |

## Decisions

### 1. Static methods, found by one table

A guarded instance member becomes a static method with the evaluation and the receiver in front: `text.indexOf("x")` becomes `ScriptTexts.indexOf(values, text, "x")`. That is the form that `ScriptCollections` has already.
What stands for a member is said in **one place, `Guards`**. The test for completeness uses it now, the IR pass later, so both cannot differ. The members of `ScriptCollections` and `ScriptComparators` go into it as well. `Guards.of(member)` has three answers:

- **ours by class:** an instance member of a collection, stream, iterator or function, whatever its mark in `values.txt`: `size()`, `map(..)`, `apply(x)`. This is asked first. The object is one of ours or of the script, and charges itself.
- **replaced** by this static method.
- **as it is:** any other `direct` member. The IR adds its charge, and the checks of decision 2.

`Collections.emptyList`, `emptySet`, `emptyMap` and `Map.Entry.copyOf` are marked `direct` in `values.txt`, but have to be replaced, and so is `getMessage()` of the exceptions, as that of a host exception is code of the host. Their marks change.

**Names:** an instance member keeps its name. A static member or a constructor gets the type in front: `localDateParse`, `integerValueOf`, `newBigDecimal`, `objectsEquals`. Otherwise many differ only in their result, such as `parse(CharSequence)` of ten classes of dates,
and `a.equals(b)` could not be told from `Objects.equals(a, b)`, which allows null. What exists already keeps its name: those of `Collections`, `Arrays.asList` and `Comparator`.

| Class | For |
|---|---|
| `ScriptTexts` | `String`, `CharSequence`, joining with `+` |
| `ScriptNumbers` | `BigInteger`, `BigDecimal`, parsing in the boxes, `Math.IEEEremainder` |
| `ScriptDates` | `parse`, `Duration.dividedBy(Duration)`, `datesUntil`, `ZoneId.of`, `TemporalAdjusters`, `UUID.fromString` |
| `ScriptArrays` | `Arrays` |
| `ScriptObjects` | `Objects`, `Optional*`, `valueOf` of enums; `equals`, `hashCode`, `toString`, `compareTo` on anything; the checks of decision 2 |
| `ScriptFunctions` | Default and static methods of `java.util.function` |
| `ScriptErrors` | Constructors and `getMessage()` of exceptions |
| `ScriptStream`, `ScriptIntStream`, .. | Implement `Stream`, `IntStream` and so on, so their instance members are called as they are |
| `ScriptStreams` | The static members of these: `of`, `iterate`, `concat`, `range` and so on |
| `ScriptCollectors` | `Collectors` |

### 2. Who made this object?

Many types here are interfaces or not final, and an object of the host can stand behind them. Its code would run without a grant. There are two questions:

- **Is it a value?** `ScriptObjects.value(..)` accepts exact classes: those of `values.txt`, and of the enums only those listed there (`ChronoUnit`, `DayOfWeek`, `Month`, `RoundingMode`); also each `ZoneId`, whose real class is an internal one of the JDK and which the host cannot extend, and our wrapper for adjusters. Null passes, so that Java's own exception follows. `Values.isPlain` is not enough, since it accepts every enum, and one of the host can implement `TemporalUnit`:
  `date.plus(1, thatEnum)` would run its `addTo`.
- **Did the script make it?** Lambdas, method references and objects of the script implement an empty public interface `ScriptMade`; so do the functions that MVEL makes. Java can add it to a lambda (`altMetafactory`, or a cast with `&` in source), and to a proxy.

They are asked in these places:

| Place | Question |
|---|---|
| A function as an argument of any method of ours, **collections included,** whose plan left this open | `ScriptMade` |
| **The receiver** of a member of `VALUES`, unless its static type is final or cannot be extended by the host: `f.apply(x)`, `iterable.iterator()`, `number.intValue()`, and also `decimal.signum()`, as the host can extend `BigDecimal` | A value, one of our collections, streams or iterators, or `ScriptMade`. Anything else is an object of the host, and needs a grant for that member |
| An argument of a `direct` member on which the JDK calls something: parameters of type `Temporal*`, `Chrono*`, `ZoneId`, `CharSequence` | A value. `Guards` marks these parameters |
| An argument of a replaced member whose type is not final: `a.add(b)`, `text.contains(c)`, `join`, `parse` | A value; the method itself asks |
| What a function gives back where we go on working with it: the collection of `toCollection`, the stream of `flatMap` | One of ours, of this evaluation |

A parameter of type `Object` that is only passed on, as in `Optional.of(order)`, is not checked. And `equals`, `hashCode`, `toString`, `compareTo` go to `Values` for every receiver, which knows when a host class needs a grant and when not (design 6.2).

**The marker says who made the object, not whose code runs.** So the method that a function interface stands for has to be declared by the script; an object of the script that inherits `compare` from a class of the host is refused. And `order::lines` becomes a lambda whose result is wrapped as it comes in, like any result of the host.

### 3. Texts: one step for each 64 characters, also when searching

`"aaa…".indexOf("aa…ab")` compares each character of one with each of the other in the JDK: 0.1 s for 100,000 and 1,000 characters. The values list wanted to charge length times length, which would stop harmless searches too.

Instead: up to 8 characters are searched by the JDK, which takes at most 0.66 µs for each 64 characters of the text. **Longer ones are searched by a method of our own that looks at each character once** (Knuth, Morris, Pratt; 0.47 µs for 64). So
`search` costs the same as `length`. `replace` counts the matches with it, charges for the result, and then builds it itself, as the JDK would search again in its own way.

- The result is charged before it is made. Where its length is not known before, three times the length is taken.
- **`toLowerCase` and `toUpperCase` are our own loop.** The JDK takes time that grows with the square of the length for some letters: 12 s for 30,000 `Σ`, and 300 MB for 10,000 `ß` or `İ`. No limit can stop such a call. Texts without `Σ` and without letters that change their length go to the JDK. In the others, each such letter is converted on its own, and
  for `Σ`, which looks different at the end of a word, we ask one `BreakIterator` for the words of the whole text, as the JDK does. A `Σ` is final if a letter with case comes before it in its word and none after it. The reviewer compared this on 60,000 random texts without a difference; 30,000 `Σ` take 0.5 ms.
  Such texts charge 2 steps for 64 characters and 8 bytes for each.
- `equalsIgnoreCase`, `translateEscapes`: 4 steps for 64 characters. `indent`, `stripIndent`: 4 for 64 characters, and 1 for each line.
- **`+` knows all lengths before,** and charges 2 bytes for each character of the result. A loop that adds 10 characters again and again reaches the 64 MB after about 2,600 turns, as each turn copies all; Java itself has used that much after 3,600. The message says to collect the parts in a list and `join` them. **Scripts written by models do this often,** so
  the message matters.
- **`split` is added for plain text** (the owner agreed). `split(",")` and `split("\\|")` give what Java gives. A pattern with any special character that is not escaped is refused with a message, since a regular expression can take exponential time. The regular expressions of
  the JDK are not used.

### 4. Numbers: the size is checked first, the work is charged with its square

`Limits` has 1,000 digits and a scale of ±10,000. First, before any work:

- **Precision and scale that the script passes are within these limits.** `ONE.divide(3, new MathContext(3_000_000))` takes over 1 s with tiny operands. `MathContext.UNLIMITED` is allowed, as it means an exact result, which is checked as one.
- **The size of the result, where it follows from the arguments:** `add`, `subtract`, `multiply`, `pow`, `setScale`, `toPlainString`, `toBigInteger`, `divideToIntegralValue`, `movePoint*`, `scaleByPowerOfTen`, constructors with a scale; and everything with bits, such as `shiftLeft`, `shiftRight` by a negative number, `setBit`, `clearBit`, `flipBit`:
  `ONE.setBit(1_000_000_000)` makes 125 MB. **To forget one is the likeliest mistake,** so `Guards` holds for each member of `number` how its result is bounded, and a member without an entry fails the build.
- **`divide(x, scale, rounding)`:** the digits before the point of the quotient plus the scale, at most (p₁ − s₁) − (p₂ − s₂) + scale + 2, with precision p and scale s of each operand.

With a `MathContext` other than `UNLIMITED` the result is rounded to its precision, so nothing more is checked: `1E+2000 + 1` with `DECIMAL128`, which MVEL's own `+` uses, has 34 digits.

For `divide` without a context only a rough bound is known before: the digits of the dividend plus ten thirds of those of the divisor. **That is charged, not checked,** since `1 / 1E299` has a bound of 1,001 and a result of one digit. The result is checked afterwards.

Digits are taken from `bitLength()`, not from `precision()`, which calculates with a number that can be of any size.

Then **the size of the work** is charged: the largest of the digits of the operands, the precision and the bound of the result, plus the difference of the scales. `1E+10000 % 1E-10000` has few digits, but works with 20,000 and takes 3.5 ms.

**Steps: factor × (1 + size / 75)², rounded up.** 75 digits are the 32 bytes that `Values` uses today, but that rounds down to 0 for small numbers, which was up to 31 µs for one step. `Values` changes with it. Starting values:

| | Factor | Bytes for each step |
|---|---|---|
| `add`, `compareTo`, parse | 1 | 440 |
| `multiply`, `divide` with context, remainder | 1 | 440 |
| Print | 3 | As charged today |
| Exact `divide` | 2 | 220 |
| `gcd`, `sqrt` of integers | 5 | To be measured |
| `stripTrailingZeros` | 4 | 560 |
| `sqrt` of decimals | 8 | 690 |
| `pow(n, context)` | Twice the bits of the amount of n, which can be negative | 60 |

Step 4 measures time and memory with 20, 75, 150, 300 and 1,000 digits on three JDKs, and sets the numbers.

A number that is too large gives an `ArithmeticException` that says so, not the end of the evaluation: a script can handle it, and gains nothing by it.
A number from the host that is larger than the limit can be passed on and compared, but not calculated with.

### 5. Dates stay `direct`, only their arguments are checked

They take around 1 µs or less. What has to be guarded is `parse` (3 steps, and one for 16 characters), `Duration.dividedBy(Duration)` (2 steps) and `datesUntil`. Arguments are checked by decision 2.
`TemporalAdjusters` gives the JDK's adjuster in a small wrapper of ours, so that this check knows it.

**The `direct` members were only checked against 60 µs so far,** not against 1 µs. The reviewer found some slightly above it: `ZonedDateTime.plusHours` in far years 1.7 µs, `%` of extreme `double` 1.8 µs, `Double.toString` of the smallest numbers 1.0 µs. Step 10 measures all of them; what takes longer gets two steps. `Math.IEEEremainder` takes up to 15 µs and charges 16 steps.

### 6. Arrays are Java's own arrays

A script's `int[]` is an `int[]`; there is no other way that is compatible with casts and with the host. `new int[n]` and `a[i]` are for the IR. `ScriptArrays` has the members of `Arrays`:

- Arrays of primitive types: charge, then call the JDK. `fill`, `copyOf`, `equals`, `hashCode` one step for 64 elements at first, to be measured. `sort` one for each element, and the memory of a second array, which the JDK may make. `toString` two for each, and 32 bytes, for `float` and `double` 500 bytes.
- `Object[]`: own loops, with `Values` for `equals`, `hashCode` and `toString`, and the sorting that lists have. Sorting works on a copy, so a comparator that changes the array breaks nothing.
- **Nothing is locked or copied otherwise.** The length of an array cannot change, so the worst that a callback can do is to be seen or not seen. Rule 3 of the values list says "arrays are copied first"; that is not needed.

**Arrays of the host** are copied when they come in, and the design refuses to store into such a copy, since the change would be lost. That cannot be done: after `var a = order.items`, nothing tells this `int[]` from another, and `Arrays.sort(a)` is useful. Proposed: **the copy belongs to the script, which may change it. Only
a direct store into what a member of the host gave, `order.items[0] = 1`, is refused when compiled.** The owner agreed; it changes 6.4.

### 7. Streams: our own, and simple

The JDK's streams cannot be charged from outside: `sorted` and `distinct` call `compareTo` and `hashCode` of host objects, and a `LongStream.range(0, 5000000000L).sum()` never calls anything of ours. So there is a small one of our own. It can be much simpler, because it is never parallel and has no `iterator()`:

- **Elements are pushed through the stages.** Each stage is an object with `begin()`, `accept(element)` and `end()`. `begin` and `accept` answer whether more is wanted, so `limit`, `findFirst` and `takeWhile` end also an endless source, and `flatMap` over endless streams. One source needs only one method: push until told to stop.
- **All four kinds share one engine that works with objects.** An `int` is boxed inside, and charged with 16 bytes at the source and at each `map`. Then the code exists once instead of four times, and there is one place that can be wrong. `ScriptIntStream` and the others only convert. What boxing costs is not known: a first simple test said next to
  nothing, but the reviewer could not repeat its numbers. **So step 7 begins with measuring that,** with a sketch of the engine, before it is built.
- **Charges:** one step for each element at each stage, one for each call that makes a stage. `sorted`, `distinct` and the collectors use our lists and maps, which charge themselves.
- **Depth:** each stage calls the next one, so a stream with n stages takes n levels of depth while it runs. 10,000 times `s = s.map(f)` ends with the limit of depth, not with a `StackOverflowError`.
- Lazy as in Java: nothing happens before the last operation, each stream can be used once, and a collection is read when the last operation starts. If it is changed meanwhile, a `ConcurrentModificationException` follows.
- A stage that has said "no more" ignores what still comes, as `mapMulti` can go on pushing.
- **Wanted differences:** that exception comes right after the element at which the change happened, where Java goes through all elements first. And `count()` always goes through all elements. Java leaves out `map` and `peek` if it knows the size, so there it depends on the source whether `peek` runs.

**Collectors** are objects of our own class with three methods (start, add, finish), which can contain each other. They give our collections. The class also implements `Collector`, as `Stream.collect` takes that type, but its five methods refuse. `collect` takes no other `Collector`. A script cannot name the type, as it is not in `values.txt`. Sums and averages of `double` use `DoubleSummaryStatistics` of the JDK, which rounds like its streams.

### 8. Streams of the host come in

`order.lines()` that returns a `Stream` is common, and is refused today. It becomes a source: `stream.sequential().anyMatch(e -> !push(enter(e)))`. So the host's stream pushes until nothing more is wanted, each element is wrapped as it comes in, and the clock is read each time, as nobody knows what is behind it. If nothing is wanted from the start, as with `limit(0)`, the stream is not touched. Its `iterator()` is not used: with a `flatMap` in it, that can read ahead without end.

- **A host stream that never gives an element never comes back to us,** so no limit can stop it, like any member of the host that takes long. The documentation says so.
- **The script cannot close it.** `close` is refused in the values list. If something has to be closed (`Files.lines`), the host has to do it; the documentation says so. *(Changed: as an inner stream of `flatMap` it is closed, see the last section.)*
- A stream never leaves, neither ours nor the host's, as it is lazy.

### 9. Exceptions

- What a script makes with `new IllegalStateException("..")` is a subclass without a stack trace, by its own `fillInStackTrace()`, as most of these classes have no constructor for that. `getMessage()` gives the text. On an exception that the script did not make it gives only the name of the class if that is one of the JDK, else a fixed text (rule 11 of the values list says a fixed text; it changes).
- **An exception of the JDK is charged where the script can stop it.** One such as from `Integer.parseInt("x")` takes 1.3 µs at a depth of 10 and 36 µs at 1,000; the JVM stops at 1,024 frames. A script could make a million of them in a loop. We cannot charge where `direct` members throw, so the IR calls `ScriptErrors.caught(values, e)` at the
  start of each `catch` of the script. For an exception of our own, which has no trace, that is one step. For others it is 40 steps, and memory for as many frames as the depth of the meter suggests (ten for each level, at most 1,024, 25 bytes each, plus 1.5 kB). Asking the exception for its frames would cost four times as much as the exception.
- **`finally` can stop an exception too:** with `continue`, `break` or `return`, or by throwing another one. So the IR turns `try {A} finally {B}` of the script into `try { try {A} catch (Throwable t) { caught(values, t); throw t; } } finally {B}`. It costs nothing if nothing is thrown. A `LimitReached` goes through unchanged.
- Messages of our own never contain an element or a key (rule 5 of the values list).

## What the IR has to do

For the step that enforces policies; also in the [brief](../specs/issue-504-sandbox-policy/2026-12-29-ir-brief.md).

1. Do what `Guards.of` says for each member, also in method references. **For a member that is called as it is, charge the steps and bytes that `Guard` gives;** nothing charges that today.
2. Give lambdas, method references and classes of the script the interface `ScriptMade`. In the interpreter lambdas are proxies made with the class loader of the interface, which is null for `java.util.function`; they need a loader that sees `ScriptMade`. The check of class files (design 9.1) allows `altMetafactory` with exactly this marker.
3. Turn a reference to a member of the host into a lambda whose result is wrapped.
4. Put the checks of decision 2 around receivers and marked arguments.
5. Turn `+` on texts into `ScriptTexts.join(values, parts)`; charge a `switch` over a text by its length; charge `new T[n]` for memory.
6. Call `ScriptErrors.caught` in each `catch`, and in front of each `finally` as decision 9 says.

## Steps

Each step ends with its tests passing and a commit. The code is reviewed after 5 and after 9.

1. **`Guards`,** with the collections in it, and a list of members that are still missing, which gets shorter with each step; the two checks of decision 2, with the beginning of `ScriptObjects`, the marker also asked for in the collections; `Values` gets the `Limits`. The tests of the collections pass plain lambdas everywhere, so they need a helper that marks them.
2. **`ScriptErrors`, `ScriptFunctions`, `ScriptObjects`.**
3. **`ScriptTexts`.**
4. **`ScriptNumbers`,** with measuring, as this part has the most numbers that can be wrong. The new formula in `Values` changes some stored numbers of `CostTest`, on purpose.
5. **`ScriptDates`.**
6. **`ScriptArrays`.**
7. **`ScriptStream`** and its engine. First a sketch, to measure boxing.
8. **The three streams of numbers, `ScriptStreams`, `ScriptCollectors`.** Also the sources: `stream()` of the collections, `chars`, `lines`, `datesUntil`, `Arrays.stream`, `Optional.stream`.
9. **Streams of the host.** In `Boundary`, ours have to be told from those of the host, and streams, collectors and adjusters cannot leave. The list of missing members is empty now.
10. **Measure** each member, `direct` ones included, as in step 10 of the collections. Update the design (6.4), the values list (words `search` and `number`, rules 1, 3, 6, 7, 11), `values.txt` (`split`, the marks of decision 1) and the brief for the IR.

## Tests

1. **The same as the JDK.** Random arguments, among them hostile ones (empty, null, surrogates, negative, `MIN_VALUE`, `NaN`, extreme scales): the same result or the same class of exception. For streams, random chains of stages over random sources, with a log of the order in which the functions are called. Wanted differences are in
   a list with the reason.
2. **Nothing is missing.** `Guards.of` answers for each member of `values.txt` that is not refused, and each replacement has the right parameters and result. Of the members in `values.txt`, no class of ours inherits a default method of the JDK, except comparators and functions, whose default methods are replaced.
3. **Everything charges.** `CostTest` gets the new members. By hand: no step above 1 µs, and memory as estimated, with the largest arguments that the limits allow.
4. **Attacks,** each with its expected end: all of "What was measured" in the values list that is not about collections; 33 times `f = f.andThen(f)`; 30,000 `Σ`, 10,000 `İ` and `ß` in another case; `setBit(1_000_000_000)` and each other member of decision 4 with extreme arguments; exceptions stopped by `finally`, with a `continue` behind a condition and by another exception; an endless stream in each stage and in each last operation; `mapMulti` whose consumer is kept for later; a stream used twice, inside itself, or after its evaluation; a collector inside itself.
5. **Host objects:** a subclass of `BigDecimal`, a `CharSequence`, a `TemporalAmount`, enums that implement such interfaces, a `Number`, an `Iterable`, a `Collector` and a function of the host, as receiver and as argument in each place that takes one. None of their methods is called.
6. **No cost without a policy:** `EngineDoesNotKnowSandboxTest` covers the package already.

## Risks

- **Order of calls in streams.** Few know when Java calls what, but scripts may depend on it. Test 1 logs it.
- **Boxing** may cost too much. If streams of numbers turn out more than three times slower than the JDK's, they get stages of their own for `int`, `long` and `double`, which is much more code.
- **The factors for numbers** come from one machine and one JDK. Step 10 measures them on 17, 21 and 25.
- **The marker** depends on all three modes being able to add it. If one cannot, functions have to be wrapped where they enter.

## What was measured

Java 21, one JVM, median of 0.25 s for each case, by hand, while other work was running. Not precise, but good enough to choose between ways.

| What | Result |
|---|---|
| `indexOf` in 100,000 characters, worst case, for 3 / 16 / 64 / 1,000 characters | 0.39 / 1.8 / 7.2 / 113 ms |
| The same with a search of our own | 0.73 ms each |
| `toUpperCase`, `equalsIgnoreCase`, `hashCode` for 64 characters | 0.07, 0.16, 0.07 µs |
| `add`, `remainder` of decimals with 1,000 digits, scales 20,000 apart | 0.43, 3.5 ms |
| `LocalDate.parse`, `ZonedDateTime.parse` | 0.17, 2.5 µs; the reviewer saw 6 to 9 µs for the second |
| `toLowerCase` of 3,000 / 10,000 / 30,000 `Σ` (reviewer; Java 21 and 25) | 0.12 / 1.2 / 12 s |
| `gcd`, `sqrt` of integers and decimals, exact `divide`, 1,000 digits | 0.23, 0.34, 0.83, 0.21 ms |
| `Double.parseDouble` with 1,000 characters | 19 µs, so parsing charges a step for 16 characters |

## Decided by the owner

Both agreed.

1. `split` for plain text, with patterns refused (decision 3).
2. A script may change its copy of an array of the host (decision 6).

## Review of draft 1

Four blockers, fourteen major findings and twelve minor ones, most of them shown by small programs on Java 17, 21 and 25. All are taken over. Blockers: changing the case of some letters takes time with the square of the length; precision and scale given by the script were not limited; an enum of the host counted as a value; functions of the
host could be called directly. The larger changes: three answers from `Guards` and a rule for names; charges for small numbers and for the memory of calculating; `finally` that swallows exceptions; streams of the host push instead of being pulled; `direct` members charge as well.

Checked by the reviewer and found right: `DoubleSummaryStatistics` rounds like the streams (200,000 random arrays), the order of calls when elements are pushed, searching for up to 8 characters, and that the interfaces of streams can be implemented for Java 17 to 25.
Not checked: our own search, collectors in detail, streams in evaluations inside each other.

## Review of draft 2

The same reviewer: no blocker, four major findings, four medium ones and five minor, all taken over. `finally` could still stop exceptions without a charge; named time zones would have been refused; subclasses of `BigDecimal` as receivers were forgotten; `divide` with a scale had no bound; the rule for the last `Σ` of a word was not Java's; the memory of
calculating was far too low. **Draft 3 has not been reviewed again;** the points that are open are numbers, which steps 4, 7 and 10 measure.

## What building steps 1 to 5 changed

- **Costs of numbers** come from measuring each method with random and extreme arguments on Java 17, 21 and 25, and are for the slowest. Each kind of work has its own formula, `1 + n² / k` steps for `n` digits (`NumberWork`), instead of one formula with factors. Small numbers cost one step and about 250 bytes.
- **Zeros at the end of a result** are taken off one by one on Java 17 and 21. With scales 20,000 apart, one `remainder` took 0.18 s and up to 50 MB. This was not in the plan; it is charged now, and larger ones go over the limit of memory.
- **Comparing decimals** depends on the digits only: Java sees from the scales which is larger.
- **Reading dates** took 1.2 µs at most, so it costs 3 steps instead of 10.
- **Changing the case** is done by our own loop where the text has a letter that the JDK is slow for. The JDK misses characters outside the first 65,536 next to a `Σ`; ours does not. This is a wanted difference.
- **Roots** are our own (`Roots`). On Java 17 and 21, the root of 4 with 1,000 digits takes 14 ms and 11 MB, as zeros are taken off one by one in each round. The results are those of Java 25. The older two give a wrong last digit now and then, and refuse some exact roots with an unlimited precision: a wanted difference.
- **Exceptions** are charged for the greatest depth since the last one that was caught, not for the depth of the `catch`, and for each cause, as each has a trace of its own. `"failed: " + e` gives the class and, if the script made it, the message.

## What building steps 6 to 9 changed

- **Numbers in streams are not boxed.** With boxes they were 6 to 20 times slower than the streams of the JDK in small tests, and each element took 16 bytes of the memory limit. There is still one engine instead of four: an `int`, a `long` and the bits of a `double` all travel as a `long`,
  so each stage has at most two ways, one for objects and one for numbers. What is left is the charging, 2 to 3 ns for each element and stage. For functions that do next to nothing that is still more than three times what the JDK takes, whose loops the JIT compiler merges completely; with objects it is about 2 to 3 times.
- **`mapMulti` can go on after the end.** A "no more" is final: a filter further on would say "more" again for an element it leaves out. The random chains found this.
- **More wanted differences,** all in the comment of `StreamsLikeJavaTest`: `sorted()` always takes all elements, where Java does nothing if it knows that they are sorted, as with `range`; `concat` never reads ahead, as Java can if not all elements are wanted;
  and Java 25 calls more functions than Java 21 if a `flatMap` follows a `mapMulti` that goes on after the end.
- **`groupingBy` puts a holder into the map** that the script can see before the end, if the map is its own. This was thought to be harmless, and was not: see the review below. A map of the host is refused there.
- **`Arrays`:** `toString` charges three steps for each element and more memory than planned; sorting many `short`, `char` or `byte` charges the table that the JDK counts with.

## What the review of steps 6 to 9 changed

Two reviewers, one attacking and one comparing with Java. Each finding was shown by a program, and each is now a test.

- **The holder of `groupingBy` (two blockers).** A script could take it out of its map and put it back under many keys: each was finished, and copied a text that was charged once (600 MB for 32 MB). And two collectors with the same map got each other's holders, so one took an object of the host for its own sum and called it.
  Now a holder belongs to one run and is finished once. Collectors with nothing to do at the end, such as `toList`, need no holder: they collect in the map directly, as in Java, so a map with entries from before works too.
- **The consumer of `mapMulti` (major).** It could be used after an exception, and by functions further on, and overflowed the Java stack before the limit of depth. It now ends with its stream in any case, and refuses a result while the one before is still under way. Java allows that.
- **Nothing is called after "no more" (major).** With `mapMulti` inside a `flatMap` or `concat`, later functions still got elements, so a script could fail where Java gives a value. A second random test, with functions that throw and freely nested streams, now looks for that.
- **An inner stream of the wrong kind** is a `ClassCastException`, as in Java. It gave wrong numbers without an error.
- **Charges:** sorting a few `char` no longer costs 256 kB, and a boxed `long` or `double` costs 24 bytes instead of 16.
- **For whoever writes `Others.leave`:** the consumer of `mapMulti` may only go to the host in a wrapper through which its arguments come in.

**Streams of the host are closed as in Java** (agreed with the owner). `flatMap` and `flatMapping` close the streams of the host in each inner stream, also after an exception or a limit, so `flatMap(e -> host.lines(e))` frees the file. That runs code of the host (`onClose`), but only what the host itself put there.
Each is closed once, and a `concat` closes both sides. If closing fails too, see the next section. Everywhere else closing stays with the host, as in Java.

## What the second review changed

The reviewer checked the changes above and the closing of streams: no blocker, no major finding, two medium and six minor ones. All are taken over, with tests.

- **Closing** stopped at an exception that Java wants declared. Other languages throw them without that, which left the remaining streams open and could hide a limit. Now all are closed, whatever is thrown. A limit goes first, then other errors, then the first exception.
- **Exceptions while closing** are charged once all are closed. At most three are kept as suppressed ones, and none in an exception that the script made, as it could collect them there.
- **Closing many slow streams of the host can take longer than the limit of time,** since each has to be closed. The limit is noticed afterwards.
- **Sorting `char` and `short`:** the JDK takes its table of 256 kB for as few as 172 elements, if they are chosen to be divided badly. It is charged from there on.
- **1,000 levels of depth do not fit** on a stack of 1 MB if each is a stream of the host in another; about 700 do. The default of 256 is safe.

## What step 10 found

The numbers are in the [values list](../specs/issue-504-sandbox-policy/2026-12-29-values-list.md). In short:

- A new word, `slow`, for members that may be called as they are but take up to two microseconds.
- **Exceptions that Java catches inside** cost up to 190 µs in a deep call for the time between two dates. These members have versions of ours now, which charge for it. A build test finds others.
- `Guards.of` takes the word and says how many steps and bytes the IR has to charge.
- `lastIndexOf` with a long text did not charge for reading that text; `toUpperCase` of many `İ` took 29 bytes for each that nobody charged. Both are right now.
- Some formulas for numbers were up to 2.6 times too low for small numbers or on Java 21, and are higher now. Costs of up to about 2 µs for a step remain, measured with other work running.

**What is open:** nothing uses all this until the common IR is there and the check of the policy is built on it.

## What the review of step 10 changed

One reviewer, with programs on Java 17, 21 and 25: no blocker, no major finding, one medium and four minor ones. All are taken over.

- **Time between dates in two different zones** at the end of the range fails twice inside Java, and only one exception was charged.
- **Tests:** twelve charges could be taken out without a test noticing. `MemoryChargedTest` compares what Java allocates with what is charged, for the calls that take the most.
- **Memory of some calculations** was up to 2.5 kB short. Adding small numbers with a precision, which scripts do most, costs less than before, as only long numbers, or two of very different size, need the extra.

Checked and found right: 295,000 random pairs of dates and 60,000 random trees of streams to close, compared with Java or a model.
Not checked: closing when the Java stack is nearly full, and a host whose close handler runs the script again.
