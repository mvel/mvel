# Core Object + Dynamic Store — Split-Routed Trait Proxying

**Issue:** mvel/mvel#682
**Date:** 2026-12-17
**Status:** Draft
**Depends on:** #546 (trait-based meta-model and typed proxy system)

## Overview

Extend the trait proxy system (#546) so a proxy can route property access to either
a fixed core (an instantiated Java class) or a dynamic store (Map or subject-keyed
Map), based on where the property lives. The core provides structural, identity
properties via getters. The dynamic store provides runtime-extensible properties.
As dynamic properties are added, the object becomes castable to new traits without
the core class changing.

```mvel
// Person core with name, age
// Dynamic store adds salary, department → now castable to Employee
Person person = new Person("Alice", 30);
Map<String, Object> store = Map.of("salary", 75000.0, "department", "Engineering");

((Employee) person).name        // → "Alice" (from core)
((Employee) person).salary      // → 75000.0 (from dynamic store)
```

## Motivation

The #546 trait system proxies over a **single** backing store (a Map, POJO, or
meta-model-only type). Real-world entities have both fixed and dynamic properties:

- **Core** — an instantiated Java class with a fixed set of properties. These are
  the identity and structural properties. They can't be added or removed at runtime.
- **Dynamic store** — a Map that holds properties added at runtime. As properties are
  added, the object becomes castable to new traits.

A `Person` core with `name` and `age` gains `salary` and `department` dynamically →
now castable to `Employee`. Add `reports` and `budget` → now also castable to
`Manager`. The core class never changes.

## Architecture

```
TraitProxy.create(metaModel, "Employee", core, dynamicStore)
  → Reflect on core class: {name, age} → hard fields (bit=1)
  → Everything else in TypeDescriptor: {salary, department} → soft fields (bit=0)
  → Build RoutingTable: BitSet mask + IdentityHashMap<Method, Integer> ordinals
  → Cache RoutingTable per (TypeDescriptor name, coreClass)
  → Create proxy with two references: core + dynamicStore

Proxy.invoke(method)
  → ordinal = identityMap.get(method)
  → if mask.get(ordinal) → dispatch to core (ReflectiveDataAccessor or MethodHandle)
  → else → dispatch to dynamicStore (MapDataAccessor)
```

## Core API Changes

### TraitProxy — new overload

```java
public static Object create(MetaModel metaModel, String typeName,
                             Object core, Object dynamicStore) {
    if (core == null) return null;
    if (dynamicStore == null) {
        throw new IllegalArgumentException(
            "dynamicStore must not be null; use create(MetaModel, typeName, target) "
            + "for single-target proxying");
    }

    TypeDescriptor td = metaModel.getType(typeName);
    // ... validate td exists ...

    DataAccessor coreAccessor = metaModel.findAccessor(core);
    DataAccessor dynamicAccessor = metaModel.findAccessor(dynamicStore);

    RoutingTable routing = metaModel.getOrBuildRoutingTable(td, core.getClass());

    // Eager castability check (D7)
    routing.validateRequired(td, coreAccessor, core, dynamicAccessor, dynamicStore);

    // Create proxy based on td.javaType()
    if (td.javaType() != null && td.javaType().isInterface()) {
        return createCoreInterfaceProxy(metaModel, td, routing,
            core, coreAccessor, dynamicStore, dynamicAccessor);
    }
    // ... abstract class and TraitView paths ...
}
```

The existing single-target `create(MetaModel, String, Object)` is unchanged.

### RoutingTable — new record

```java
public record RoutingTable(
    BitSet coreMask,
    IdentityHashMap<Method, Integer> ordinals,
    String[] propertyNames
) {
    public boolean isCore(int ordinal) {
        return coreMask.get(ordinal);
    }

    public void validateRequired(TypeDescriptor td, DataAccessor coreAccessor,
            Object core, DataAccessor dynamicAccessor, Object dynamicStore) {
        // For each required property:
        //   bit=1 (core) → core accessor guaranteed to have it (getter exists)
        //   bit=0 (dynamic) → check dynamicAccessor.has(dynamicStore, name)
        // Throws TraitPropertyException listing all missing required properties
    }
}
```

