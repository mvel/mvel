# Sandbox Policy Implementation Plan

**Focal issue:** #504. **Design:** `docs/specs/issue-504-sandbox-policy/2026-12-29-sandbox-policy-design.md`, sections 6.1 to 6.3, 6.5, 6.6
and 9.4. This is step 3 of its section 15. It does not need the common IR.

**Goal:** `SandboxPolicy` as data: grants, features, limits, `VALUES`, the description of types, `describe()` and `fingerprint()`.

**Not in this plan:** anything that enforces a policy. No check, no limits at run time, no `.sandbox(policy)` on `MVELBuilder`. Also left
for the steps that use them: `allowOperator`, `allowSchema`, `SandboxListener`, `SandboxRule`, `SandboxUsage`, environments.

> **Danger: a policy that does nothing looks like protection.** So nothing in this step takes a policy and runs a script. The Javadoc
> of `SandboxPolicy` starts with "Not enforced yet", and `SECURITY.md` stays as it is.

**Status:** the code is done (2026-12-29); the full build on each JDK is left to do. The section at the end says where the code differs from the plan.

## Rules for all tasks

- Java 17, JUnit 5, AssertJ. All code is in the new package `org.mvel3.sandbox` in `mvel3-core`. No new dependency.
- **No existing class of the engine changes** (design, 9.4). Task 1 tests that none refers to the new package.
- Tests first. Each task is one commit with `Refs #504`, and leaves the build green on Java 17, 21 and 25.
- Tests are in `org.mvel3.sandbox`, not in the TCK, since no script runs yet. They use themed examples (orders, customers).
- One test class: `mvn test -pl mvel3-core -am -Dtest=SandboxPolicyTest -Dsurefire.failIfNoSpecifiedTests=false`

## Decisions made here

The design leaves these open, or differs. The owner has agreed to them.

1. **How `read("total")` finds its member.** Today the modes differ: compiled scripts take a public field first (`MVELToJavaRewriter`,
   `ClassUtils.getFieldOrAccessor`), the interpreter the getter. The policy looks for a record component, `getTotal()`, `isTotal()` if it returns
   `boolean` or `Boolean`, and a public field. **If there is more than one, `build()` fails and names them,** since any choice would give a script
   another meaning in one of the modes. The author then names the member: `readFrom("active", "isActive")`; a public field is named by its
   own name. The script still writes `order.active`. The same holds for `write`, with a setter and a public field, and
   `writeTo("active", "setActive")`. An `is` method with another result type is no candidate, nor is `total()` on a class that is not a record.
2. **Members of types in `VALUES`, and of all their supertypes, cannot be granted.** `allow(String.class, m -> m.call("getBytes"))` would run
   without being charged, and so would `contains` of `AbstractCollection` on a script's list. The message suggests a member of the host.
3. **Never granted, besides 6.2 of the design:** `getClass`, `wait`, `notify`, `notifyAll`, `sun.misc.Unsafe`, and every type that has a class or
   package of 6.2 as a supertype. MVEL's compiler is a list of packages, not all of `org.mvel3`.
4. **The name of a policy is not part of its fingerprint.** Two policies with the same rules have the same one. Section 12 of the design
   says "everything in the policy" and is changed.
5. **All mistakes come at once:** `build()` throws one `IllegalArgumentException` that lists them.
6. **`m.constant("OPEN")` grants enum constants and static final fields.** The design has no grant for them. `read` and `write` never take a
   static member.

## Classes

| Class | What it is |
|---|---|
| `SandboxPolicy`, `SandboxPolicy.Builder` | The policy: immutable, safe to share. `named`, `VALUES`, `HOSTILE` |
| `MemberGrants` | The `m` in `allow(Order.class, m -> ..)`: `read`, `readFrom`, `readMutable`, `write`, `writeTo`, `call`, `construct`, `constant`, `implement` |
| `Limits` | A record: all limits of 8.1, and those for values: digits of a number (1,000), scale (±10,000), length of a text that becomes a number or date (1,000), number of tokens, nesting of a result |
| `Feature`, `Guarantee`, `Charge` | Enums: 6.5 and 10.1 of the design, and the words of the values list |
| `TypeDescriptions` | All types of a policy, by name. Finds properties, methods, constructors and constants, also those granted on supertypes |
| `TypeDescription`, `MemberDescription` | Records made of strings, numbers and enums. No `Class`, no `Method` |
| `ValuesList` (package-private) | Reads `values.txt` |
| `PolicyText` (package-private) | Writes a policy as text in a fixed order. For the fingerprint, and later for the message `compile` |

**Descriptions hold no `Class`,** since they go to another process. The policy keeps the link from a description to its `Method`, `Field` or
`Constructor` apart, for the host's side.

**What a description must hold** is what the solver has to answer (compare `SchemaTypeDeclaration`):

