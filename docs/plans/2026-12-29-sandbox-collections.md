# Plan: the collections of a sandboxed script

**Issue:** mvel/mvel#504. **Status:** agreed by the owner on 2026-12-29, after two reviews. All ten steps are done. The code of 1 to 9 is reviewed; the fixes from the last review and the changes of step 10 are tested, but not reviewed again.
**Based on:** [design](../specs/issue-504-sandbox-policy/2026-12-29-sandbox-policy-design.md) 6.3, 6.4, 8 and [values list](../specs/issue-504-sandbox-policy/2026-12-29-values-list.md),
rules 2 to 5 and 7.

## In short

A small script can make a JDK collection do a huge amount of work or fill the memory, and nothing in the JDK counts it. So a script with a policy gets
collections of MVEL's own, which look the same but **count each step and each byte, and stop at the limit**. Collections of the application appear as views that
cannot be changed unless the policy says so.

This needs no IR: the classes are plain Java, tested by calling them. **Nothing uses them** until the first step that enforces a policy. Scripts without a policy keep the JDK's collections, and no class of the engine refers to
the new package.

| In this plan | Not in this plan |
|---|---|
| Lists, sets, maps, deques, `TreeMap`, entries, iterators, `asList`, `nCopies` and the rest of `Collections` | Streams, the guarded members of texts, numbers, dates and arrays |
| Views of host collections, reading and changing | How the IR calls all this |
| `equals`, `hashCode`, `compareTo`, `toString` through nested collections | Records and classes of the script; granted `equals` of host types: only the interface they plug into |
| Counting steps, depth, memory and time | Opening a session for `eval` |
| Copying a result out | |

## Decisions

### 1. Classes of our own, not subclasses of `HashMap` and `ArrayList`

Rule 2 of the values list wanted subclasses that override everything, so that a variable of type `HashMap` works. **This plan proposes the opposite:** the classes implement `List`, `Map` and so on, and extend nothing of the
JDK. Where a script says `HashMap`, the IR says `ScriptHashMap`.

- **Why:** a subclass has a second, empty collection inside. A method that is not overridden works on that one and gives wrong answers in silence. Java 25 has 35 public or
  protected methods more on these classes than Java 17 (counted with inherited ones), such as `getFirst()`. Some of them, such as `LinkedHashMap.sequencedKeySet()`, return types that Java 17 does not have, so our code, which is compiled for 17, cannot override them.
- With interfaces, a new default method such as `List.getFirst()` calls *our* `get` and is right. A forgotten place in the IR shows as an error, not as a wrong result.
- **Cost:** a pass over the IR must be able to replace types as well as calls. The brief for the IR says so now.
- **`instanceof` and casts stay right:** `List.of(1) instanceof ArrayList` is false in Java. So only the class that stands for `ArrayList` replaces it; what `List.of`, `asList` and `subList`
  give are other classes with the same base.
- If a script implements a host method that takes or returns an `ArrayList`, a bridge converts. That was needed before too, since a view is no `ArrayList`.

### 2. Host maps and sets that a script may change are written directly, but only with simple keys

The design copied such a map into MVEL's table and wrote changes back before each call to the host. The reason was that a script can choose keys with equal hashes, on which some of the JDK's maps get very slow.
A map of the host is worse than one of the script, as it **stays slow after the script has ended.** The JDK copes if all keys with equal hashes are of one class that is `Comparable` to itself. With a mix it does not: the reviewer
stopped a `HashMap` after 4 s at 30,000 keys, `String` and `Long` in turn. The same with `LocalDateTime`, and with `Hashtable` and any keys.

So a script can put, replace and remove entries only if

1. the class of the host's collection is **exactly** `HashMap`, `LinkedHashMap`, `ConcurrentHashMap`, `HashSet`, `LinkedHashSet`, or a `TreeMap` or `TreeSet` without a comparator;
2. the key is a `String`, `Integer`, `Long`, `UUID` or an enum constant;
3. all keys in it are of the same class; for enums their declaring class counts, as constants can have classes of their own. A script never puts in null; a null that is there is skipped.