The RoutingTable does NOT store Method arrays for core getters/setters. Dispatch
goes through the registered DataAccessors (`coreAccessor.get(core, name)` for core
properties, `dynamicAccessor.get(dynamicStore, name)` for dynamic). The BitSet
determines WHICH target to dispatch to; the DataAccessor handles HOW. This preserves
the DataAccessor abstraction — custom DataAccessors registered for the core type
are honoured.

For the LambdaMetafactory strategy (D4), bound functional interfaces are stored in
a strategy-specific extension field (`Object[] boundGetters`), which is null for
the default JDK Proxy strategy.

Built once per `(TypeDescriptor name, coreClass)` pair. Cached in MetaModel:

```java
private final ConcurrentHashMap<RoutingKey, RoutingTable> routingCache =
    new ConcurrentHashMap<>();

record RoutingKey(String typeName, Class<?> coreClass) {}

public RoutingTable getOrBuildRoutingTable(TypeDescriptor td, Class<?> coreClass) {
    return routingCache.computeIfAbsent(
        new RoutingKey(td.name(), coreClass),
        k -> buildRoutingTable(td, coreClass));
}
```

### RoutingTable construction

The `buildRoutingTable` method reflects on the core class to determine which
TypeDescriptor properties have matching getters:

```java
private RoutingTable buildRoutingTable(TypeDescriptor td, Class<?> coreClass) {
    Map<String, PropertyDescriptor> allProps = collectAllProperties(td);
    int size = allProps.size();
    BitSet mask = new BitSet(size);
    String[] names = new String[size];
    Method[] getters = new Method[size];
    Method[] setters = new Method[size];

    ReflectiveDataAccessor reflector = new ReflectiveDataAccessor();
    int ordinal = 0;
    for (Map.Entry<String, PropertyDescriptor> e : allProps.entrySet()) {
        names[ordinal] = e.getKey();
        Method getter = findGetter(coreClass, e.getKey());
        if (getter != null) {
            mask.set(ordinal);
            getters[ordinal] = getter;
            setters[ordinal] = findSetter(coreClass, e.getKey());
        }
        ordinal++;
    }

    // Build Method → ordinal map from ALL interfaces in the hierarchy,
    // not just td.javaType(). JDK Proxy delivers Method objects from the
    // declaring interface. If Employee extends Person only via MetaModel
    // supertypes (not Java extends), Person.getName() and Employee.getName()
    // are distinct Method objects. Both must map to the same ordinal.
    IdentityHashMap<Method, Integer> ordinalMap = new IdentityHashMap<>();
    List<Class<?>> allInterfaces = metaModel.collectJavaInterfaces(td.name());
    for (Class<?> iface : allInterfaces) {
        for (Method m : iface.getMethods()) {
            String prop = resolvePropertyName(m);
            // find ordinal for this property name in the names array
            // map Method → ordinal (multiple Methods may map to same ordinal)
        }
    }

    return new RoutingTable(mask, ordinalMap, names);
}
```

### CoreTraitInvocationHandler

Extends `AbstractTraitInvocationHandler` (new base class extracted from
`TraitInvocationHandler`, sharing toString, equals, hashCode, default method
invocation, property name resolution, type coercion, and defaultValue). Adds
two-target routing:

```java
class CoreTraitInvocationHandler extends AbstractTraitInvocationHandler {

    private final RoutingTable routing;
    private final Object core;
    private final DataAccessor coreAccessor;
    private final Object dynamicStore;
    private final DataAccessor dynamicAccessor;

    @Override
    Object target() { return core; }

    @Override
    protected Object dispatchGet(Object proxy, Method method, String propName)
            throws Throwable {
        Integer ordinal = routing.ordinals().get(method);
        if (ordinal == null) {
            throw new TraitPropertyException(propName,
                typeDescriptor.name(), core);
        }

        if (routing.isCore(ordinal)) {
            Object value = coreAccessor.get(core, propName);
            // Required check: core getter may return null
            if (value == null) {
                PropertyDescriptor pd = metaModel.findProperty(
                    typeDescriptor.name(), propName);
                if (pd != null && pd.required()) {
                    throw new TraitPropertyException(propName,
                        typeDescriptor.name(), core);
                }
            }
            return coerceOrProxy(value, method, propName);
        } else {
            if (!dynamicAccessor.has(dynamicStore, propName)) {
                PropertyDescriptor pd = metaModel.findProperty(
                    typeDescriptor.name(), propName);
                if (pd != null && pd.required()) {
                    throw new TraitPropertyException(propName,
                        typeDescriptor.name(), dynamicStore);
                }
                return defaultValue(method.getReturnType());
            }
            Object value = dynamicAccessor.get(dynamicStore, propName);
            return coerceOrProxy(value, method, propName);
        }
    }

    @Override
    protected void dispatchSet(Object proxy, Method method, String propName,
            Object value) throws Throwable {
        Integer ordinal = routing.ordinals().get(method);
        if (ordinal == null) {
            throw new TraitPropertyException(propName,
                typeDescriptor.name(), core);
        }
        if (routing.isCore(ordinal)) {
            coreAccessor.set(core, propName, value);
        } else {
            dynamicAccessor.set(dynamicStore, propName, value);
        }
    }
}
```

