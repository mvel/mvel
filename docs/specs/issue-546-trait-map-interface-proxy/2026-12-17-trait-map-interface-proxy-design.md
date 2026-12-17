# Trait-Based Meta-Model and Typed Proxy System

**Issue:** mvel/mvel#546
**Date:** 2026-12-17
**Status:** Draft

## Overview

Implement a meta-model-first trait system for MVEL3 that provides type-safe, Java-like
syntax for accessing data in heterogeneous backing stores (Map, POJO, JsonObject, etc.).
Casting a value to an interface, abstract class, or meta-model-defined type produces a
proxy or generates accessor calls that delegate to the underlying data.

```mvel
// someMap = {"department": {"manager": {"name": "Alice"}}, "active": true}
((Employee) someMap).department.manager.name   // → "Alice"
((Employee) someMap).active                    // → true
```

The expression is the same regardless of whether `someMap` is a `Map`, a POJO, a
`JsonObject`, or a Casehub `Thing`. Type safety comes from the meta-model at compile
time. Only the access strategy varies underneath.

## Motivation

Three use cases drive this design:

1. **Type-safe access to untyped data** — Maps, JSON, document stores. Java-like property
   navigation syntax with compile-time type checking, zero data copying.

2. **Semantic ontological modeling** — entities dynamically acquire typed views based on
   their data. A knowledge graph node becomes a `Customer`, `Supplier`, or `Employee`
   based on its properties, not its Java class.

3. **Pluggable data types** — MVEL works natively over any data with a schema. The
   meta-model is the universal type system; backing stores are interchangeable.

## Architecture

```
Schema Source (Java interface / JSON Schema / abstract class / builder)
  → MetaModel registry
      → TypeDescriptor (name, properties, supertypes, optional Java type)
          → PropertyDescriptor (name, typeName, cardinality, required)
      → DataAccessor (pluggable get/set per backing-store type)
          → Proxy (JDK Proxy / ByteBuddy / direct accessor calls)
```

The meta-model is the vocabulary, not an engine. It captures type hierarchies and
property descriptions but includes no reasoning, rule evaluation, or inference logic.
Consumers (Casehub's trait rules, Drools' Rete, a future DL reasoner) layer reasoning
on top.

## Package and Module

- **Package:** `org.mvel3.trait`
- **Module:** `mvel3-core` — JDK Proxy and direct-accessor-call strategies integrate with
  both interpreter and transpiler. Abstract class proxy support (ByteBuddy) ships in the
  optional `mvel3-trait-bytebuddy` module (see §Dependencies).

SETTLED: JDK Proxy (interface traits) in mvel3-core with no new mandatory dependency; ByteBuddy abstract-class support in a separate optional module.

## Core API

### TypeDescriptor

```java
public record TypeDescriptor(
    String name,                                // "Employee", "Department"
    Class<?> javaType,                          // nullable — meta-model-only types have no Java class
    Map<String, PropertyDescriptor> properties,
    List<String> supertypes                     // ["Person"] — for hierarchy/subsumption
) {
    // Compact constructor — enforces immutability on all mutable inputs.
    // Required to prevent hashCode instability in HashMap-keyed caches.
    public TypeDescriptor {
        properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
        supertypes = Collections.unmodifiableList(new ArrayList<>(supertypes));
    }
}
```

- `name` is the primary key in the registry
- `javaType` is nullable: when present, enables JDK Proxy (interface) or ByteBuddy
  (abstract class); when absent, the interpreter/transpiler resolves properties
  directly against the meta-model
- `supertypes` as names, validated at `register()` time — supertype names must already be
  registered. Register supertypes before subtypes; unknown names throw `IllegalStateException`.
  This registration order constraint makes type hierarchy cycles structurally impossible:
  if A.supertypes = ["B"] and B.supertypes = ["A"], registering either one first fails
  because the other is not yet registered. `isSubtype()` additionally defends against
  programmer error with a visited-set guard (see §Subsumption).
- `properties` contains **own declared properties only** — not inherited ones. Property
  lookup across the hierarchy uses `MetaModel.findProperty()`, which walks the supertype
  chain. This mirrors Java's `getDeclaredMethods()` (own-only) vs `getMethods()` (all).
  If the same property name appears in both child and parent, the child's definition wins.
  For diamond inheritance (two supertypes both defining the same property name), leftmost
  supertype in the `supertypes` list wins.
- The compact constructor copies and wraps both `properties` and `supertypes` in
  unmodifiable views. Callers cannot mutate TypeDescriptor state after construction.
  This guarantees stable `hashCode()` values throughout the descriptor's lifetime.

### PropertyDescriptor

```java
public record PropertyDescriptor(
    String name,                                // "department"
    String typeName,                            // "Department", "String", "int"
    Cardinality cardinality,                    // SINGLE, LIST, SET, MAP
    boolean required,                           // drives missing-property behavior
    boolean writable                            // false for read-only properties; setter routing is rejected if false
) {}
```

- `typeName` references another TypeDescriptor by name, or a Java type name
- When `typeName` refers to another TypeDescriptor, properties of that type are nested —
  a property with a TypeDescriptor target implicitly defines a relation
- `writable` is set by `InterfaceSchemaAdapter` when a `setX(T)` method is present.
  `TraitInvocationHandler` checks `writable` before routing setter calls: if `false`,
  throws `TraitPropertyException("Property 'x' on type Y is read-only")` rather than
  delegating to `accessor.set()`.

### Cardinality

```java
public enum Cardinality { SINGLE, LIST, SET, MAP }
```

### MetaModel (Registry)

```java
public class MetaModel {
    // Type lookup
    TypeDescriptor getType(String name);
    TypeDescriptor getTypeForClass(Class<?> clazz);

    // Registration
    void register(TypeDescriptor type);
    void registerAccessor(Class<?> targetType, DataAccessor accessor);
    void setAbstractClassProxyFactory(AbstractClassProxyFactory factory);  // SPI — see below

    // Resolution
    DataAccessor findAccessor(Object target);                         // walks class hierarchy
    AbstractClassProxyFactory getAbstractClassProxyFactory();          // nullable — see §AbstractClassProxyFactory
    TypeDescriptor resolve(String typeName);                          // resolves through supertypes
    boolean isSubtype(String child, String parent);                   // subsumption check
    PropertyDescriptor findProperty(String typeName, String name);    // walks supertype chain; null if not found
    List<Class<?>> collectJavaInterfaces(String typeName);            // all interface javaTypes in supertype hierarchy
}
```