To know the class, the keys are looked through once, and charged. The class is kept with the size after our last change: if the size differs at the next change, the host or another session was there, and they are looked through again. In an empty
map the first key decides, also within one `putAll`. Two threads that write to one map at the same moment can still mix the classes; the documentation says so.

Then the worst case is about 2 µs for each put or remove (50,000 keys with one hash, `String`, `Long`, `UUID`; `HashMap`, `LinkedHashMap`, `ConcurrentHashMap`, `TreeMap`; Java 17 and 25). It is charged 4 steps, and the length of a text. Everything else is refused, with a
message that says which rule was broken, and the application can grant a method of its own instead. No copy is needed, and the host sees each change at once.
Lists have no such limits.

### 3. Memory counts what is made, not what is alive

Java does not say when an object is gone. So the 64 MB are the sum of all that a script made in one evaluation, also if most of it is garbage. This is the same on each run and each JVM. The design says "estimated": it is an estimate of bytes, but always the same one. A long script that makes many small lists needs a higher limit in
its policy; `SandboxUsage` (design 9.3) will show how high.

### 4. A step takes at most a microsecond

What one step is worth is our choice. The rule: **no operation may take longer than 1 µs for each step it charges**, measured on a current machine with large inputs. So 1,000,000 steps stay near the time limit of 1 s, on which nobody can rely alone.
This holds for the script's collections and for exact classes of the JDK. For any other class of the host nobody knows what a call costs (it may read a database), so there the clock is read at each call.

| Work | Steps |
|---|---|
| Any call | 1, charged by the class itself. So the IR charges nothing for calls marked `direct` on collections |
| Element read, written, visited, compared | 1 each |
| Entry visited in a chain of the table | 1 each |
| Elements only moved in memory (`add(0, x)`, growing) | 1 for each 64 |
| Characters compared, hashed, copied | 1 for each 64 |
| Put, replace, remove in a host map or set | 4, and the length of a text |
| `get(i)` on a host list that is not `RandomAccess` | 1 for each 16 elements from the nearer end |

Memory includes the growing of arrays and of the text in `toString`, and the copies that sorting needs. 16 bytes for an object plus 8 for each field or slot, whatever the JVM really uses. The numbers are part of the policy's fingerprint, as they decide which script is stopped.

## The classes

All in the new package `org.mvel3.sandbox.runtime` in `mvel3-core`. Public only where generated code has to reach it.

| Class | What it is |
|---|---|
| `Meter` | Counts for one session: steps, depth, memory, time. Belongs to one thread |
| `LimitReached` | The internal `Error`. Names the limit |
| `Values` | `equal`, `hash`, `compare`, `text` for any object, counted |
| `Others` | Interface: the same four for what is no value (host objects, script objects), and wrapping and copying of host objects. The default refuses. Filled in when policies are enforced |
| `ScriptCollection` | Base of all: its meter, the number of changes, the lock |
| `ScriptList` | Base of the lists. `ScriptArrayList` for `ArrayList`; `FixedList` for `List.of`, `nCopies`, `singletonList`; `ArrayView` for `asList`; `SubList` |
| `Table` | Hash table that keeps the order of insertion. Used by the next two |
| `ScriptMap` | Base of the maps. `ScriptHashMap`, and `ScriptLinkedHashMap` as its subclass; `FixedMap` for `Map.of`; `ScriptTreeMap` |
| `ScriptSet` | The same for sets |
| `ScriptDeque` | `ArrayDeque` |
| `HostObjects` | For each session: which host collections have come in (by identity), with the lock and views of each. Its entries, and the numbers for identity hashes, are charged as memory |
| `HostList`, `HostCollection`, `HostSet`, `HostMap` | Views of what comes from the application |
| `Boundary` | `enter(Object)`: wraps what comes in. `leave(Object)`: copies what goes out |
| `ScriptCollections` | Static methods for the IR to call: `newArrayList(meter)`, `listOf(meter, ..)`, `sort(meter, list)` |