Dispatch goes through DataAccessors, not direct Method.invoke(). This preserves the
DataAccessor abstraction — custom accessors registered for the core type are
honoured. The BitSet determines WHICH target; the DataAccessor handles HOW.

### traitTarget() and CoreDynamicProxied

For single-target proxies (#546), `traitTarget()` returns the backing object.

For core+dynamic proxies, the proxy implements `CoreDynamicProxied` (extends
`TraitProxied`) which provides both references:

```java
public interface CoreDynamicProxied extends TraitProxied {
    Object traitCore();
    Object traitDynamicStore();

    @Override
    default Object traitTarget() { return traitCore(); }
}
```

`traitTarget()` returns the core (identity object), consistent with Drools'
`CoreWrapper.getCore()`. `traitCore()` and `traitDynamicStore()` provide full
access when needed.

### ProxiedList compatibility

`ProxiedList.unwrap()` is extended to handle `CoreDynamicProxied`:

```java
private Object unwrap(Object element) {
    if (element instanceof CoreDynamicProxied cdp) {
        // Return a CoreDynamicHolder that preserves both references
        return new CoreDynamicHolder(cdp.traitCore(), cdp.traitDynamicStore());
    }
    // ... existing unwrap paths ...
}
```

`TraitProxy.create()` detects `CoreDynamicHolder` and calls the two-argument
overload, re-proxying with both core and dynamic store intact. This preserves the
round-trip: proxy → unwrap → CoreDynamicHolder → re-proxy → working proxy.

### Core setter null-guard

When a core property has a getter but no setter (read-only on the core class),
`routing.coreSetters()[ordinal]` is null. The proxy checks `PropertyDescriptor.writable()`
first — if `false`, throws `TraitPropertyException("Property 'x' on type Y is read-only")`.
If `writable` is `true` but no core setter exists (misconfigured TypeDescriptor), the
proxy throws `TraitConfigurationException`. This is the same pattern as
`TraitInvocationHandler`'s existing writable check.

### equals/hashCode contract

Identity follows the core. The dynamic store is an implementation detail, not
identity — consistent with `traitTarget()` returning the core.

```java
// equals
proxy1.equals(proxy2) iff:
  typeDescriptor.name().equals(other.typeDescriptor.name())
  && core.equals(other.core)

// hashCode
typeDescriptor.name().hashCode() * 31 + core.hashCode()
```

This matches the existing #546 pattern (`{type, target}` only) and Drools'
`CoreWrapper.getCore()` identity model.

## Routing Semantics

### Core wins on duplicates

When a property exists on both the core class (getter) and the dynamic store, the
BitSet marks it as CORE (bit=1) and the proxy always routes to the core getter.
The dynamic store cannot shadow core properties.

**Dead-data warning:** Dynamic store entries that duplicate core properties are
present but never read through the proxy. Writing to a dynamic store key that maps
to a core property has no visible effect on what the proxy returns. This should be
documented in API javadoc and surfaced in logging at **proxy creation time** (when
both the routing table AND the dynamic store are available — the routing table alone
has no access to the dynamic store instance).

### Undeclared property access

A MVEL expression accessing a property not declared in the TypeDescriptor via a
core+dynamic proxy throws `TraitPropertyException`. The TypeDescriptor is the closed
schema for the proxy. The property ordinal table has no entry for the property, so
dispatch is impossible.

Single-target proxies (#546) retain their existing behaviour for backward
compatibility.

### Eager castability check

At proxy creation time, verify every required property is satisfiable:
- Core required properties: zero additional cost — the routing table build
  determines whether each property has a core getter (bit=1 means found)
- Dynamic required properties: O(n) additional `dynamicAccessor.has(store, name)`
  calls for required properties where bit=0

The check is a **point-in-time snapshot**. It does not establish a contract that
required properties remain present after creation. Callers who remove required
properties from the dynamic store after proxy creation will encounter null returns
or errors at access time.

## Dispatch Strategy

The dispatch mechanism is strategy-based, selectable via MetaModel configuration.
All strategies use the same precomputed BitSet routing table.

### JDK Proxy + BitSet (default)

InvocationHandler with BitSet mask + `IdentityHashMap<Method, Integer>` ordinal
lookup. Per-access cost: one identity hash lookup + one bit operation + one method
dispatch. No code generation. Suitable for scripting contexts and moderate
throughput.

### LambdaMetafactory-based (high-performance)

At proxy creation, for each property where bit=1 (core), bind a `MethodHandle` to
the core class getter and wrap via `LambdaMetafactory` into a functional interface.
For bit=0 properties, use the dynamic accessor. Per-access cost: identity-keyed
functional interface lookup + direct call. No runtime compiler required — uses
JVM-native `invokedynamic`.

The BitSet is a generation-time artefact in this strategy — it determines which
properties get bound MethodHandles versus which remain dynamically dispatched. It
does not persist as a runtime structure. The bound functional interfaces are cached
per `(TypeDescriptor, coreClass)` pair in the RoutingTable cache.

Strategy selection:
```java
MetaModel metaModel = new MetaModel();
metaModel.setDispatchStrategy(DispatchStrategy.LAMBDA_META_FACTORY);
```

## SubjectKeyedMapDataAccessor

For use cases where a single global Map manages dynamic properties for multiple
core objects, `SubjectKeyedMapDataAccessor` provides subject-keyed dynamic storage
through the existing DataAccessor interface:

```java
public class SubjectKeyedMapDataAccessor implements DataAccessor {
    private final Map<Object, Map<String, Object>> store;

    @Override
    public Object get(Object target, String property) {
        Map<String, Object> subjectMap = store.get(target);
        return subjectMap != null ? subjectMap.get(property) : null;
    }

    @Override
    public void set(Object target, String property, Object value) {
        store.computeIfAbsent(target, k -> new HashMap<>()).put(property, value);
    }

    @Override
    public boolean has(Object target, String property) {
        Map<String, Object> subjectMap = store.get(target);
        return subjectMap != null && subjectMap.containsKey(property);
    }

    @Override
    public Set<String> propertyNames(Object target) {
        Map<String, Object> subjectMap = store.get(target);
        return subjectMap != null ? subjectMap.keySet() : Set.of();
    }
}
```

**Proxy path:** SubjectKeyedMapDataAccessor serves the **single-target** proxy path
only — `create(mm, typeName, core)` with SubjectKeyedMapDataAccessor registered for
the core's type. The accessor's `target` parameter IS the core object (the subject
key). It is NOT compatible with the two-reference overload (D8), where the handler
passes the dynamic store as target. These are complementary patterns.

External semantic triple stores (Jena, RDF4J) implement DataAccessor directly —
MVEL defines the accessor contract, not an RDF interface.

## Interpreter Integration

In `Mvel3InterpreterVisitor.visitCastExpression()`:

The existing MetaModel check (#546) already calls `TraitProxy.create()`. The new
overload is invoked when the caller provides both a core and dynamic store. This
requires either:
1. A new MVEL syntax for specifying core+dynamic (future work), or
2. The core+dynamic pairing established before evaluation via
   `TraitProxy.create()` called directly from Java, or
3. Declaration-time proxying via `MVELBuilder` configuration

For #682, option 2 is the primary path — the Java API creates core+dynamic proxies
directly. The interpreter casts the resulting proxy to trait interfaces using the
existing cast path.

## Compiled Mode Integration

Same as interpreter — the transpiler generates `TraitProxy.create()` calls. When
the core type is known at transpile time, the transpiler can optimise by emitting
direct accessor calls (core getter or dynamic store get) with the routing decision
baked into the generated code.

## Testing

TCK tests in both interpreted and compiled modes:

1. **Core property routing** — core getter returns the right value
2. **Dynamic property routing** — dynamic store returns the right value
3. **Core wins on duplicates** — core getter takes precedence over same-named dynamic entry
4. **Nested proxying** — core property returning a Map auto-proxied as nested trait
5. **Write-through** — setter dispatches to core setter or dynamic store correctly
6. **Eager castability** — missing required property fails at creation time
7. **Multiple traits** — same core+store castable to different trait interfaces
8. **SubjectKeyedMapDataAccessor** — global store for multiple cores
9. **Strategy switching** — same tests pass with both JDK Proxy and LambdaMetafactory
10. **Routing table caching** — second proxy creation for same core type reuses cache
11. **equals/hashCode** — two proxies over same core+store are equal
12. **Undeclared property** — accessing undeclared property throws TraitPropertyException

Themed scenario: veterinary clinic (from #546 TraitTest) extended with
core animal records + dynamic clinical observations.

## Scope

### In scope (#682)
- `CoreTraitInvocationHandler` — two-target routing with BitSet dispatch
- `RoutingTable` record — BitSet + ordinal map + cached Method references
- Routing table cache in MetaModel — per `(TypeDescriptor, coreClass)` pair
- `TraitProxy.create()` overload — `(MetaModel, String, Object core, Object store)`
- Eager castability check at proxy creation
- `SubjectKeyedMapDataAccessor` — subject-keyed Map-backed DataAccessor
- `DispatchStrategy` enum + MetaModel configuration
- JDK Proxy + BitSet strategy (default)
- LambdaMetafactory strategy (high-performance)
- ByteBuddy integration for core+dynamic abstract class proxying (see below)
- Interpreter integration via existing cast path
- TCK tests in both modes

### ByteBuddy core+dynamic path

For TypeDescriptors whose `javaType` is an abstract class, the existing
`AbstractClassProxyFactory` SPI takes a single accessor and target. The core+dynamic
path requires a new overload:

```java
public interface AbstractClassProxyFactory {
    // Existing — single target
    Object create(MetaModel metaModel, TypeDescriptor type,
                  DataAccessor accessor, Object target);

    // New — core+dynamic (default throws UnsupportedOperationException)
    default Object create(MetaModel metaModel, TypeDescriptor type,
                          RoutingTable routing,
                          Object core, DataAccessor coreAccessor,
                          Object dynamicStore, DataAccessor dynamicAccessor) {
        throw new UnsupportedOperationException(
            "This factory does not support core+dynamic proxying");
    }
}
```

`ByteBuddyProxyFactory` overrides both. The core+dynamic variant generates a
subclass holding both references. Each abstract getter is intercepted with BitSet
routing — bit=1 delegates to core via coreAccessor, bit=0 to dynamicStore via
dynamicAccessor. The generated class implements `CoreDynamicProxied`.

### Future work
- MVEL syntax for core+dynamic pairing in expressions
- `RoutingPolicy` per TypeDescriptor (CORE_WINS, DYNAMIC_WINS, PROPERTY_SPECIFIC)
- Provenance-aware DataAccessor implementations
- Temporal property access (property values over time)
- Multi-valued properties (RDF-style)
- Proxy instance caching for core+dynamic pairs

## References

- mvel/mvel#682 — issue
- mvel/mvel#546 — trait foundation (proxy infrastructure)
- mvel/mvel#676 — parent epic (trait system extensions)
- Drools `TraitableBean` — `_getDynamicProperties()` pattern
- Drools `TraitCoreWrapperClassBuilderImpl` — ASM-generated core wrappers
- Drools `TraitRegistryImpl.bind()` — BitSet mask for hard/soft field routing
- Drools `AbstractProxyClassBuilderImpl.buildShadowMethod()` — hardcoded core dispatch
- `TraitProxy.java` — existing single-target proxy creation
- `TraitInvocationHandler.java` — existing single-target dispatch
- `MetaModel.java` — type registry and accessor resolution
- `DataAccessor.java` — property access interface
- `ReflectiveDataAccessor.java` — reflection-based accessor
- `MapDataAccessor.java` — Map-based accessor
- Decision review: `/Users/mdproctor/reviews/mvel/issue-682-decision-20261217-091532/`