`findProperty` walks the TypeDescriptor supertype chain starting at `typeName`, returning
the first PropertyDescriptor matching `name`. Child definitions shadow parent definitions.
Returns null if the property is not found in the hierarchy.

`collectJavaInterfaces` traverses the supertype chain and returns all `javaType` values
that are interfaces (`javaType.isInterface()`). Used during proxy creation to ensure
all Java interface supertypes are included in the proxy interfaces array.

The `MetaModel` instance is passed to the MVEL compiler/interpreter at setup time — not
a global singleton. Multiple MetaModel instances can coexist for different domains.

#### MetaModel propagation

MetaModel propagation has two distinct concerns:

**Concern A — field propagation** (same pattern as `ShadowRegistry`): a nullable field on `EvalContext` with parent-chain delegation. This part IS equivalent to ShadowRegistry.

**Concern B — resolver registration** (additional requirement, NOT present in ShadowRegistry): when a MetaModel is attached, `TraitViewPropertyResolver` must be prepended to the resolver list so it intercepts TraitView lookups before `MapPropertyResolver` and `ReflectivePropertyResolver`. ShadowRegistry does not modify the resolver list at all.

**Interpreter path (`EvalContext`):**

EvalContext's default constructor must use a mutable list to allow `withMetaModel()` to prepend the TraitViewPropertyResolver:

```java
// EvalContext default constructor — changed to ArrayList for mutability:
public EvalContext(Map<String, Object> variables) {
    this(variables, new ArrayList<>(List.of(new MapPropertyResolver(), new ReflectivePropertyResolver())), Set.of());
}

// 3-arg constructor — also wraps to ensure mutability:
public EvalContext(Map<String, Object> variables, List<PropertyResolver> resolvers, Set<String> imports) {
    this.variables = variables;
    this.resolvers = new ArrayList<>(resolvers);  // defensive copy — ensures mutability
    this.parent    = null;
    this.imports   = imports;
}

// parent-child constructor — shares the same list reference:
// this.resolvers = parent.resolvers;  (unchanged — no mutation of child's resolvers)

// new fluent builder method on EvalContext:
public EvalContext withMetaModel(MetaModel model) {
    this.metaModel = model;
    this.resolvers.add(0, new TraitViewPropertyResolver(model));  // prepend — works because list is now mutable
    return this;
}

public MetaModel getMetaModel() {
    if (metaModel != null) return metaModel;
    return parent != null ? parent.getMetaModel() : null;
}
```

The parent-child constructor (`this.resolvers = parent.resolvers`) continues to share the same `ArrayList` reference. This means: calling `withMetaModel()` on a root context before creating child contexts propagates the resolver to all children (they share the same list). Calling `withMetaModel()` after creating a child context will also propagate because they share the list reference — this is intentional and correct since MetaModel setup is a one-time root-context operation. Child contexts do not call `withMetaModel()` individually.

SETTLED: EvalContext resolvers changed from List.of() (immutable) to new ArrayList<>() (mutable). The withMetaModel() contract requires MetaModel to be registered on the root EvalContext before evaluation begins.

**Compiler path (`CompilerParameters`):**
```java
// MetaModel added as a nullable record field, following shadowRegistry:
public record CompilerParameters<T, K, R>(
    ...,
    org.mvel3.shadow.ShadowRegistry shadowRegistry,
    org.mvel3.trait.MetaModel metaModel          // new — nullable
) { ... }
```

#### MetaModel invariants

- **Name uniqueness:** `register()` throws `IllegalArgumentException` if a TypeDescriptor
  with the same `name` is already registered. Re-registration is not supported.
- **javaType uniqueness:** at most one TypeDescriptor per `javaType` class. `register()`
  throws `IllegalArgumentException` if a different TypeDescriptor for the same `javaType`
  is already registered.
- **Supertype validation:** `register()` validates all names in `supertypes` are already
  registered. Unknown names → `IllegalStateException`. Register supertypes before subtypes.

#### Accessor resolution order

`findAccessor(Object target)` resolves the DataAccessor for a given target value:

1. Exact class match: `target.getClass()` registered directly
2. Superclass chain: walk `getSuperclass()` from `target.getClass()` up to (exclusive) `Object`
3. Interfaces: breadth-first traversal of `getInterfaces()` from `target.getClass()` outward

First match wins. If no accessor is found, `findAccessor` returns `null` — the caller
falls back to the PropertyResolver chain or throws `TraitConfigurationException`.

### AbstractClassProxyFactory (SPI)

```java
// In org.mvel3.trait (mvel3-core):
public interface AbstractClassProxyFactory {
    Object create(MetaModel metaModel, TypeDescriptor type, DataAccessor accessor, Object target);
}
```

SPI interface that decouples `mvel3-core` from the optional `mvel3-trait-bytebuddy` module.
`mvel3-trait-bytebuddy` provides `ByteBuddyProxyFactory implements AbstractClassProxyFactory`.
Consumers register it during MetaModel setup:

```java
MetaModel metaModel = new MetaModel();
metaModel.setAbstractClassProxyFactory(new ByteBuddyProxyFactory()); // from mvel3-trait-bytebuddy
```

If no factory is registered and `TraitProxy.create()` encounters an abstract-class
TypeDescriptor, it throws `UnsupportedOperationException`:
"Abstract class trait proxying requires mvel3-trait-bytebuddy. Add the dependency and call
MetaModel.setAbstractClassProxyFactory(new ByteBuddyProxyFactory())."

### DataAccessor

```java
public interface DataAccessor {
    Object get(Object target, String propertyName);
    void set(Object target, String propertyName, Object value);
    boolean has(Object target, String propertyName);
    Set<String> propertyNames(Object target);
}
```