### `Meter`

```java
public final class Meter {
    void steps(long n);        // throws LimitReached, also each time after a limit was reached
    void allocate(long bytes); // before the memory is taken
    void enter();  void exit();// depth
    void close();
}
```

- A collection keeps a reference to its meter, so no `ThreadLocal` is read on each call.
- Each call checks the thread and that the session is open. So a list that a script managed to keep is refused later.
- The clock is read once for every 1,024 steps charged.
- Sums are kept from overflowing: a negative or huge `n` counts as over.
- A meter inside another starts with no more than the outer one has left, in steps, memory, depth and time. While both are open, both are charged, in blocks. Closing never
  hides an exception that is on its way.

### Rules for each operation

1. **Charge, then work, then change.** If the limit is reached, the collection is as it was before. For a host collection this matters most, as it lives on.
2. **Whatever may run code of the script or the host locks the collections it reads:** receiver, arguments, both sides of `equals`. Changing a locked collection is an `IllegalStateException`. A `finally` unlocks. The lock is a
   number, as callbacks can nest, and belongs to the collection itself, not to a view of it. This covers
   `removeIf`, `sort`, `computeIfAbsent`, and `contains` with a key whose `equals` is script code.
3. **An iterator notices changes** as in Java, with a `ConcurrentModificationException`.
4. **Nothing of the JDK is handed a collection or function of the script,** with two exceptions, in which all work goes through a comparator of ours that charges:
   `Arrays.sort` on a private array, and a private `java.util.TreeMap` in `ScriptTreeMap`. Host collections get only what went through `Boundary.leave`.
5. **Changing many elements of a host collection** (`addAll`, `putAll`, `removeIf`, `replaceAll`, `sort`, `retainAll`) has three parts: run all callbacks and convert all elements into a private array; check keys and nulls and charge everything; then apply, with no
   script code and no limit in between. If a host class of its own throws in the third part, it may be half changed. We cannot prevent that, and say so.
6. **Messages of exceptions never contain objects of the script.**
7. **The inherited default methods of the interfaces are all overridden** if a script can call them: `List.sort`, `Map.merge`, `Iterable.forEach`. They would be right, but not charged fully.

### `Values`

- Texts, numbers, dates: the JDK's methods, charged by size. An enum has the hash of its name, so it is the same on each run.
- Collections, entries, `Optional`: element by element, with one level of depth each. A shared part counts each time it is reached, so 27 times `l = List.of(l, l)` stops at the limit. A list that contains itself does as well.
- Results are those of Java: `[1].equals([1L])` is false, and the hash of a list is `31 * h + hash(e)`. The rules of MVEL for `==` do not apply inside collections, as today.
- **Objects of a class that has the `equals` and `hashCode` of `Object`** are compared by identity, without a grant, since no code of the host runs. The hash is a number in order of first use. So
  `lines.contains(line)` and `list.remove(order)` work for ordinary classes.
- Anything else goes to `Others`.

### `Table`

Chained buckets, and a list through all entries in the order they came. Going through it never touches the buckets, so a map that was once large costs nothing later. `clear()` starts with a small array. Keys with equal hashes make a long chain, whose entries are
charged: with 1,000,000 steps that ends at about 1,400 such keys. Capacities given by the script are a hint of at most 1,024.

### Views

- What a view returns goes through `Boundary.enter`, so a list in a list is a view too. By its class at run time, not its declared type.
- **One host collection has one state for each session,** kept in `HostObjects`: lock, checked key class, one view for reading and one for changing. So `order.lines.removeIf(x -> { order.lines.clear(); .. })` is noticed, and
  `order.lines` is the same object each time.