| | |
|---|---|
| `TypeDescription` | Binary name; class, interface, enum or record; abstract, final, sealed; supertypes and type parameters with their arguments and bounds; the functional method; names of enum constants; record components; `nameable`; `implementable` |
| `MemberDescription` | Kind; name in MVEL and in Java; owner; declaring type; erased parameter and result types; generic signature; exceptions; static, abstract, default, varargs; mutable; `Charge` |

**Types that are only mentioned** (supertypes, parameters and results without a grant) are described without members, and a script
cannot name them. `LocalDate.isAfter(ChronoLocalDate)` could not be resolved otherwise.

---

## Batch 1: grants

### Task 1: Builder, enums, limits, and the guard for 9.4

- [x] `EngineDoesNotKnowSandboxTest` reads each class in `target/classes` with ASM and fails if one outside `org/mvel3/sandbox` refers to that package.
      A second test proves that it can fail: it reads a class of the test sources that does refer to it.
- [x] `LimitsTest`: the defaults are those of 8.1 and of the values list. A limit of 0 or below fails. Depth for host members above
      the depth fails.
- [x] `SandboxPolicy.named("pricing").build()` gives an empty policy. Several mistakes are reported in one exception. The policy cannot be
      changed: not by the builder after `build()`, and not through a returned collection.
- [x] `HOSTILE` requires the three guarantees and grants nothing.

### Task 2: Which types can be allowed

- [x] `allow(Order.class)` without members builds: the type can be named, and has no members.
- [x] These fail: primitives, arrays, `void`, anonymous and hidden classes, a class that is not public or is nested in one that is not, a
      package that its module does not export, two classes with the same name from different loaders.
- [x] What can never be granted (decision 3): a parameterised test with one type for each class and package of 6.2, and subclasses of
      `ClassLoader` and `Thread`. The message names the reason.
- [x] **No host class is initialised:** a class with a static initialiser that sets a flag is allowed, and the flag stays unset.

### Task 3: Members of a host type

- [x] The example of 6.1 builds, still without `VALUES`.
- [x] `Object.getClass` as `call` and as `read("class")` fails (decision 3).
- [x] `read`: getter, `is` method, record component, public field, a getter inherited from a class or an interface, a name that does not
      exist, and several candidates: `isActive()` with `getActive()`, and a public field with a getter. Both fail with `read` and work with `readFrom`.
- [x] `write`: setter, public field; a final field fails; a setter with a public field fails, and works with `writeTo`;
      overloaded setters fail unless one takes the type that `read` gives.
- [x] `call` and `construct`: the exact erased signature. A wrong one fails, and the message lists the signatures that exist.
- [x] `constant` (decision 6). Its value is not read here, as that initialises the class. It is read when the policy is first used to compile
      (8.4), since `case` labels need it. The flag of Task 2 stays unset.
- [x] **Bridge methods.** One is skipped only if the same class declares the method that it leads to: with `StringBox extends Box<String>`,
      `call("set", Object.class)` fails and names `set(String)`. A public class that inherits `getTotal()` from a class that is not public has *only* a
      bridge, which is accepted. A public field or method that is declared in a type that is not public, and has no bridge,
      fails. Default methods of an interface that is not public are such a case.
- [x] On an interface, `toString`, `equals` and `hashCode` are looked up on `Object`, as `getMethod` does not find them there.
- [x] **Collections (6.4):** a class in `java.*` that implements `List`, `Set`, `Deque` or `Map` is described as the first of these that fits,
      also inside type arguments. Classes of the host stay as they are. `readMutable`
      fails unless the result is a collection or map.
- [x] `implement()` fails without `Feature.HOST_CALLBACKS`. Abstract methods of the type are described, but cannot be called without a grant.
- [x] `warnings()` lists members that take or return a type of 6.2, also inside arrays and type arguments (`List<Class<?>>`).

### Task 4: Lookup and `include`

- [x] `types().property("com.acme.Order", "total")` gives its getter.
- [x] A grant on `Person` is found from `Customer extends Person` if both are allowed. If only `Customer` is allowed, it is not there.
- [x] `include` adds grants, features, requirements and `writeVariables`, but no limits. `read` in one and `readMutable` in the other gives
      `readMutable`, with a warning. The order of `include` and `allow` makes no difference.
- [x] A type that is only mentioned has no members and cannot be named.

## Batch 2: `VALUES`

### Task 5: Read the list

`values.txt` moves from the design folder to `mvel3-core/src/main/resources/org/mvel3/sandbox/`, so there is one copy. The documents link to it.

- [x] The parser reads each kind of line, with these rules: a reason after `--` may run over several lines; a refused name without brackets
      means all its overloads; `everything else` refuses what is not listed; `equals`, `hashCode` and `toString` are `elements` if a type does not
      list them; `implement` marks a type that a script may implement (rule 8). An unknown word, a type twice or a member twice in one
      type fails with the number of the line.