Built-in accessors:
- `MapDataAccessor` — `map.get(key)` / `map.put(key, value)`
- `ReflectiveDataAccessor` — getter/setter methods via reflection

External accessors (not in MVEL, provided by consumers):
- `ThingDataAccessor` — Casehub neocortex `Thing.property(name)`
- `JsonObjectDataAccessor` — Jakarta JSON / Jackson / Gson
- Database-backed accessors — Casehub's table/triple storage

#### Relationship with PropertyResolver

`PropertyResolver` and `DataAccessor` serve different abstraction levels and are not
parallel hierarchies for the same concept:

- **`PropertyResolver`** is EvalContext's read-only extension point for MVEL property
  lookup (name→value). It is the interpreter's existing hook for custom property access.
  It has no write, `has`, or enumeration semantics — read-only by design.
- **`DataAccessor`** is the trait system's read-write I/O interface to backing stores.
  It is registered per backing-store type (Map, POJO, Thing, etc.) and operates entirely
  within the trait layer.

For JDK Proxy and ByteBuddy proxied traits, the interpreter uses normal Java method
dispatch: calling `employee.getName()` on the proxy, which delegates to DataAccessor
internally — invisible to the interpreter. PropertyResolver is not involved.

For meta-model-only types (TraitView), a `TraitViewPropertyResolver` slots into the
existing `PropertyResolver` chain in `EvalContext` — this is the **single centralized
interception point**. No scattered visitor changes are required:

```java
public class TraitViewPropertyResolver implements PropertyResolver {
    private final MetaModel metaModel;

    @Override
    public boolean canResolve(Object target, String name) {
        return target instanceof TraitView;
    }

    @Override
    public Object resolve(Object target, String name) {
        TraitView tv = (TraitView) target;
        PropertyDescriptor pd = metaModel.findProperty(tv.type().name(), name);
        if (pd == null) {
            throw new TraitPropertyException(name, tv.type().name(), tv.target(),
                "Property '" + name + "' is not declared in type '" + tv.type().name() + "'");
        }
        if (!tv.accessor().has(tv.target(), name)) {
            if (pd.required()) throw new TraitPropertyException(name, tv.type().name(), tv.target());
            return null;
        }
        Object raw = tv.accessor().get(tv.target(), name);
        return coerceOrProxy(metaModel, raw, pd, tv.accessor()); // auto-proxy nested TypeDescriptor types
    }
}
```

**TraitView is a strict schema.** `canResolve()` returns `true` for ALL TraitView targets
regardless of property name, ensuring no downstream resolver (including
`ReflectivePropertyResolver`) ever sees a TraitView instance. `resolve()` then checks
the TypeDescriptor: if the property is not declared, it throws `TraitPropertyException`.
This is the correct semantics for meta-model-only types — the TypeDescriptor IS the
full property set, unlike JDK Proxy where the Java interface defines the method set.
Without this strict gating, `ReflectivePropertyResolver` would find TraitView's record
component accessors (`target()`, `type()`, `accessor()`) and leak internal state.

`TraitViewPropertyResolver` is registered automatically in EvalContext when
`withMetaModel()` is called (prepended to the resolver list so it is checked before
`MapPropertyResolver` and `ReflectivePropertyResolver`).

### SchemaAdapter

```java
public interface SchemaAdapter<S> {
    TypeDescriptor fromSource(S source);
}
```

Built-in:
- `InterfaceSchemaAdapter` — reflects on Java interface methods using the following rules:
  - `getX()` / `isX()` → read property "x"; return type → `typeName`
  - `setX(T)` → marks property "x" as writable (`PropertyDescriptor.writable = true`)
  - Zero-arg, non-void methods **not** matching get/is patterns → read property named after
    the method (e.g. `name()` → property "name"), **unless** annotated `@TraitCommand`,
    marked `default`, or matching an `Object` method signature
  - **`default` methods are always excluded from property derivation.** Default methods have
    implementations provided by the interface itself. Treating them as data properties would
    route accessor lookups for a key that is never in the backing store. Instead,
    `TraitInvocationHandler` invokes default methods directly (see below).
  - Methods from `Object` (`toString`, `hashCode`, `equals`, `getClass`, `wait`, `notify`,
    `notifyAll`, `finalize`) are excluded
  - `List<T>` return → cardinality LIST; `Set<T>` → SET; `Map<K,V>` → MAP; otherwise → SINGLE

  **Command exclusion:** A `@TraitCommand` annotation (in `org.mvel3.trait`) marks a method
  as a command, not a query. InterfaceSchemaAdapter skips `@TraitCommand` methods entirely.
  Interface authors use this to exclude methods like `boolean close()` or `List<Foo> refresh()`
  that are zero-arg non-void but are not property accessors:

  ```java
  @Target(ElementType.METHOD)
  @Retention(RetentionPolicy.RUNTIME)
  public @interface TraitCommand {}

  // Usage:
  interface Account {
      String name();          // → property "name"
      boolean isActive();     // → property "active"
      @TraitCommand
      boolean close();        // excluded — command
      @TraitCommand
      List<Foo> refresh();    // excluded — command
  }
  ```

  Property name derivation uses `java.beans.Introspector.decapitalize()`, which
  correctly handles multi-uppercase starts: `getURL()` → "URL" (not "uRL"), per
  JavaBeans 1.01 §8.8.

  `required` defaults to `false` for all derived properties. If the method is annotated
  with `@NotNull` or `@NonNull` (from javax.validation, jakarta.validation,
  org.jetbrains.annotations, or lombok), the adapter sets `required = true`.

  **Generic type resolution policy for `typeName` extraction:**
  `Method.getGenericReturnType()` can return four kinds of types. Resolution rules:

  | Java type kind | Example | `typeName` |
  |---|---|---|
  | `ParameterizedType` — single type arg | `List<Employee>`, `Set<Employee>` | First actual type arg's simple name (`"Employee"`) |
  | `ParameterizedType` — two type args (Map) | `Map<String, Employee>` | **Second** actual type arg's simple name (`"Employee"`) — the VALUE type, not the key type |
  | `WildcardType` | `List<? extends Employee>` | Upper bound simple name (`"Employee"`); `Object` if none |
  | `TypeVariable` | `List<E>` (generic method) | `"Object"` — cannot resolve at reflection time |
  | Raw `Class<?>` | `List` (no generics) | `"Object"` |

  For `Map<K,V>`, `ParameterizedType.getActualTypeArguments()` returns `[K, V]`. The `typeName` for a MAP-cardinality property represents the VALUE element type — always the second argument (`index 1`). Using the first argument (key type) would corrupt the TypeDescriptor metadata for all MAP properties.

  For `WildcardType` and `TypeVariable`, the adapter emits a `java.util.logging.Logger`
  WARNING naming the method and interface. Nested proxying for the LIST/SET property is
  skipped when `typeName = "Object"` (because "Object" is not a registered MetaModel
  type). Consumers who need nested proxying must use a concrete type parameter.