- **Elements of a collection are always views for reading,** also if the collection itself may be changed.
- `contains` and `indexOf` of a list go through the elements with `Values.equal`.
- **`get`, `containsKey` and `contains` ask the host's collection,** whatever its class, so a case-insensitive `TreeMap` answers as it does in the host. The key has gone through `leave` first. If its `equals` or `hashCode` would need a grant, it is
  refused. A `ClassCastException` or `NullPointerException` of an exact class of the JDK means "not found"; from any other class it is passed on like an exception of a host member. A comparator in a host collection is code of the host, like the collection.
- **A key of another simple class than the map's is "not found" without asking.** With 50,000 colliding `String` keys, `get` of a `Long` with the same hash took 0.4 to 1 ms, as the JDK searches the whole tree. If the class of the map's
  keys is not known, the clock is read at each lookup. The hash of a key that is a collection is charged first.
- `get` on a `LinkedHashMap` in access order changes that order, as each read does in Java. This is documented, not prevented.
- The object behind a view can be reached by the IR. **Open, for the step that enforces policies:** how `total()` is called on a host class such as `OrderLines extends ArrayList`, if it is granted. This plan always makes a view (design 6.4).

### Leaving

| What | Where to | Leaves as |
|---|---|---|
| View for changing | Anywhere | The host collection behind it |
| **View for reading** | Result of the evaluation | The host collection behind it |
| | Argument of a host member, by the type of the parameter: | |
| | `Object`, `Iterable`, `Collection`, `List`, `Set`, `Map`, `Sorted…`, `Navigable…` | The matching `Collections.unmodifiable…` of it |
| | `Deque`, `ArrayList` or another class of the JDK | A copy in that class, if this plan has one, else refused |
| | A class of the application, such as `OrderLines` | Refused, until the open question above is settled |
| | Setter, field, variable, element of a host collection | A copy |
| Part of a host collection (`subList`, `keySet`, `values`, `entrySet`, entry) | Anywhere | A copy |
| Collection of the script | Anywhere | A copy in the JDK's classes |

**What is inside** a collection, entry, `Optional` or array leaves by the row for the destination of the outermost one, so `service.set(List.of(order.lines))` does not hand out the raw list. **What a lambda or script object returns to the host** counts as an argument of
type `Object`, or of its declared type.

The copies are needed: with `other.notes = order.lines` a script could otherwise turn a list that it may only read into one that it may change.

Copies: lists become `ArrayList`, or an unmodifiable one (which can hold null) if they could not be changed. `HashMap` becomes `LinkedHashMap`, to keep the order; sets likewise. `TreeMap` stays one if it has the natural order, else it becomes a `LinkedHashMap`, or is refused if the host
declares `TreeMap`. **If a collection of the script is copied, its keys go through a new `Table` first:** that charges for equal hashes, also for keys that were never hashed because a comparator sorted them, and if two keys have become equal, the copy is refused and no entry is lost in silence.
A map or set of the *host* is copied by the JDK, since its keys are the host's own; the script did not choose them, and may have no grant for their `equals`. Each entry is charged, and the size is compared afterwards too.
Shared parts are copied each time and charged; nesting is limited by `resultDepth`. What `Others` does not let through (lambdas, script objects) is refused.

## Steps

Each step ends with its tests passing and a commit. The review of the code comes after 5 and after 9.

1. **`Meter`, `LimitReached`.** Done.
2. **`Values`, `Others`** for scalars and host objects. Done.
3. **`ScriptList`** and its subclasses, with iterator and sorting; `Values` for lists. Done.
4. **Measure a loop over a list** against `ArrayList`. If it is much more than 10 % slower, the way of charging changes now, before anything else is built on it. Done, see "What was measured".
5. **`Table`, maps, sets**, with the views `keySet`, `values`, `entrySet`; `ScriptTreeMap`, `ScriptDeque`. Done.
6. **`Boundary`, `HostObjects`,** leaving. Done.
7. **Host views for reading.** Done.
8. **Host views for changing:** lists, then maps and sets with decision 2. Done.
9. **`ScriptCollections`,** and the test that nothing in `values.txt` is missing. Done.
10. **Measure** decision 4 for each operation. Documentation: also the design (6.2, 6.4, 8.1, 8.3) and rule 2 of the values list. Done, see "What a step costs".