- [x] `Iterable`, `Iterator`, `List` and `CharSequence` cannot be implemented. `Comparator` and `Function` can.
- [x] Inheritance as in rule 10 of the values list: methods from supertypes, no constructors, no static members, and a refusal stays.
- [x] **Host types get nothing from `VALUES`.** The lookup from a host type never goes on into a type of `VALUES`. An `Order implements
      Comparable<Order>` has no `compareTo` and no `toString`, and `OrderLines extends ArrayList<Line>` has no `clear`, unless granted with `call`.
- [x] Decision 2: granting members of `String`, `AbstractCollection`, `Enum` or `ChronoLocalDate` fails.
- [x] Every allowed member exists in the running JDK. If not, loading fails.
- [x] `VALUES` is a light object whose content comes from a holder class, so the list is read when it is first used, not when
      `SandboxPolicy` is loaded.

### Task 6: The list stays complete and honest

The two checks that were done by hand become tests.

- [x] `ValuesListCompleteTest` asks the compiler for all public members of each type with `--release 17`, so it gives the same answer on every JDK.
      It fails if one has no decision, and names it.
- [x] `ValuesDirectMembersTest` calls each `DIRECT` member with hostile arguments and fails if the best of four calls takes more than 5 ms
      or allocates more than 1 MB. The trial used 0.05 ms and 100 kB; the test is wider so that a busy machine does not break the build. It
      runs in a daemon thread with a limit of 90 s for the whole test, since a member that never returns must fail and not hang. A
      second test proves that it can fail, with `ZoneId.ofOffset`, which allocates 2 MB.

## Batch 3: output

### Task 7: `describe()`

- [x] For the policy of 6.1 the whole text is compared with a file. It uses MVEL's syntax: `order.total`, `order.discount = ..`,
      `order.addLine(String, int)`.
- [x] Members of `VALUES` are given by name for each type, without overloads. The test prints the length, since the text goes into prompts.
- [x] The order is fixed, whatever order the grants were made in.
- [x] It names no type that is not granted, except as the type of a parameter or result.

### Task 8: `fingerprint()`

- [x] SHA-256 of `PolicyText`, as 64 hex digits. The same rules in another order, or under another name, give the same.
- [x] A parameterised test changes one thing at a time: each kind of grant, `readMutable` for `read`, a feature, a guarantee, each limit,
      `writeVariables`, the SHA-256 of `values.txt`, the version of the defaults. Each gives another fingerprint.
- [x] One policy has a stored fingerprint, compared on all JDKs. If it changes, someone has to mean it. Supertypes from the JDK are left
      out of it, though the message `compile` will have them, since `List` has another one on Java 21 than on 17.
- [x] The Javadoc says that it holds names of classes, not their loaders. A cache has to use the loader as well.
- [x] Line ends become `\n` before anything is hashed or compared, here and in Task 7, since Git may check files out differently on Windows.
- [x] Names cannot run into each other: `call("a", "b,c")` and `call("a,b", "c")` differ in the text.

### Task 9: Documents

- [x] `docs/DESIGN.md`: a short section on the package, saying that nothing enforces a policy yet.
- [x] Design document: decisions 1 to 6, if agreed, and step 3 marked as done.
- [ ] The full build runs: `mvn clean install`, on Java 17 and on the newest JDK of the CI.

## Done when

All tests pass on Java 17, 21 and 25, `EngineDoesNotKnowSandboxTest` holds, and no file under `mvel3-core/src/main/java` outside
`org/mvel3/sandbox` has changed.

## Where the code differs from the plan

A review of the code found these. Each has a test.

- **More types can never be granted:** `StackWalker`, `ServiceLoader`, `javax.tools`, JShell, JNDI, MBean servers, hidden deserialisation as in
  `MarshalledObject`, and `java.lang.foreign`. MVEL's `trait`, `oopath`, `shadow` and `operator` packages too: `ReflectiveDataAccessor` reads
  any property by its name, `getClass` included. A new package of MVEL fails a test until someone decides about it.
- **Descriptions have the descriptor of the JVM.** A script sees `save(ArrayList)` and `save(LinkedList)` both as `save(List)`. They cannot
  both be granted, and policies with one or the other have different fingerprints.
- **A property or call that a type gets from two supertypes with two meanings** makes `build()` fail, like decision 1. So does a granted
  static method or field that a subtype hides with one of its own.
- **The fingerprint covers types of the host that are only mentioned,** as grants for their supertypes hold for them.
- **`implement()`** also describes protected abstract methods, refuses types with abstract methods that a script cannot see, and warns
  about what an implementation receives.
- **MVEL's exceptions** in packages that are otherwise harmless cannot be named, as they extend `MVELException`. To be looked at when `catch` is
  checked.
- **Inner classes** cannot be constructed by a script. **`writeVariables`** takes only names that a script can write.
- **`describe()`** is compared with a text in the test, not with a file. With `VALUES` it has about 17,000 characters.
- **`ValuesDirectMembersTest`** allows 1 ms and 1 MB, for the best of up to 20 calls. It also fails if a member never gives a result.
- **Getters of `VALUES` are properties,** such as `date.year`. `length()` and `size()` are not.