External:
- `JsonSchemaAdapter` — JSON Schema → TypeDescriptor
- `SchemaFieldAdapter` — Casehub's SchemaField records → TypeDescriptor

## Proxy Strategy

Three strategies based on what the TypeDescriptor provides:

| TypeDescriptor.javaType | Strategy | Module | Dependency |
|---|---|---|---|
| Interface | JDK `Proxy.newProxyInstance` | mvel3-core | None |
| Abstract class | ByteBuddy subclass generation | mvel3-trait-bytebuddy (optional) | ByteBuddy |
| null (meta-model-only) | Direct accessor calls via TraitView | mvel3-core | None |

### TraitInvocationHandler (for JDK Proxy)

Handles method calls on interface proxies, in priority order:
1. **Default method** (`method.isDefault()`) → invoke via `InvocationHandler.invokeDefault`:
   ```java
   InvocationHandler.invokeDefault(proxy, method, args);
   ```
   Available since Java 16 (MVEL3 targets Java 17). Uses the proxy's own access context,
   works across JPMS module boundaries without requiring `privateLookupIn` or the target
   interface's module to `open` its package. This is the JDK-recommended approach since
   Java 16 and replaces the pre-Java-16 `MethodHandles.privateLookupIn` pattern.
   Default methods are never routed through the accessor. This preserves the interface's
   own implementation (e.g., `default String category() { return "staff"; }` returns
   "staff", not whatever the backing store might contain for "category").
2. **Getter** (`getX()` / `isX()` / `x()`) → property lookup in TypeDescriptor, then
   `accessor.get(target, "x")` with type coercion; apply missing-property algorithm
3. **Setter** (`setX(v)`) → check `PropertyDescriptor.writable`; if `false` → throw
   `TraitPropertyException("Property 'x' on type Y is read-only")`; otherwise
   `accessor.set(target, "x", v)`
4. **Nested proxying**: if the return type is another TypeDescriptor and the value is
   non-null, auto-proxy the nested value with `TraitProxy.create()`
5. **Collection proxying**: if cardinality is LIST and element type is a TypeDescriptor,
   wrap in `ProxiedList`; if the accessor returns null for an optional LIST property,
   return an empty `ProxiedList` (not null), consistent with collection-typed fields
6. **`toString`** → `"TypeName{target}"`
7. **`hashCode`** → `Objects.hash(target, typeDescriptor)`
8. **`equals`** → same target + same TypeDescriptor (DataAccessor is excluded: it is an
   implementation detail, not identity. Two valid DataAccessors for the same target class
   must produce equivalent property reads. This is a deliberate design choice.)
9. **Unknown method** → throw `UnsupportedOperationException("Method 'x' is not a
   recognized trait property accessor for type Y")`

**Methods with no matching PropertyDescriptor**: if `MetaModel.findProperty()` returns
null for a getter method invoked on the proxy (reachable with manually-constructed
TypeDescriptors that omit properties present on the Java interface), the handler
delegates to `accessor.get(target, propertyName)` directly — no required/optional check
applies since there is no PropertyDescriptor to consult. The return value passes through
type coercion normally. For setter methods with no matching property, the handler
delegates to `accessor.set()` directly (no writable check). This passthrough behavior
treats the TypeDescriptor as a partial schema: declared properties get full contract
enforcement; undeclared properties get raw access.

**Proxy interface set for JDK Proxy**: when creating `Proxy.newProxyInstance`, the
interfaces array is built by calling `metaModel.collectJavaInterfaces(typeName)`, which
walks the supertype chain and collects all `javaType` values that are interfaces. This
ensures that an Employee proxy also satisfies `instanceof Person` when Person has a
`javaType` interface. For supertypes whose `javaType` is an abstract class or null,
Java `instanceof` is not guaranteed — use `metaModel.isSubtype()` for meta-model
subsumption checks in those cases.

### ByteBuddy Proxy (for abstract classes)

Same delegation as TraitInvocationHandler, but generates a subclass of the abstract
class. Generated proxy *classes* (not instances) are cached in the MetaModel to amortize
ByteBuddy's class creation cost. Instance caching is future work.

The proxy class cache is a `ConcurrentHashMap<String, Class<?>>` keyed by the TypeDescriptor
`name` (a `String`), not by the TypeDescriptor record itself. This avoids any hashCode
instability concerns. Writes use `ConcurrentHashMap.computeIfAbsent()` to guarantee that
only one thread invokes ByteBuddy for a given type name even under concurrent first-access:

```java
private final ConcurrentHashMap<String, Class<?>> proxyClassCache = new ConcurrentHashMap<>();

Class<?> getOrCreateProxyClass(TypeDescriptor type) {
    return proxyClassCache.computeIfAbsent(type.name(), name -> generateWithByteBuddy(type));
}
```

`computeIfAbsent` is atomic: if two threads race on the same key, only one executes
`generateWithByteBuddy`. The second thread blocks until the first completes, then returns
the cached result. This prevents the `LinkageError: attempted duplicate class definition`
that would arise from two threads concurrently registering different `Class` objects with
the same name in the same class loader.