## Tests

1. **The same as the JDK.** Random sequences of operations on ours and on the JDK's class, with the same seed, compared after each: result, exception class, content, order, hash, text. The JDK's side is `LinkedHashMap` for `HashMap`. Among the keys: some with equal hashes, of mixed classes, null, `NaN`, `-0.0`, and lists that are
   changed after they were put in. Several seeds in each build, many more by hand.
   Differences that are wanted are in a list in the test, with the reason, such as `nCopies(1_000_000_000, x)`, which is free in Java and refused here.
2. **Nothing is missing.** For each instance member that `values.txt` gives to these types, our class has a method of its own, not a default one of the JDK. For each static member and constructor there is one in `ScriptCollections`. Members of streams are in a list of exceptions until that step.
3. **Everything charges.** The usual operations, on 10 and on 1,000 elements: the steps grow as the table in decision 4 says (`CostTest`).
4. **Attacks,** each with the end that is expected (over the limit, refused, or a result) and at most so many steps: all that concern collections in "What was measured" of the values list, all of the review below, a list in itself, `subList` of `subList` 100,000 times (is allowed; it
   keeps an offset, no chain), a comparator without order. A generous timeout guards only against hanging.
5. **Changes while in use:** each operation that calls back, with a callback that changes the receiver, the argument, the list behind a `subList`, the same host list through a second `order.lines`, or through a member of the host, or throws. Afterwards the lock is open and the content is right.
6. **The limit at each point.** A sequence of operations is run with a limit of 1, 2, 3 … steps. After each stop, a host collection is in the state before or after an operation, never between. The same with a host collection
   that throws at the n-th change, where the state is written down in the test.
7. **The same number of steps** on Java 17, 21 and 25: stored numbers for a fixed set of calls (`CostTest`).
8. **Outside its session,** or on another thread, each class refuses each call.
9. **Host views:** nothing changes a host collection through a view for reading, including iterator, entry, `subList`, nested ones, and by sending it out and reading it back in each way of the table above, alone and inside a list, a map, an `Optional` and an
   array, and as the result of a callback. An empty host map that an outer and an inner session write to. A map whose keys have no granted `equals`. Host collections that throw, that are changed by the host while a script goes through them, and that are no `RandomAccess`.
10. **No cost without a policy:** `EngineDoesNotKnowSandboxTest` covers the new package.

## Risks

- **It is much code that copies behaviour of the JDK.** Test 1 is there for this, and no member is added that `values.txt` does not have.
- **The cost for ordinary scripts with a policy.** The aim is 10 % on a loop over a list (design 13.9), and the reviewer doubts it. Hence step 4. Charging in blocks for iterators is the first thing to try.
- **Host maps with rules on their keys** are the part with the most special cases. If it proves too much in step 8, changing host maps and sets is left out of the first version: lists only.
- **`TimSort` and `TreeMap` may compare in another order in a later JDK,** which changes the number of steps. Test 7 shows it; then we write our own merge sort.

## Review of draft 1

Three blockers and eight major findings, all taken over except where noted. Blockers: host maps made slow by keys of mixed classes; copies on leaving that were not charged and could lose entries; views for reading that could be made changeable by assigning them. The others: locks on
views instead of collections, half-changed host collections, lookups that differed by kind of key, `instanceof`, `equals` for ordinary host classes, slow host classes. How granted members of a host *collection* class are called is left open. The reviewer suggested
leaving out changing host maps at first; decision 2 is narrow instead.

## Review of draft 2

The same reviewer: no blocker, six major findings, all taken over. Lookups with a key of another class; a check of the key class that could be out of date; copies of host maps refused for no reason; views inside other collections; parameters that no view fits; enums whose constants have bodies. The found and
fixed cases are tests. **Draft 3 has not been reviewed again.**

