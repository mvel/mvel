# Adopt Permuplate for arity-varied types

**Issue:** mvel/mvel#717
**Date:** 2026-12-23
**Status:** Draft

## Context

MVEL3 has 7 hand-written Tuple records (`Tuple2`–`Tuple8`) in `mvel3-core` under `org.mvel3.units`. Each is structurally identical, differing only in arity (number of generic type params, fields, accessors). No Function, Predicate, or Consumer families exist yet.

Permuplate (`org.mvel.permuplate`) is now published as `1.0.0-alpha1` on GitHub Packages (#718). It generates arity-varied types from a single template at build time, producing zero-runtime-dependency source code.

## Goal

Replace hand-written Tuple records with Permuplate-generated classes, and add Function, Predicate, and Consumer type families — all from templates.

## Type families

### Tuple (replace existing)

**Template:** `BaseTuple` + `Tuple1` with `@PermuteExtendsChain`

**Design:** Classes with inheritance chaining, not records. Each TupleN extends TupleN-1, adding one typed field. Delegation via `super` for out-of-range index access.

```
BaseTuple (abstract)
  └── Tuple1<A> extends BaseTuple
       └── Tuple2<A,B> extends Tuple1<A>
            └── Tuple3<A,B,C> extends Tuple2<A,B>
                 └── ... through Tuple8
```

**Key property:** A `Tuple3<A,B,C>` IS-A `Tuple1<A>` — the same instance can be passed where any lower arity is expected. This enables OOPath progressive binding: traverse `a / b / c`, after matching `a / b` you have a Tuple2, extending to Tuple3 after matching `c` — same object, no copying.

**Each TupleN provides:**
- One typed field per arity level (via `@PermuteDeclr`)
- Typed getter/setter: `getA()`, `setA()`, `getB()`, `setB()`, etc.
- `get(int index)` — indexed access with delegation to super (via `@PermuteBody`)
- `get(String name)` — named access via name-to-index mapping for OOPath property navigation
- `set(int index, T t)` — indexed mutation with delegation (via `@PermuteBody`)
- `size()` — returns arity
- `as(T...)` — projection to target type via reflection
- Constructor: no-arg and full-arg (via `@PermuteParam`)

**Arity range:** Tuple1 is the template (`keepTemplate = true`), Tuple2–Tuple8 generated from it. Tuple0 hand-written inside BaseTuple.

**Migration:** Existing Tuple records (`Tuple2`–`Tuple8`) and sealed `Tuple` interface are replaced. All consumers must be updated — the types change from records to classes, and the interface hierarchy changes from flat sealed to inheritance chain. `component1`/`component2` record accessors become `getA()`/`getB()`.

**SignatureKey:** The existing `signatureKey` field for MVEL3's type system must be integrated into the template. Added as a field on `BaseTuple` (not per-arity), excluded from equality.

### Function (new)

**Template:** Standalone `@FunctionalInterface` interface.

```java
@FunctionalInterface
public interface Function1<A, R> {
    R apply(A a);
}
// through Function8<A,B,C,D,E,F,G,H,R>
```

**Arity range:** 1–8. Each adds one type param and one method param.

### Predicate and Consumer (new)

**Template:** Single cross-product template using `@PermuteVar` to generate both families from one source.

```java
@Permute(varName = "i", from = "1", to = "8", className = "${F}${i}",
         extraVars = {@PermuteVar(varName = "F", values = {"Consumer", "Predicate"})},
         macros = {"method=${F == 'Consumer' ? 'accept' : 'test'}",
                   "ret=${F == 'Consumer' ? 'void' : 'boolean'}"})
@PermuteAnnotation("@FunctionalInterface")
public interface PredicateConsumerTemplate<
        @PermuteTypeParam(...) A> {
    @PermuteDeclr(type = "${ret}", name = "${method}")
    void accept(@PermuteParam(...) A a);
}
```

**Arity range:** 1–8. Generates Consumer1–Consumer8 and Predicate1–Predicate8 (16 interfaces total from one template).

## Build wiring

### Maven plugin configuration

Add to `mvel3-core/pom.xml`:

```xml
<dependency>
    <groupId>org.mvel.permuplate</groupId>
    <artifactId>permuplate-annotations</artifactId>
    <version>1.0.0-alpha1</version>
    <scope>provided</scope>
</dependency>

<plugin>
    <groupId>org.mvel.permuplate</groupId>
    <artifactId>permuplate-maven-plugin</artifactId>
    <version>1.0.0-alpha1</version>
    <executions>
        <execution>
            <goals><goal>generate</goal></goals>
        </execution>
    </executions>
</plugin>
```

### GitHub Packages repository

MVEL3's POM (or `~/.m2/settings.xml`) needs the GitHub Packages repository to resolve Permuplate:

```xml
<repository>
    <id>github-permuplate</id>
    <url>https://maven.pkg.github.com/mvel/permuplate</url>
</repository>
```

### Template location

Templates go in `mvel3-core/src/main/permuplate/org/mvel3/units/`:
- `BaseTuple.java` — abstract base + Tuple0 + Tuple1 template
- `FunctionTemplate.java` — Function1–Function8
- `PredicateConsumerTemplate.java` — Predicate1–Predicate8 + Consumer1–Consumer8

Generated sources output to `mvel3-core/target/generated-sources/permuplate/`.

### No runtime dependency

Permuplate annotations are `provided` scope — they don't appear in the compiled output. Generated source files have zero Permuplate imports. This is a build-time-only dependency.

## Migration impact

### Removed files
- `mvel3-core/src/main/java/org/mvel3/units/Tuple.java` (sealed interface)
- `mvel3-core/src/main/java/org/mvel3/units/Tuple2.java` through `Tuple8.java` (7 record files)

### Consumer changes
- Record accessors `component1()`, `component2()` → `getA()`, `getB()`
- Record pattern matching (`case Tuple3(var a, var b, var c)`) → manual field access
- `Tuple` sealed interface → `BaseTuple` abstract class with inheritance
- Constructor: `new Tuple3<>(a, b, c)` → same (generated constructor takes all fields)
- Reifiable interface integration needs verification

### New files (generated)
- `Tuple1`–`Tuple8` (replace hand-written)
- `Function1`–`Function8` (new)
- `Consumer1`–`Consumer8` (new)
- `Predicate1`–`Predicate8` (new)

## Out of scope

- Context-parameterised functional types (ctx-first, ctx-last) — deferred to #720
- Supplier — zero-arity, no generation needed
- Cross-type generation (Function that destructures a Tuple) — deferred to permuplate#143
- MVEL3 `org.mvel3` → `org.mvel` package rename (#719) — independent issue

## References

- mvel/mvel#717 — this issue
- mvel/mvel#718 — Permuplate migration (prerequisite, completed)
- mvel/mvel#716 — Tuple-based MatchContext (blocked by this)
- mvel/mvel#720 — OOPath PathBuilder generation (follow-on)
- mvel/permuplate#143 — Cross-type generation enhancement
- `permuplate-mvn-examples/.../drools/BaseTuple.java` — inheritance-chained Tuple template
- `permuplate-mvn-examples/.../drools/FunctionalTemplate1-3.java` — cross-product functional interfaces
- `mvel3-core/src/main/java/org/mvel3/units/Tuple*.java` — existing hand-written types