Requires `mvel3-trait-bytebuddy` on the classpath and registration of its factory via
`metaModel.setAbstractClassProxyFactory(new ByteBuddyProxyFactory())`. If no
`AbstractClassProxyFactory` has been set when `TraitProxy.create()` encounters an
abstract-class TypeDescriptor, it throws `UnsupportedOperationException` with a message
directing users to add the module and register the factory.

**Supertype interfaces for ByteBuddy-generated subclasses**: when generating the
ByteBuddy subclass, interface supertypes from the meta-model hierarchy are added as
explicitly implemented interfaces (via `ByteBuddy.implement(interfaces...)`). This
ensures the same `instanceof` guarantee as the JDK Proxy path: use
`metaModel.collectJavaInterfaces(typeName)` to collect the set. For meta-model supertypes
whose `javaType` is an abstract class (not an interface), `instanceof` works only if that
abstract class is already in the Java inheritance hierarchy of the TypeDescriptor's
`javaType` — ByteBuddy cannot extend multiple classes. Callers relying on supertype
subsumption for abstract-class supertypes must use `metaModel.isSubtype()` instead.

### Direct Accessor Calls (meta-model-only types)

No proxy object created. The interpreter wraps the value in a `TraitView` — a lightweight
holder of (target, TypeDescriptor, DataAccessor). Property resolution on a TraitView flows
through the existing `PropertyResolver` chain in EvalContext: `TraitViewPropertyResolver`
(registered automatically when `withMetaModel()` is called) intercepts `instanceof TraitView`
targets and delegates to the accessor. No visitor methods require modification — the existing
`resolveProperty` path handles TraitView transparently.

```java
public record TraitView(Object target, TypeDescriptor type, DataAccessor accessor) {}
```

The transpiler generates accessor calls directly (see §Compiled Mode Integration step 2b
for the full generated code pattern including accessor provenance):
```java
DataAccessor __acc = metaModel.findAccessor(someMap);
Object __t1 = __acc.get(someMap, "department");
String __t2 = (String) __acc.get(__t1, "name");
```

## Type Coercion

Reuses the interpreter's existing `castTo()` coercion logic:
- Numeric narrowing/widening (int ↔ long ↔ double ↔ float)
- String-to-number parsing (`Integer.parseInt`, etc.)
- Null passthrough

Applied in the proxy's invocation handler when the accessor returns a value that
doesn't match the expected return type.

## Missing Property Behavior

The proxy and TraitView use the following algorithm when accessing a property:

1. Call `accessor.has(target, propertyName)` to test presence.
2. If **absent** (`has` returns false):
   - `PropertyDescriptor.required == true` → throw `TraitPropertyException`
   - `PropertyDescriptor.required == false` → return null
3. If **present** (`has` returns true): call `accessor.get(target, propertyName)` and
   return the result. A present-but-null value is valid — required only means the key
   must exist, not that the value must be non-null.

Property lookup uses `MetaModel.findProperty()` to walk the supertype chain.

When no TypeDescriptor is registered for the target type (plain cast), existing cast
behavior is unchanged.

### TraitPropertyException

```java
public class TraitPropertyException extends RuntimeException {
    private final String propertyName;
    private final String typeName;
    private final Object target;

    public TraitPropertyException(String propertyName, String typeName, Object target) {
        super("Required property '" + propertyName + "' is missing for type '"
              + typeName + "' on target: " + target);
        this.propertyName = propertyName;
        this.typeName = typeName;
        this.target = target;
    }
    // accessors omitted for brevity
}
```

Unchecked (RuntimeException). Callers may catch it to handle data-conformance errors,
but are not required to.

### TraitConfigurationException

```java
public class TraitConfigurationException extends RuntimeException { ... }
```

Thrown when the MetaModel is inconsistently configured — for example, when a
TypeDescriptor is registered but no DataAccessor covers the target's class (see
§Interpreter Integration). Unchecked.

## Interpreter Integration

In `Mvel3InterpreterVisitor.visitCastExpression()` (line 1189):

1. Evaluate inner expression → `value`
2. Extract type name string: `typeName = ctx.typeType(0).getText()`
3. **Check MetaModel first** (before calling `resolveClass()`):
   if `evalContext.getMetaModel()` is non-null and `metaModel.getType(typeName)` returns
   a TypeDescriptor:
   - **if `value == null`, return null immediately** — matches Java cast semantics
     (`(SomeType) null → null`). `TraitProxy.create()` must not be called with a null target.
   - otherwise delegate to `TraitProxy.create(metaModel, typeName, value)` and return the result.
   All proxy routing (interface → JDK Proxy, abstract class → SPI factory, null javaType → TraitView)
   is handled inside `TraitProxy.create()` — the interpreter does not duplicate it.
4. If not in MetaModel → call `evalContext.resolveClass(typeName)` and existing cast
   behavior (`type.cast(value)`, unchanged)

**Why MetaModel check must precede `resolveClass()`:** `resolveClass()` throws
`IllegalArgumentException` for unknown names (confirmed in EvalContext.java). MetaModel
types with null javaType have no registered Java class — calling `resolveClass()` for
them is unconditionally fatal. The type name string from `ctx.typeType(0).getText()` is
sufficient to check MetaModel without touching the class loader.

Same null-guard-then-delegate logic applies to `visitInlineCastExpression()` and the cast-infix workaround in `visitInfixOperatorExpression()`.

**Scope boundary with #542**: issue #542 fixes the existing Java cast path (step 4) —
specifically, chaining cast results into member access when `resolveClass` succeeds.
Issue #546 adds the trait path (step 3), which is a new early-exit before step 4.
These changes are independent in behavior but both modify `visitCastExpression`. Their
implementations must be coordinated to avoid conflicting edits. #542 is not a
prerequisite for #546: the trait path operates only on MetaModel-registered types, and
the existing cast behavior in step 4 is unmodified by #546.

## Compiled Mode Integration

The transpiler detects trait casts at compile time. In `processCastExpr()`:

1. Extract the target type name string: `typeName = node.getType().asString()`
2. **Check MetaModel first** (before any symbol solver calls):
   if `parameters.metaModel()` is non-null and `metaModel.getType(typeName)` returns
   a TypeDescriptor:
   a. Interface/abstract class javaType → generate `TraitProxy.create(metaModel, "TypeName", value)`
   b. null javaType (meta-model-only) → generate direct accessor calls:
      ```java
      DataAccessor __acc = metaModel.findAccessor(value);
      Object __t1 = __acc.get(someMap, "department");
      String __t2 = (String) __acc.get(__t1, "name");
      ```
3. If not in MetaModel → proceed with existing
   `context.getFacade().convertToUsage(node.getType())` and `calculateResolvedType()` —
   normal transpilation, unchanged

**Why MetaModel check must precede `convertToUsage()`:** `convertToUsage()` delegates to
the JavaParser symbol solver. For MetaModel-only types (null javaType), there is no
registered Java class — the symbol solver throws `UnsolvedSymbolException`. The type name
string from `node.getType().asString()` is sufficient to check MetaModel without symbol
resolution. No custom AST node (`TraitCastExpr`) or change to `CastExpressionConverter`
is required — the string-based MetaModel check at the top of `processCastExpr()` is both
correct and simpler.

**Compiled-mode infix-cast path:** `Mvel3ToJavaParserVisitor.visitInfixOperatorExpression()`
delegates to `InfixOperatorExpressionConverter.convert()`, which converts the MVEL
infix-cast pattern (e.g., `someMap[index]` with an enclosed-name cast) into a JavaParser
`CastExpr` node. This node is returned as part of the JavaParser AST that
`MVELToJavaRewriter` processes. When `MVELToJavaRewriter` visits the `CastExpr`, it calls
`processCastExpr()` — the same method that has the MetaModel check at the top. The
compiled-mode infix-cast path is therefore implicitly covered by `processCastExpr()`. No
separate integration point is needed.

Property access on the resulting proxy/value is type-safe at compile time — the
transpiler resolves property types from the MetaModel, same as it resolves from Java
classes today.

### TraitProxy (compiled mode runtime helper)

```java
public final class TraitProxy {
    private TraitProxy() {}

    /**
     * Single entry point for all trait cast proxy creation — used by both the
     * interpreter (visitCastExpression) and the transpiler (generated code).
     */
    public static Object create(MetaModel metaModel, String typeName, Object target) {
        if (target == null) return null;  // Java cast semantics: (T) null → null
        TypeDescriptor type = metaModel.getType(typeName);
        DataAccessor accessor = metaModel.findAccessor(target);
        if (accessor == null) {
            throw new TraitConfigurationException(
                "Type '" + typeName + "' is registered in MetaModel but no DataAccessor "
                + "covers target class " + target.getClass().getName());
        }
        if (type.javaType() != null && type.javaType().isInterface()) {
            List<Class<?>> ifaces = metaModel.collectJavaInterfaces(typeName);
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            return Proxy.newProxyInstance(
                cl,
                ifaces.toArray(new Class[0]),
                new TraitInvocationHandler(metaModel, type, accessor, target));
        }
        if (type.javaType() != null) {
            // abstract class — delegate to SPI factory
            AbstractClassProxyFactory factory = metaModel.getAbstractClassProxyFactory();
            if (factory == null) {
                throw new UnsupportedOperationException(
                    "Abstract class trait proxying requires mvel3-trait-bytebuddy. "
                    + "Add the dependency and call "
                    + "MetaModel.setAbstractClassProxyFactory(new ByteBuddyProxyFactory()).");
            }
            return factory.create(metaModel, type, accessor, target);
        }
        return new TraitView(target, type, accessor);
    }
}
```

`TraitProxy.create()` is the **single entry point** for all proxy creation. Both the
interpreter (`visitCastExpression` calls it directly) and the transpiler (generated code
calls it at runtime) use this method. There is no duplicated routing logic.

`MetaModel` reaches generated code through the MVEL compilation unit's runtime context:
the `MetaModel` instance is stored as a field in the compiled expression class (similar
to how other MVEL runtime references are injected at transpile time), and passed as a
parameter to `TraitProxy.create()` in generated bytecode.

## Nested and Collection Proxying

### Nested Types

When property `department` has `typeName = "Department"` and `Department` is a registered
TypeDescriptor, accessing `employee.department` returns a proxied view of the nested
value:

```mvel
((Employee) data).department.manager.name
// department → proxy(Department, data.get("department"))
// manager   → proxy(Manager, department.get("manager"))
// name      → manager.get("name") → "Alice"
```

Auto-proxying is recursive: each nested TypeDescriptor-typed property is proxied on access.

**Null-chain behavior for optional nested properties:**
When an optional property (e.g., `department`) returns null (absent from backing store),
the proxy or TraitView returns null to the interpreter. Any further property access on
that null result — e.g., `.manager` — follows Java semantics: NullPointerException. This
is intentional and correct. Use MVEL's null-safe operator `?.` for optional chains:

```mvel
((Employee) data).department?.manager?.name   // → null if department or manager absent
```

The accessor is **never called with a null target** from within the trait system. When
`accessor.get(target, "department")` returns null for an optional property, the proxy
returns null directly to the interpreter. The interpreter then handles the null dereference
at the next `.` access — identical to Java's behaviour on a null object reference.

### Collections — ProxiedList

When property `reports` has `cardinality = LIST` and `typeName = "Employee"`, accessing
`manager.reports` returns a `ProxiedList`:

```mvel
((Manager) data).reports[0].name
// reports → ProxiedList(Employee, data.get("reports"))
// [0]     → proxy(Employee, reports.get(0))
// name    → employee.get("name")
```

`ProxiedList` is a `java.util.AbstractList` decorator:

```java
public class ProxiedList<T> extends AbstractList<T> {
    private final List<Object> underlying;    // raw list from the backing store
    private final TypeDescriptor elementType;
    private final MetaModel metaModel;
    private final DataAccessor accessor;

    @Override
    public T get(int index) {
        Object raw = underlying.get(index);
        if (raw == null) return null;  // null elements in pre-existing backing data pass through as null
        return (T) TraitProxy.create(metaModel, elementType.name(), raw);
    }

    @Override public int size() { return underlying.size(); }

    @Override
    public T set(int index, T element) {
        underlying.set(index, unwrap(element));
        return element;
    }

    @Override
    public void add(int index, T element) { underlying.add(index, unwrap(element)); }

    @Override
    public T remove(int index) {
        Object raw = underlying.remove(index);
        if (raw == null) return null;
        return (T) TraitProxy.create(metaModel, elementType.name(), raw);
    }

    /**
     * Extracts the raw (unproxied) value from any trait proxy before writing to the underlying list.
     * On next read the written value is re-proxied — callers may add raw objects or proxies, both
     * round-trip correctly.
     *
     * Dispatch order:
     * 1. TraitView (meta-model-only proxy) → tv.target()
     * 2. JDK Proxy + TraitInvocationHandler → tih.target()
     * 3. ByteBuddy-generated subclass implementing TraitProxied → tp.traitTarget()
     * 4. Plain (unproxied) object → return as-is
     */
    private Object unwrap(Object element) {
        if (element == null) throw new NullPointerException("ProxiedList does not support null elements");
        if (element instanceof TraitView tv) return tv.target();
        if (Proxy.isProxyClass(element.getClass())) {
            InvocationHandler h = Proxy.getInvocationHandler(element);
            if (h instanceof TraitInvocationHandler tih) return tih.target();
        }
        if (element instanceof TraitProxied tp) return tp.traitTarget();
        return element;
    }
}
```

ProxiedList proxies elements **on demand** (lazy, per `get(index)`) — not eagerly.
Mutation operations (`set`, `add`, `remove`) write through to the underlying list.
If the underlying list is immutable (e.g., `List.of(...)`), mutation throws
`UnsupportedOperationException` from the underlying list — ProxiedList does not wrap or
suppress this exception. This is correct behavior: trait proxies do not silently copy
backing collections, and an immutable-list accessor is a consumer configuration error.

`unwrap(element)` extracts the raw value from any proxy before writing to the underlying
list. On next read, the written value is re-proxied. This ensures proxy consistency:
callers may add raw objects or proxies — both round-trip correctly.

ProxiedList does not support `null` elements (write-side) — `add(null)` and `set(i, null)`
throw `NullPointerException`. Null elements that exist in the pre-existing backing list
are allowed on the read-side: `get()` returns null for them (no proxy attempt is made).

**`TraitProxied` marker interface (in `org.mvel3.trait`, `mvel3-core`):**
```java
public interface TraitProxied {
    Object traitTarget();  // returns the raw (unproxied) backing object
}
```

ByteBuddy-generated subclasses (produced by `ByteBuddyProxyFactory`) implement `TraitProxied`.
This allows `ProxiedList.unwrap()` in `mvel3-core` to extract the raw target from ByteBuddy
proxies without a compile-time dependency on the optional `mvel3-trait-bytebuddy` module.

`TraitInvocationHandler` exposes a package-visible `Object target()` accessor method used by
`ProxiedList.unwrap()` for the JDK Proxy path.

**SET and MAP cardinality:** Only LIST cardinality supports element-level proxying in
this scope. Properties with `cardinality = SET` or `cardinality = MAP` return the raw
value unproxied. SET and MAP proxying is deferred to a future issue.

## Subsumption and Type Hierarchy

TypeDescriptor `supertypes` establishes an is-a relationship:

```java
TypeDescriptor employee = new TypeDescriptor("Employee", Employee.class,
    Map.of("name", ..., "department", ..., "salary", ...),
    List.of("Person"));

TypeDescriptor person = new TypeDescriptor("Person", Person.class,
    Map.of("name", ..., "age", ...),
    List.of());
```

`metaModel.isSubtype("Employee", "Person")` returns true. An Employee proxy also
satisfies `instanceof Person` when Person has a Java interface `javaType` — this is
guaranteed by including Person's interface in the JDK Proxy interfaces array (see
`collectJavaInterfaces` in §MetaModel). For supertypes whose `javaType` is an abstract
class or null, `instanceof` is not guaranteed by Java — use `metaModel.isSubtype()`.

Properties are inherited: Employee has name, age (from Person) plus department, salary
(own). `TypeDescriptor.properties` stores own-only properties; `MetaModel.findProperty()`
walks the supertype chain for resolution at access time.

### isSubtype cycle guard

Although `register()` makes cycles structurally impossible (supertype names must already
be registered), `isSubtype()` uses a `Set<String> visited` guard as a defensive backstop:

```java
public boolean isSubtype(String child, String parent) {
    return isSubtypeVisited(child, parent, new HashSet<>());
}

private boolean isSubtypeVisited(String child, String parent, Set<String> visited) {
    if (child.equals(parent)) return true;
    if (!visited.add(child)) return false; // cycle guard — treat as "not a subtype"
    TypeDescriptor td = getType(child);
    if (td == null) return false;
    for (String supertype : td.supertypes()) {
        if (isSubtypeVisited(supertype, parent, visited)) return true;
    }
    return false;
}
```

If a cycle is somehow present (e.g., from a programmatic MetaModel constructed outside
the standard `register()` path), `isSubtype()` returns false rather than overflowing the
stack.

### Interface compatibility validation at registration

`MetaModel.register()` validates that the collected Java interfaces (from
`collectJavaInterfaces(typeName)`) are mutually compatible before accepting the
registration. Compatibility means that no two interfaces declare a method with the same
name and parameter types but incompatible return types (non-covariant). Validation is
performed by attempting `Proxy.newProxyInstance()` with a no-op handler:

```java
try {
    ClassLoader cl = Thread.currentThread().getContextClassLoader();
    Proxy.newProxyInstance(cl, ifaces.toArray(new Class[0]), (proxy, method, args) -> null);
} catch (IllegalArgumentException e) {
    throw new TraitConfigurationException(
        "Incompatible interface methods in supertype hierarchy for type '" + typeName + "': " + e.getMessage(), e);
}
```