## What was measured

A list of 1,000 `Integer`, Java 21, each case in a JVM of its own, median of 15 runs, by hand and without JMH. Nanoseconds for each element:

| Loop | `ArrayList` | `ScriptArrayList` |
|---|---|---|
| Only adds up the numbers | 0.46 | 3.25 |
| The same with `get(i)` and `size()` | 0.51 | 3.95 |
| Makes a text of each and takes its hash | 24.9 | 25.6 |
| Adds up `BigDecimal` | 15.3 | 15.3 |
| `add` to a new list | 6.8 | 6.9 |
| `sort` of a list that is sorted already, with a comparator | 1.1 | 3.2 |

So an element costs about 3 ns more, on Java 17 and 25 as well. **The aim of 10 % is met as soon as the loop does something, and missed by far for a loop that only adds up numbers:** there it is 3 µs more for each 1,000 elements. We leave it so. Charging in blocks of 64
saved 0.9 ns, but then a loop that ends early is charged too much, and an iterator would go on for a while after its evaluation has ended.
The IR's own check in each loop turn is not in these numbers. **When the IR builds a for-each loop over a list of ours, it should charge the turn and the element together,** as one step instead of two.

### What a step costs

By hand, without JMH: about 30 to 60 operations on each kind of list and map, ours and the host's, and on long texts and numbers; with 10 and with 20,000 or 50,000 elements, on Java 17, 21 and 25. Several JVMs ran at once, so the times are rather too high than too low.
**With large inputs the slowest are about 0.6 µs for each step** (looking up all keys of a large map, where the memory is slow), most are below 0.1 µs. So 1,000,000 steps of this kind take well below a second. With 10 elements single results went up to 3.4 µs for a step, in code that was not compiled yet.

Four things broke the rule or the memory estimate, and are fixed:

- `toString` of a `BigInteger` with 1,000 digits took 2.1 µs for each step. It charges three times as much now, which gives 0.14 µs. Its memory was charged at a fifth.
- Clearing a `ConcurrentHashMap` of the host that had been large took 28 µs for one step. It charges by size now, and clearing an empty one does nothing.
- The text of a list or map took up to 2.4 times the memory that was charged; now at most 1.3 times.
- `addAll` to a `LinkedList` of the host took 1.5 times the memory that was charged; now 1.1 times.

**One exception stays: `add` to an `ArrayList` of the host whose array is full.** Java then copies the whole array: 50 µs and 300 kB for 50,000 elements, for which we charge 2 steps and 40 bytes. We cannot see from outside whether the array is full. The next time comes only after half as many elements were added, so on average it is little.

Small objects that live only during a call, about 40 bytes for a lookup in a host map, are not charged either.

## Where the code differs from the plan

- `subList` keeps its parent as well as its offset, since in Java a change through a part of a part keeps its parent usable. Reading needs no chain; a change costs a step for each level.
- A list that cannot be changed refuses each attempt, also one that would change nothing.
- Adding nothing with `addAll` is no change, so it does not end a loop that is in use.
- If an operator of `replaceAll` throws, nothing is replaced.
- **`forEach` locks nothing.** It is like a loop: elements can be replaced meanwhile, and adding or removing ends it with a `ConcurrentModificationException`. The plan had a lock, but `map.entrySet().forEach(e -> e.setValue(..))` is common in Java.
- `Table` and `ScriptSet` have other names: `TableMap` is the base of the maps that hash, and a set is the `keySet` of a map of its own (`KeySet`), so there is only one way to search.
- `addAll` and `putAll` make one change after the other, so a limit or an exception can leave some of them made, as in Java. For host collections rule 5 still holds.

- `hasNext()` charges nothing, as it would double the cost of a loop. Each turn of a loop is charged anyway, by `next()` or by the IR.
- `ScriptTreeMap` searches only once for each change. The JDK's map needs a second search; the comparator repeats its answers there.
- Meters that are open inside each other share the depth, since they share a stack.

- `HostObjects` is a map inside `Boundary`. A host map or set is a `ScriptMap` that looks things up in the host's (`HostTable`); so `keySet`, `equals`, printing and the refusal of changes are the same code as for the script's own.
- **A `LinkedList` comes in as a list that is also a `Deque`,** since much code declares it as a queue. `HostEnds` has the methods of a deque for reading.
- A change by the host during a loop is noticed by the size, or by the host's own iterator. If the host replaces an element, the loop simply sees the new one.
- One host collection has two locks, one in its view for reading and one in that for changing. A change asks both.
- **What a member of the host gets for a view for reading cannot be changed at any depth** (`ReadOnly`; agreed by the owner). Those of `Collections` hand out what is inside, which the member could put somewhere that the script may change. A parameter
  of type `SortedMap`, `NavigableMap` and so on gets a copy, with the same comparator. A view for *changing* is passed as the collection itself, with all that is in it.
- `ChangingHostList` is for changing lists; a map or set has one class for both (`HostTable`). A `Deque` that is no list can only be read.
- Sorting, `replaceAll` and `removeIf` keep the elements as the same objects. What the script puts in is a copy, and `computeIfAbsent(k, ..)` gives what is in the map then, for reading. So `computeIfAbsent(k, x -> new ArrayList()).add(1)` is refused, and does not get lost.
- For a lookup in a host map or set, the clock is read each time, whatever the class of its keys.

- **The static methods are in two classes,** and take the evaluation (`Values`) first: `ScriptCollections`, and `ScriptComparators` for `Comparator`, `Map.Entry.comparingBy..` and `Collections.reverseOrder`. The names are `newArrayList`, `listOf`, `mapCopyOf`, `entryCopyOf`;
  those of `Collections`, `Arrays` and `Comparator` stay as they are. All forms of `of` take one array, for maps the keys and values in turn.
- **The default methods of a comparator are there too:** for `c.reversed()` the IR has to call `ScriptComparators.reversed(values, c)`, also if `c` is a lambda of the script. Those of the JDK give comparators that charge nothing: 33 times `c = c.thenComparing(c)`, then one call, never ends.
- Of `Arrays` only `asList` is there. The rest belongs to the step for arrays.
- **A comparator or function of the host must not reach these classes as it is,** as they call it without asking for a grant. That is for the step that enforces policies.
- `emptyList().sort(null)`, `Collections.reverse(List.of(1))` and the like are refused, as each change of a fixed list. `Collections.addAll` adds all or nothing to a collection of the host.

## Review of the code of steps 1 to 5

No blocker, two major findings, both fixed: `ScriptTreeMap` could remove or replace the wrong entry if a key had changed since it was put in, and an outer and an inner evaluation that call each other had nearly the full depth each time. Of the minor ones all are fixed, except that `hasNext()` stays free (above).
It ran 174,357 random seeds with 17 million callbacks that called back, threw and hit limits, and found no broken collection. **For step 9:** `Comparator.naturalOrder()` and `reverseOrder()` must be ours, as those of the JDK would call `compareTo` of host classes directly.

## Review of the code of steps 6 and 7

No blocker; no way was found to change a host collection directly or to get one raw. Five major findings, all fixed: lambdas and objects of the script reached the host as keys of a lookup; some collections of the JDK (`Set.of(a, b)`, `Hashtable`, entry sets, keys that are sets)
call `equals` of what is in them, so there we go through the elements ourselves; `containsKey` called the host's `get`, which can load a value; the clock was not read for `size()` and new iterators of slow classes; a `LinkedList` could not be passed on as a `Deque`.

What stays, and has to be known:

- **A wrapper of the JDK hides what is inside it.** `Collections.unmodifiableSet(Set.of(a, b))` still calls `b.equals(x)` with a key of the script, always a value or a copy.
- Copies of maps and sets are made by the JDK, which may call `compareTo` of keys with equal hashes, though only `equals` and `hashCode` were asked for.
- `list.contains(list.get(0))` is false if the element is an array, as each read copies it.