`Proxy.getProxyClass()` is deprecated for removal since Java 9 and must not be used.
The `Proxy.newProxyInstance()` approach is the JDK-recommended replacement and validates
the same interface-compatibility constraint. The ClassLoader passed to this call must be
`Thread.currentThread().getContextClassLoader()` — not `type.javaType().getClassLoader()`
— because interface supertypes from different ClassLoaders (e.g., in OSGi, container
isolation, or plugin environments) may not be visible from any single interface's
ClassLoader. The thread context ClassLoader is under the consumer's control and is the
standard mechanism for multi-ClassLoader environments. If `Proxy.newProxyInstance()`
fails due to a ClassLoader visibility issue (interface not visible from context
ClassLoader), the exception propagates as a configuration error at registration time.

**ByteBuddy path validation**: `Proxy.newProxyInstance()` only validates JDK Proxy
(interface-only) compatibility. For TypeDescriptors whose `javaType` is an abstract
class, the equivalent validation — ensuring that ByteBuddy can generate a valid subclass
implementing all interface supertypes alongside the abstract class — cannot be performed
using `Proxy.newProxyInstance()`. The fail-fast guarantee at `register()` time applies
only to the JDK Proxy path. For the ByteBuddy path, incompatible method signatures
between the abstract class and interface supertypes will cause `ByteBuddyProxyFactory`
to throw `TraitConfigurationException` at first proxy creation time (which is still
early, deterministic, and reproducible). This limitation is documented and acceptable:
abstract-class trait proxying is the minority use case, and consumers testing their
MetaModel setup will discover incompatibilities in development.

## Dependencies

| Dependency | Purpose | Module | Status |
|---|---|---|---|
| ASM 9.7.1 | Lambda extractor | mvel3-core | Existing |
| ByteBuddy | Abstract class proxy generation | mvel3-trait-bytebuddy (optional) | New |

`mvel3-core` ships with no new mandatory transitive dependencies. `mvel3-trait-bytebuddy`
is an optional extension module (following the `mvel3-generators` precedent) that consumers
add only if they need abstract class trait support. The JDK Proxy path covers interface
traits — the dominant use case — without ByteBuddy.

## Scope and Future Work

### In scope (#546)
- MetaModel, TypeDescriptor, PropertyDescriptor, Cardinality
- MetaModel registration invariants (name/javaType uniqueness, supertype validation)
- DataAccessor interface + MapDataAccessor + ReflectiveDataAccessor
- TraitViewPropertyResolver (centralized TraitView property interception in EvalContext)
- InterfaceSchemaAdapter (reflect on Java interfaces) + @TraitCommand annotation
- AbstractClassProxyFactory SPI interface (in mvel3-core)
- TraitProxy as single entry point for all proxy creation (interpreter + transpiler)
- TraitInvocationHandler (JDK Proxy for interfaces)
- ByteBuddyProxyFactory (in `mvel3-trait-bytebuddy` optional module, implements SPI)
- Interpreter integration (visitCastExpression, visitInlineCastExpression)
  — MetaModel check before resolveClass() in both entry points
- Compiled mode integration (processCastExpr, processInlineCastExpr)
  — MetaModel check before convertToUsage()/symbol solver
- EvalContext.withMetaModel() + CompilerParameters.metaModel field
- Nested proxying (recursive)
- ProxiedList for LIST cardinality proxying
- Type coercion in proxies
- Missing property behavior (null/throw based on required)
- TCK tests covering all context types (MAP, LIST, POJO) in both modes

### Future work (separate issues)
- JSON Schema adapter
- Casehub SchemaField adapter
- Multi-trait composition (one object wearing multiple interfaces)
- Rule-driven trait inference
- Dynamic trait lifecycle (gain/lose traits as data changes)
- DL reasoner integration
- Proxy instance caching (same map cast twice → same proxy)
- Thread safety guarantees
- SET and MAP cardinality proxying (element/value-level proxy wrapping)
- Circular proxy chain detection (A.b → B, B.a → A → infinite recursion guard)

## Prior Art

### Casehub
- **Neocortex**: `Thing.as(Interface.class)` → JDK Proxy via ThingProxyHandler.
  Read-only, string-keyed properties, no nesting. SchemaField for type metadata.
- **Platform**: `ModelDescriptor` → `TypeDescriptor` + `PropertyDescriptor` +
  `RelationDescriptor`. ValueKind enum. ReflectionModelProvider. FactObject
  with `Map<MemberId, Object>`.

### Drools
- Original inspiration. `don()`/`shed()` API. JDK Proxy or bytecode generation.
  Multi-trait composition, trait hierarchies.

### Other Languages
- **Groovy** `withTraits()` — closest mainstream precedent, runtime trait projection (buggy with state)
- **Kotlin** `by` delegation — compile-time interface delegation to backing object
- **TypeScript** structural typing / **Python** protocols — shape-based type satisfaction
- **Self** slot-based objects — philosophical ancestor (property bags + delegation)
- **No mainstream language** combines runtime trait projection, pluggable meta-model, and
  interpreted-mode dynamic access — this is novel

## References

- mvel/mvel#546 — issue
- mvel/mvel#542 — cast/null-arg/nested method (independent: fixes Java cast path; #546
  adds MetaModel trait path; both touch `visitCastExpression` and must be coordinated;
  #542 is not a prerequisite for #546)
- mvel/mvel#535 — epic: close INTERPRETED mode gaps
- `Mvel3InterpreterVisitor.java:1189` — `visitCastExpression`
- `Mvel3InterpreterVisitor.java:1357` — `castTo()` helper
- `MVELToJavaRewriter.java:1738` — `processCastExpr()`
- `MethodInvoker.java:252` — existing SAM proxy creation pattern
- Casehub neocortex `ThingProxyHandler` — JDK Proxy pattern
- Casehub platform `ModelDescriptor` — meta-model pattern
- JavaParser `BaseNodeMetaModel` / `PropertyMetaModel` — property metadata pattern