## Review of the code of step 8

One blocker, four major and six minor findings. Fixed:

- **Blocker: in a list from `reversed()` (Java 21) `removeIf` and `sort` changed the wrong elements,** as the JDK goes through it from the end. The bulk methods of the host are now only used for `ArrayList`, `LinkedList`, `CopyOnWriteArrayList` and `Arrays.asList`; all others are changed by position.
- A change by the host, or by an evaluation inside this one, that kept the size was not noticed, and the wrong entry could go. Now the elements are compared with those that were seen, just before the change.
- An evaluation inside this one could put keys of another class into the map without the outer one looking again. The meters tell each other now.
- An entry that was read before another change did not store what it was given. It is now as live as in Java.
- An `Iterator` of the host came in as it is, with raw elements and `remove()`. It is wrapped now. A stream of the host is refused until streams are built.
- Also: arrays that a function changed in place are stored; no limit after an iterator's `remove()`; removing in a loop over a `LinkedList` is not quadratic; views for the host of `map.values()` equal each other; `descendingIterator().remove()` works.

What stays, and has to be known:

- If a *member of the host* replaces keys of a map by as many of another class, the next change does not notice. Looking at all keys after each call of the host would make loops quadratic.
- `replaceAll` and `sort` end a loop that goes through the same host list, also a `LinkedList`, where Java goes on.
- `map.putAll(map)` replaces a collection in it by a copy. A list with an array in it gets a new array from `replaceAll`.
- Entries of maps other than the JDK's usual ones show the value they had when they were read.

## Review of the code of step 9

This review also looked at the fixes above. One blocker, eight major and six minor findings. Fixed:

- **Blocker: an iterator that a host member made of a view that the script had passed to it** came back as it was, with raw arrays and without charging. Only iterators of the script's own collections come in unchanged now.
- `reversed` and `thenComparing` on 100,000 nested `nullsFirst` ended in a `StackOverflowError`. They count depth now.
- `removeIf` on a list that cannot become shorter, and `replaceAll` on one that refuses a value, left the host's list half changed. What was replaced is put back now.
- `list.remove(x)` removed another element if a granted `equals` had moved it. It is noticed now.
- `list.set(..)` and then `iterator.remove()` in the same loop failed. That was a mistake in a fix of step 8.
- An entry of a host map showed old values in `toString`, `equals`, copies and results.
- Of two evaluations inside each other, only the outer one noticed that the other had changed the class of the keys. Now both do.
- Two ways to work much longer than the steps say: a `CopyOnWriteArrayList` inside a wrapper, where the clock is read for each element now, and thousands of nested parts of a `LinkedList`.
- `Collections.reverse` ends no loop, as in Java; `replaceAll` on a host map notices a value that the host changed meanwhile; a `ConcurrentHashMap` can be changed in a loop; `disjoint` with null.

What stays, and has to be known:

- **An entry that was kept writes to the map as long as its key is there.** In Java it can lose the value without a word, when a `HashMap` with many equal hashes rebuilds its entries or when the key was removed and put in again. In a `LinkedHashMap` that can still happen here.
- A `CopyOnWriteArrayList` of the host cannot be changed in a loop that goes through it, and a part of its `reversed()` cannot be used after `removeIf`. Both end with a `ConcurrentModificationException`; nothing wrong is changed.
- If such a slow list goes over the time, putting the old elements back takes about as long again.
- A granted `hashCode` or `equals` that itself changes the host's map is like any other member of the host: keys replaced by as many of another class are not noticed.
- `newTreeMap(naturalOrder()).get(null)` on an empty map throws a `NullPointerException`; Java gives null.

## Agreed before building

1. Classes of our own instead of subclasses (decision 1).
2. In host maps and sets, a script can change only entries with simple keys of one class (decision 2).
3. Memory counts everything made, not only what is alive (decision 3).
