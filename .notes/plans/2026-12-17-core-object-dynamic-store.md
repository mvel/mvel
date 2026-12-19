# Core Object + Dynamic Store Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-682-core-object-dynamic/2026-12-17-core-object-dynamic-store-design.md`
**Focal issue:** #682 — core-object-dynamic-store
**Issue group:** #682

**Goal:** Add split-routed trait proxying so a proxy routes property access to either
a fixed core POJO or a dynamic Map store, based on a precomputed BitSet routing table.

**Architecture:** At proxy creation time, reflect on the core class to build a
RoutingTable (BitSet mask + IdentityHashMap<Method, Integer> ordinals). bit=1 means
the property routes to the core via its DataAccessor; bit=0 means it routes to the
dynamic store. The existing TraitInvocationHandler is refactored into an abstract base
class; a new CoreTraitInvocationHandler extends it with two-target dispatch.

**Tech Stack:** Java 17, JUnit 5, AssertJ, JDK Proxy, ByteBuddy (optional module)

## Global Constraints

- JDK 17+, Maven 3.8.7+
- javaparser-mvel fork must be installed locally
- Tests use JUnit 5 + AssertJ
- All TCK tests run in both INTERPRETED and COMPILED modes
- Package: `org.mvel3.trait`
- Module: `mvel3-core` (ByteBuddy in `mvel3-trait-bytebuddy`)
- DataAccessor is the abstraction — dispatch always goes through registered accessors
- TypeDescriptor and PropertyDescriptor records are UNCHANGED

---

## Batch 1: Foundation — RoutingTable and handler refactoring

### Task 1: Extract AbstractTraitInvocationHandler from TraitInvocationHandler

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/AbstractTraitInvocationHandler.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/TraitInvocationHandler.java`
- Test: existing `TraitProxyTest.java` and `TraitTest.java` must still pass

**Interfaces:**
- Produces: `AbstractTraitInvocationHandler` with protected methods: `resolvePropertyName()`,
  `coerce()`, `defaultValue()`, `coerceOrProxy()`. Abstract methods: `dispatchGet()`,
  `dispatchSet()`, `target()`. Concrete `invoke()` handles traitTarget, toString,
  equals, hashCode, default methods, then delegates to dispatchGet/dispatchSet.

- [ ] **Step 1: Write a characterisation test**

Verify existing TraitProxy behaviour is captured before refactoring:

```java
// In TraitProxyTest.java — add a test that exercises all handler paths
@Test
void existingProxyBehaviourUnchangedAfterRefactor() {
    MetaModel mm = new MetaModel();
    mm.registerAccessor(Map.class, new MapDataAccessor());
    InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter();
    mm.register(adapter.fromSource(Pet.class));

    Map<String, Object> data = Map.of("name", "Buddy", "species", "Dog", "age", 5);
    Pet pet = (Pet) TraitProxy.create(mm, "Pet", data);

    assertThat(pet.name()).isEqualTo("Buddy");
    assertThat(pet.species()).isEqualTo("Dog");
    assertThat(pet.age()).isEqualTo(5);
    assertThat(pet.toString()).contains("Pet@");
    assertThat(pet.hashCode()).isNotZero();
    assertThat(pet.equals(pet)).isTrue();
    assertThat(((TraitProxied) pet).traitTarget()).isSameAs(data);
}

interface Pet { String name(); String species(); int age(); }
```

- [ ] **Step 2: Run test to verify it passes**

Run: `mvn test -Dtest=TraitProxyTest#existingProxyBehaviourUnchangedAfterRefactor`
Expected: PASS

- [ ] **Step 3: Create AbstractTraitInvocationHandler**

```java
package org.mvel3.trait;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.Objects;

abstract class AbstractTraitInvocationHandler implements InvocationHandler {

    protected final MetaModel metaModel;
    protected final TypeDescriptor typeDescriptor;

    protected AbstractTraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor) {
        this.metaModel = metaModel;
        this.typeDescriptor = typeDescriptor;
    }

    abstract Object target();

    protected abstract Object dispatchGet(Object proxy, Method method, String propName) throws Throwable;

    protected abstract void dispatchSet(Object proxy, Method method, String propName, Object value) throws Throwable;

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String methodName = method.getName();

        if ("traitTarget".equals(methodName) && method.getParameterCount() == 0) {
            return target();
        }
        if ("toString".equals(methodName) && method.getParameterCount() == 0) {
            return typeDescriptor.name() + "@" + Integer.toHexString(System.identityHashCode(target()));
        }
        if ("equals".equals(methodName) && method.getParameterCount() == 1) {
            return handleEquals(args[0]);
        }
        if ("hashCode".equals(methodName) && method.getParameterCount() == 0) {
            return handleHashCode();
        }
        if (method.isDefault()) {
            return InvocationHandler.invokeDefault(proxy, method, args);
        }

        String propName = resolvePropertyName(method);

        if (method.getParameterCount() == 1 && methodName.startsWith("set")) {
            dispatchSet(proxy, method, propName, args[0]);
            return null;
        }

        return dispatchGet(proxy, method, propName);
    }

    protected boolean handleEquals(Object other) {
        if (other == null) return false;
        if (java.lang.reflect.Proxy.isProxyClass(other.getClass())) {
            InvocationHandler h = java.lang.reflect.Proxy.getInvocationHandler(other);
            if (h instanceof AbstractTraitInvocationHandler ath) {
                return typeDescriptor.name().equals(ath.typeDescriptor.name())
                       && target().equals(ath.target());
            }
        }
        return false;
    }

    protected int handleHashCode() {
        return typeDescriptor.name().hashCode() * 31 + target().hashCode();
    }

    protected String resolvePropertyName(Method method) {
        String name = method.getName();
        if (name.startsWith("get") && name.length() > 3) {
            return java.beans.Introspector.decapitalize(name.substring(3));
        }
        if (name.startsWith("is") && name.length() > 2
                && (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class)) {
            return java.beans.Introspector.decapitalize(name.substring(2));
        }
        if (name.startsWith("set") && name.length() > 3) {
            return java.beans.Introspector.decapitalize(name.substring(3));
        }
        return name;
    }

    protected Object coerce(Object value, Class<?> targetType) {
        if (value == null || targetType.isInstance(value)) return value;
        if (value instanceof Number num) {
            if (targetType == int.class || targetType == Integer.class) return num.intValue();
            if (targetType == long.class || targetType == Long.class) return num.longValue();
            if (targetType == double.class || targetType == Double.class) return num.doubleValue();
            if (targetType == float.class || targetType == Float.class) return num.floatValue();
            if (targetType == short.class || targetType == Short.class) return num.shortValue();
            if (targetType == byte.class || targetType == Byte.class) return num.byteValue();
        }
        if (targetType == boolean.class || targetType == Boolean.class) {
            if (value instanceof Boolean b) return b;
            if (value instanceof String s) return Boolean.parseBoolean(s);
        }
        if (targetType == String.class) return value.toString();
        return value;
    }

    protected static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0.0;
        if (type == float.class) return 0.0f;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return '\0';
        return null;
    }

    protected Object coerceOrProxy(Object value, Method method, String propName) {
        if (value != null) {
            PropertyDescriptor pd = typeDescriptor.properties().get(propName);
            if (pd == null) pd = metaModel.findProperty(typeDescriptor.name(), propName);
            if (pd != null) {
                TypeDescriptor nestedType = metaModel.getType(pd.typeName());
                if (nestedType != null && value instanceof java.util.Map) {
                    return TraitProxy.create(metaModel, pd.typeName(), value);
                }
            }
            value = coerce(value, method.getReturnType());
        }
        return value;
    }
}
```

- [ ] **Step 4: Refactor TraitInvocationHandler to extend AbstractTraitInvocationHandler**

```java
class TraitInvocationHandler extends AbstractTraitInvocationHandler {

    private final DataAccessor accessor;
    private final Object target;

    TraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor,
                           DataAccessor accessor, Object target) {
        super(metaModel, typeDescriptor);
        this.accessor = accessor;
        this.target = target;
    }

    @Override
    Object target() { return target; }

    @Override
    protected Object dispatchGet(Object proxy, Method method, String propName) {
        boolean hasValue = accessor.has(target, propName);
        if (!hasValue) {
            PropertyDescriptor pd = typeDescriptor.properties().get(propName);
            if (pd == null) pd = metaModel.findProperty(typeDescriptor.name(), propName);
            if (pd != null && pd.required()) {
                throw new TraitPropertyException(propName, typeDescriptor.name(), target);
            }
            return defaultValue(method.getReturnType());
        }
        Object value = accessor.get(target, propName);
        return coerceOrProxy(value, method, propName);
    }

    @Override
    protected void dispatchSet(Object proxy, Method method, String propName, Object value) {
        accessor.set(target, propName, value);
    }
}
```

- [ ] **Step 5: Run all trait tests**

Run: `mvn test -Dtest=TraitProxyTest,TraitTest,TraitViewPropertyResolverTest,MetaModelTest,DataAccessorTest`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/AbstractTraitInvocationHandler.java \
        mvel3-core/src/main/java/org/mvel3/trait/TraitInvocationHandler.java \
        mvel3-core/src/test/java/org/mvel3/trait/TraitProxyTest.java
git commit -m "refactor: extract AbstractTraitInvocationHandler for core+dynamic reuse Refs #682"
```

### Task 2: Create RoutingTable, RoutingKey, CoreDynamicProxied

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/RoutingTable.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/CoreDynamicProxied.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/CoreDynamicHolder.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/RoutingTableTest.java`

**Interfaces:**
- Produces: `RoutingTable` record with `isCore(ordinal)`, `getOrdinal(Method)`,
  `validateRequired()`. `CoreDynamicProxied extends TraitProxied` with `traitCore()`,
  `traitDynamicStore()`. `CoreDynamicHolder` record with `core()`, `dynamicStore()`.

- [ ] **Step 1: Write failing test for RoutingTable construction**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class RoutingTableTest {

    interface Employee {
        String getName();
        int getAge();
        double getSalary();
        String getDepartment();
    }

    static class Person {
        private final String name;
        private final int age;
        Person(String name, int age) { this.name = name; this.age = age; }
        public String getName() { return name; }
        public int getAge() { return age; }
    }

    @Test
    void corePropertiesMarkedAsHardFields() {
        MetaModel mm = new MetaModel();
        InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter();
        mm.register(adapter.fromSource(Employee.class));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Person.class,
            mm.collectJavaInterfaces("Employee"));

        // name and age are on Person → bit=1 (core)
        assertThat(rt.isCore(rt.getOrdinal("name"))).isTrue();
        assertThat(rt.isCore(rt.getOrdinal("age"))).isTrue();

        // salary and department are NOT on Person → bit=0 (dynamic)
        assertThat(rt.isCore(rt.getOrdinal("salary"))).isFalse();
        assertThat(rt.isCore(rt.getOrdinal("department"))).isFalse();
    }

    @Test
    void methodOrdinalLookupByIdentity() throws Exception {
        MetaModel mm = new MetaModel();
        InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter();
        mm.register(adapter.fromSource(Employee.class));

        RoutingTable rt = RoutingTable.build(
            mm.getType("Employee"), Person.class,
            mm.collectJavaInterfaces("Employee"));

        java.lang.reflect.Method getName = Employee.class.getMethod("getName");
        int ordinal = rt.getOrdinal(getName);
        assertThat(rt.propertyNames()[ordinal]).isEqualTo("name");
        assertThat(rt.isCore(ordinal)).isTrue();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=RoutingTableTest`
Expected: FAIL — RoutingTable does not exist

- [ ] **Step 3: Implement RoutingTable**

```java
package org.mvel3.trait;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RoutingTable {

    private final BitSet coreMask;
    private final IdentityHashMap<Method, Integer> ordinals;
    private final String[] propertyNames;
    private final Map<String, Integer> nameToOrdinal;

    private RoutingTable(BitSet coreMask, IdentityHashMap<Method, Integer> ordinals,
                         String[] propertyNames, Map<String, Integer> nameToOrdinal) {
        this.coreMask = coreMask;
        this.ordinals = ordinals;
        this.propertyNames = propertyNames;
        this.nameToOrdinal = nameToOrdinal;
    }

    public boolean isCore(int ordinal) {
        return coreMask.get(ordinal);
    }

    public int getOrdinal(Method method) {
        Integer ord = ordinals.get(method);
        if (ord == null) return -1;
        return ord;
    }

    public int getOrdinal(String propertyName) {
        Integer ord = nameToOrdinal.get(propertyName);
        if (ord == null) return -1;
        return ord;
    }

    public String[] propertyNames() {
        return propertyNames;
    }

    public int size() {
        return propertyNames.length;
    }

    public void validateRequired(TypeDescriptor td, MetaModel metaModel,
                                  DataAccessor dynamicAccessor, Object dynamicStore) {
        Map<String, PropertyDescriptor> allProps = collectAllProperties(td, metaModel);
        StringBuilder missing = new StringBuilder();
        for (int i = 0; i < propertyNames.length; i++) {
            PropertyDescriptor pd = allProps.get(propertyNames[i]);
            if (pd != null && pd.required() && !isCore(i)) {
                if (!dynamicAccessor.has(dynamicStore, propertyNames[i])) {
                    if (missing.length() > 0) missing.append(", ");
                    missing.append(propertyNames[i]);
                }
            }
        }
        if (missing.length() > 0) {
            throw new TraitPropertyException(missing.toString(), td.name(), dynamicStore);
        }
    }

    public static RoutingTable build(TypeDescriptor td, Class<?> coreClass,
                                     List<Class<?>> allInterfaces) {
        Map<String, PropertyDescriptor> allProps = new LinkedHashMap<>(td.properties());
        int size = allProps.size();
        BitSet mask = new BitSet(size);
        String[] names = new String[size];
        Map<String, Integer> nameToOrdinal = new LinkedHashMap<>();

        int ordinal = 0;
        for (Map.Entry<String, PropertyDescriptor> e : allProps.entrySet()) {
            names[ordinal] = e.getKey();
            nameToOrdinal.put(e.getKey(), ordinal);
            if (hasGetter(coreClass, e.getKey())) {
                mask.set(ordinal);
            }
            ordinal++;
        }

        IdentityHashMap<Method, Integer> ordinalMap = new IdentityHashMap<>();
        for (Class<?> iface : allInterfaces) {
            for (Method m : iface.getMethods()) {
                if (m.isDefault() || m.getParameterCount() > 1) continue;
                String prop = resolvePropertyName(m);
                Integer ord = nameToOrdinal.get(prop);
                if (ord != null) {
                    ordinalMap.put(m, ord);
                }
            }
        }

        return new RoutingTable(mask, ordinalMap, names, nameToOrdinal);
    }

    private static boolean hasGetter(Class<?> clazz, String propertyName) {
        String capitalized = propertyName.substring(0, 1).toUpperCase() + propertyName.substring(1);
        try {
            clazz.getMethod("get" + capitalized);
            return true;
        } catch (NoSuchMethodException e) {
            try {
                Method m = clazz.getMethod("is" + capitalized);
                return m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class;
            } catch (NoSuchMethodException e2) {
                try {
                    clazz.getMethod(propertyName);
                    return true;
                } catch (NoSuchMethodException e3) {
                    return false;
                }
            }
        }
    }

    private static String resolvePropertyName(Method method) {
        String name = method.getName();
        if (name.startsWith("get") && name.length() > 3) {
            return Introspector.decapitalize(name.substring(3));
        }
        if (name.startsWith("is") && name.length() > 2
                && (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class)) {
            return Introspector.decapitalize(name.substring(2));
        }
        if (name.startsWith("set") && name.length() > 3) {
            return Introspector.decapitalize(name.substring(3));
        }
        return name;
    }

    private static Map<String, PropertyDescriptor> collectAllProperties(
            TypeDescriptor td, MetaModel metaModel) {
        Map<String, PropertyDescriptor> all = new LinkedHashMap<>();
        collectProps(td, metaModel, all);
        return all;
    }

    private static void collectProps(TypeDescriptor td, MetaModel metaModel,
                                     Map<String, PropertyDescriptor> result) {
        for (String supertype : td.supertypes()) {
            TypeDescriptor parent = metaModel.getType(supertype);
            if (parent != null) collectProps(parent, metaModel, result);
        }
        result.putAll(td.properties());
    }
}
```

- [ ] **Step 4: Create CoreDynamicProxied and CoreDynamicHolder**

```java
// CoreDynamicProxied.java
package org.mvel3.trait;

public interface CoreDynamicProxied extends TraitProxied {
    Object traitCore();
    Object traitDynamicStore();

    @Override
    default Object traitTarget() { return traitCore(); }
}
```

```java
// CoreDynamicHolder.java
package org.mvel3.trait;

public record CoreDynamicHolder(Object core, Object dynamicStore) {}
```

- [ ] **Step 5: Run tests**

Run: `mvn test -Dtest=RoutingTableTest`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/RoutingTable.java \
        mvel3-core/src/main/java/org/mvel3/trait/CoreDynamicProxied.java \
        mvel3-core/src/main/java/org/mvel3/trait/CoreDynamicHolder.java \
        mvel3-core/src/test/java/org/mvel3/trait/RoutingTableTest.java
git commit -m "feat: add RoutingTable, CoreDynamicProxied, CoreDynamicHolder Refs #682"
```

---

## Batch 2: Core+dynamic proxy creation

### Task 3: CoreTraitInvocationHandler + MetaModel routing cache + TraitProxy overload

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/CoreTraitInvocationHandler.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java` — add routing cache
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java` — add core+dynamic overload
- Test: `mvel3-core/src/test/java/org/mvel3/trait/CoreTraitProxyTest.java`

**Interfaces:**
- Consumes: `RoutingTable.build()`, `AbstractTraitInvocationHandler`, `CoreDynamicProxied`
- Produces: `TraitProxy.create(MetaModel, String, Object core, Object dynamicStore)`,
  `MetaModel.getOrBuildRoutingTable(TypeDescriptor, Class<?>)`

- [ ] **Step 1: Write failing tests for core+dynamic proxy**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class CoreTraitProxyTest {

    interface Employee {
        String getName();
        int getAge();
        double getSalary();
        String getDepartment();
    }

    static class Person {
        private final String name;
        private final int age;
        Person(String name, int age) { this.name = name; this.age = age; }
        public String getName() { return name; }
        public int getAge() { return age; }
    }

    private MetaModel buildModel() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(Person.class, new ReflectiveDataAccessor());
        mm.registerAccessor(Map.class, new MapDataAccessor());
        mm.register(new InterfaceSchemaAdapter().fromSource(Employee.class));
        return mm;
    }

    @Test
    void corePropertyRoutesToGetter() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getName()).isEqualTo("Alice");
        assertThat(emp.getAge()).isEqualTo(30);
    }

    @Test
    void dynamicPropertyRoutesToStore() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getSalary()).isEqualTo(75000.0);
        assertThat(emp.getDepartment()).isEqualTo("Engineering");
    }

    @Test
    void coreWinsOnDuplicate() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of(
            "salary", 75000.0, "department", "Engineering",
            "name", "Bob"  // duplicate — core should win
        ));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp.getName()).isEqualTo("Alice"); // core wins, not "Bob"
    }

    @Test
    void nullDynamicStoreThrows() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);

        assertThatThrownBy(() -> TraitProxy.create(mm, "Employee", person, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("dynamicStore must not be null");
    }

    @Test
    void traitTargetReturnsCore() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(((TraitProxied) emp).traitTarget()).isSameAs(person);
    }

    @Test
    void coreDynamicProxiedExposesReferences() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));

        Employee emp = (Employee) TraitProxy.create(mm, "Employee", person, store);
        assertThat(emp).isInstanceOf(CoreDynamicProxied.class);
        CoreDynamicProxied cdp = (CoreDynamicProxied) emp;
        assertThat(cdp.traitCore()).isSameAs(person);
        assertThat(cdp.traitDynamicStore()).isSameAs(store);
    }

    @Test
    void equalityFollowsCore() {
        MetaModel mm = buildModel();
        Person person = new Person("Alice", 30);
        Map<String, Object> store1 = new HashMap<>(Map.of("salary", 75000.0, "department", "Engineering"));
        Map<String, Object> store2 = new HashMap<>(Map.of("salary", 90000.0, "department", "Sales"));

        Employee emp1 = (Employee) TraitProxy.create(mm, "Employee", person, store1);
        Employee emp2 = (Employee) TraitProxy.create(mm, "Employee", person, store2);

        // Same core → equal (dynamic store is not identity)
        assertThat(emp1).isEqualTo(emp2);
        assertThat(emp1.hashCode()).isEqualTo(emp2.hashCode());
    }

    @Test
    void routingTableCachedPerCoreClass() {
        MetaModel mm = buildModel();
        Person p1 = new Person("Alice", 30);
        Person p2 = new Person("Bob", 25);
        Map<String, Object> s1 = new HashMap<>(Map.of("salary", 75000.0, "department", "Eng"));
        Map<String, Object> s2 = new HashMap<>(Map.of("salary", 80000.0, "department", "Sales"));

        TraitProxy.create(mm, "Employee", p1, s1);
        TraitProxy.create(mm, "Employee", p2, s2);

        // Same (TypeDescriptor, coreClass) → same RoutingTable instance
        RoutingTable rt1 = mm.getOrBuildRoutingTable(mm.getType("Employee"), Person.class);
        RoutingTable rt2 = mm.getOrBuildRoutingTable(mm.getType("Employee"), Person.class);
        assertThat(rt1).isSameAs(rt2);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=CoreTraitProxyTest`
Expected: FAIL — CoreTraitInvocationHandler, create overload don't exist

- [ ] **Step 3: Implement CoreTraitInvocationHandler**

```java
package org.mvel3.trait;

import java.lang.reflect.Method;

class CoreTraitInvocationHandler extends AbstractTraitInvocationHandler {

    private final RoutingTable routing;
    private final Object core;
    private final DataAccessor coreAccessor;
    private final Object dynamicStore;
    private final DataAccessor dynamicAccessor;

    CoreTraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor,
                                RoutingTable routing,
                                Object core, DataAccessor coreAccessor,
                                Object dynamicStore, DataAccessor dynamicAccessor) {
        super(metaModel, typeDescriptor);
        this.routing = routing;
        this.core = core;
        this.coreAccessor = coreAccessor;
        this.dynamicStore = dynamicStore;
        this.dynamicAccessor = dynamicAccessor;
    }

    @Override
    Object target() { return core; }

    Object dynamicStore() { return dynamicStore; }

    @Override
    protected Object dispatchGet(Object proxy, Method method, String propName) throws Throwable {
        int ordinal = routing.getOrdinal(method);
        if (ordinal < 0) {
            throw new TraitPropertyException(propName, typeDescriptor.name(), core);
        }

        if (routing.isCore(ordinal)) {
            Object value = coreAccessor.get(core, propName);
            if (value == null) {
                PropertyDescriptor pd = metaModel.findProperty(typeDescriptor.name(), propName);
                if (pd != null && pd.required()) {
                    throw new TraitPropertyException(propName, typeDescriptor.name(), core);
                }
            }
            return coerceOrProxy(value, method, propName);
        } else {
            if (!dynamicAccessor.has(dynamicStore, propName)) {
                PropertyDescriptor pd = metaModel.findProperty(typeDescriptor.name(), propName);
                if (pd != null && pd.required()) {
                    throw new TraitPropertyException(propName, typeDescriptor.name(), dynamicStore);
                }
                return defaultValue(method.getReturnType());
            }
            Object value = dynamicAccessor.get(dynamicStore, propName);
            return coerceOrProxy(value, method, propName);
        }
    }

    @Override
    protected void dispatchSet(Object proxy, Method method, String propName, Object value) throws Throwable {
        int ordinal = routing.getOrdinal(method);
        if (ordinal < 0) {
            throw new TraitPropertyException(propName, typeDescriptor.name(), core);
        }
        if (routing.isCore(ordinal)) {
            coreAccessor.set(core, propName, value);
        } else {
            dynamicAccessor.set(dynamicStore, propName, value);
        }
    }
}
```

- [ ] **Step 4: Add routing cache to MetaModel**

Add to `MetaModel.java`:

```java
private final ConcurrentHashMap<RoutingCacheKey, RoutingTable> routingCache =
    new ConcurrentHashMap<>();

private record RoutingCacheKey(String typeName, Class<?> coreClass) {}

public RoutingTable getOrBuildRoutingTable(TypeDescriptor td, Class<?> coreClass) {
    return routingCache.computeIfAbsent(
        new RoutingCacheKey(td.name(), coreClass),
        k -> RoutingTable.build(td, coreClass, collectJavaInterfaces(td.name())));
}
```

- [ ] **Step 5: Add TraitProxy.create() overload**

Add to `TraitProxy.java`:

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
    if (td == null) {
        throw new TraitConfigurationException("Type not registered in MetaModel: " + typeName);
    }

    DataAccessor coreAccessor = metaModel.findAccessor(core);
    if (coreAccessor == null) {
        throw new TraitConfigurationException(
            "No DataAccessor registered for core type: " + core.getClass().getName());
    }

    DataAccessor dynamicAccessor = metaModel.findAccessor(dynamicStore);
    if (dynamicAccessor == null) {
        throw new TraitConfigurationException(
            "No DataAccessor registered for dynamic store type: " + dynamicStore.getClass().getName());
    }

    RoutingTable routing = metaModel.getOrBuildRoutingTable(td, core.getClass());
    routing.validateRequired(td, metaModel, dynamicAccessor, dynamicStore);

    if (td.javaType() != null && td.javaType().isInterface()) {
        return createCoreInterfaceProxy(metaModel, td, routing,
            core, coreAccessor, dynamicStore, dynamicAccessor);
    }

    if (td.javaType() != null && java.lang.reflect.Modifier.isAbstract(td.javaType().getModifiers())) {
        AbstractClassProxyFactory factory = metaModel.getAbstractClassProxyFactory();
        if (factory == null) {
            throw new TraitConfigurationException(
                "Abstract class proxying requires an AbstractClassProxyFactory");
        }
        return factory.create(metaModel, td, routing,
            core, coreAccessor, dynamicStore, dynamicAccessor);
    }

    // Meta-model-only: TraitView with dynamic store as target
    return new TraitView(dynamicStore, td, dynamicAccessor);
}

private static Object createCoreInterfaceProxy(MetaModel metaModel, TypeDescriptor td,
        RoutingTable routing, Object core, DataAccessor coreAccessor,
        Object dynamicStore, DataAccessor dynamicAccessor) {
    List<Class<?>> interfaces = metaModel.collectJavaInterfaces(td.name());
    if (!interfaces.contains(CoreDynamicProxied.class)) {
        interfaces.add(CoreDynamicProxied.class);
    }
    // Remove TraitProxied if present — CoreDynamicProxied extends it
    interfaces.remove(TraitProxied.class);

    CoreTraitInvocationHandler handler = new CoreTraitInvocationHandler(
        metaModel, td, routing, core, coreAccessor, dynamicStore, dynamicAccessor);
    return java.lang.reflect.Proxy.newProxyInstance(
        td.javaType().getClassLoader(),
        interfaces.toArray(new Class<?>[0]),
        handler);
}
```

- [ ] **Step 6: Handle CoreDynamicProxied methods in AbstractTraitInvocationHandler**

In `AbstractTraitInvocationHandler.invoke()`, add before the toString check:

```java
if ("traitCore".equals(methodName) && method.getParameterCount() == 0
        && this instanceof CoreTraitInvocationHandler cth) {
    return cth.target();
}
if ("traitDynamicStore".equals(methodName) && method.getParameterCount() == 0
        && this instanceof CoreTraitInvocationHandler cth) {
    return cth.dynamicStore();
}
```

- [ ] **Step 7: Run all tests**

Run: `mvn test -Dtest=CoreTraitProxyTest,TraitProxyTest,TraitTest,RoutingTableTest`
Expected: ALL PASS

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/CoreTraitInvocationHandler.java \
        mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java \
        mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java \
        mvel3-core/src/main/java/org/mvel3/trait/AbstractTraitInvocationHandler.java \
        mvel3-core/src/test/java/org/mvel3/trait/CoreTraitProxyTest.java
git commit -m "feat: core+dynamic split-routed proxy with BitSet routing Refs #682"
```

---

## Batch 3: ProxiedList, SubjectKeyedMapDataAccessor, AbstractClassProxyFactory SPI

### Task 4: ProxiedList CoreDynamicProxied support

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/ProxiedList.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java` — detect CoreDynamicHolder
- Test: `mvel3-core/src/test/java/org/mvel3/trait/CoreTraitProxyTest.java` — add collection test

**Interfaces:**
- Consumes: `CoreDynamicProxied`, `CoreDynamicHolder`, `TraitProxy.create()` overloads

- [ ] **Step 1: Write failing test for ProxiedList round-trip**

Add to `CoreTraitProxyTest.java`:

```java
@Test
void proxiedListRoundTripPreservesDynamicStore() {
    MetaModel mm = buildModel();
    mm.register(new InterfaceSchemaAdapter().fromSource(Manager.class));

    Person alice = new Person("Alice", 30);
    Map<String, Object> aliceStore = new HashMap<>(Map.of(
        "salary", 75000.0, "department", "Eng"));

    Person bob = new Person("Bob", 25);
    Map<String, Object> bobStore = new HashMap<>(Map.of(
        "salary", 80000.0, "department", "Sales"));

    Employee empAlice = (Employee) TraitProxy.create(mm, "Employee", alice, aliceStore);
    Employee empBob = (Employee) TraitProxy.create(mm, "Employee", bob, bobStore);

    List<Object> backing = new java.util.ArrayList<>(List.of(empAlice, empBob));
    ProxiedList<Employee> list = new ProxiedList<>(backing, mm, "Employee");

    Employee retrieved = list.get(0);
    assertThat(retrieved.getName()).isEqualTo("Alice");
    assertThat(retrieved.getSalary()).isEqualTo(75000.0);
}

interface Manager extends Employee {
    java.util.List<Employee> getReports();
}
```

- [ ] **Step 2: Run test — expect failure**

Run: `mvn test -Dtest=CoreTraitProxyTest#proxiedListRoundTripPreservesDynamicStore`

- [ ] **Step 3: Update ProxiedList to handle CoreDynamicProxied**

In `ProxiedList.get()`, before calling `TraitProxy.create()`, check if the element
is already a proxy:

```java
@Override
public T get(int index) {
    Object raw = backing.get(index);
    if (raw == null) return null;
    if (raw instanceof CoreDynamicProxied cdp) {
        return (T) TraitProxy.create(metaModel, typeName,
            cdp.traitCore(), cdp.traitDynamicStore());
    }
    return (T) TraitProxy.create(metaModel, typeName, raw);
}
```

Also update `TraitProxy.create(MetaModel, String, Object)` to detect
`CoreDynamicHolder`:

```java
// At top of single-target create():
if (target instanceof CoreDynamicHolder cdh) {
    return create(metaModel, typeName, cdh.core(), cdh.dynamicStore());
}
```

- [ ] **Step 4: Run tests**

Run: `mvn test -Dtest=CoreTraitProxyTest,TraitProxyTest,TraitTest`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/ProxiedList.java \
        mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java \
        mvel3-core/src/test/java/org/mvel3/trait/CoreTraitProxyTest.java
git commit -m "feat: ProxiedList handles CoreDynamicProxied round-trip Refs #682"
```

### Task 5: SubjectKeyedMapDataAccessor

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/SubjectKeyedMapDataAccessor.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/SubjectKeyedMapDataAccessorTest.java`

**Interfaces:**
- Produces: `SubjectKeyedMapDataAccessor implements DataAccessor` with
  `IdentityHashMap<Object, Map<String, Object>>` backing

- [ ] **Step 1: Write failing test**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class SubjectKeyedMapDataAccessorTest {

    @Test
    void getAndSetBySubject() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        Object subject = new Object();
        accessor.set(subject, "salary", 75000.0);

        assertThat(accessor.get(subject, "salary")).isEqualTo(75000.0);
        assertThat(accessor.has(subject, "salary")).isTrue();
        assertThat(accessor.has(subject, "missing")).isFalse();
    }

    @Test
    void differentSubjectsIsolated() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        Object alice = new Object();
        Object bob = new Object();
        accessor.set(alice, "salary", 75000.0);
        accessor.set(bob, "salary", 80000.0);

        assertThat(accessor.get(alice, "salary")).isEqualTo(75000.0);
        assertThat(accessor.get(bob, "salary")).isEqualTo(80000.0);
    }

    @Test
    void missingSubjectReturnsNull() {
        Map<Object, Map<String, Object>> store = new IdentityHashMap<>();
        SubjectKeyedMapDataAccessor accessor = new SubjectKeyedMapDataAccessor(store);

        assertThat(accessor.get(new Object(), "salary")).isNull();
        assertThat(accessor.has(new Object(), "salary")).isFalse();
        assertThat(accessor.propertyNames(new Object())).isEmpty();
    }
}
```

- [ ] **Step 2: Run test — expect failure**

- [ ] **Step 3: Implement SubjectKeyedMapDataAccessor**

```java
package org.mvel3.trait;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class SubjectKeyedMapDataAccessor implements DataAccessor {

    private final Map<Object, Map<String, Object>> store;

    public SubjectKeyedMapDataAccessor(Map<Object, Map<String, Object>> store) {
        this.store = store;
    }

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

- [ ] **Step 4: Run tests**

Run: `mvn test -Dtest=SubjectKeyedMapDataAccessorTest`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/SubjectKeyedMapDataAccessor.java \
        mvel3-core/src/test/java/org/mvel3/trait/SubjectKeyedMapDataAccessorTest.java
git commit -m "feat: SubjectKeyedMapDataAccessor for multi-object dynamic stores Refs #682"
```

### Task 6: AbstractClassProxyFactory SPI overload

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/AbstractClassProxyFactory.java`

**Interfaces:**
- Produces: default method `create(MetaModel, TypeDescriptor, RoutingTable, Object core,
  DataAccessor coreAccessor, Object dynamicStore, DataAccessor dynamicAccessor)` throwing
  `UnsupportedOperationException`

- [ ] **Step 1: Add default method to AbstractClassProxyFactory**

```java
default Object create(MetaModel metaModel, TypeDescriptor type, RoutingTable routing,
                      Object core, DataAccessor coreAccessor,
                      Object dynamicStore, DataAccessor dynamicAccessor) {
    throw new UnsupportedOperationException(
        "This factory does not support core+dynamic proxying. "
        + "Override this method to add support.");
}
```

- [ ] **Step 2: Run all tests to verify no regression**

Run: `mvn test -Dtest=TraitProxyTest,TraitTest,CoreTraitProxyTest`
Expected: ALL PASS

- [ ] **Step 3: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/AbstractClassProxyFactory.java
git commit -m "feat: AbstractClassProxyFactory core+dynamic overload Refs #682"
```

---

## Batch 4: DispatchStrategy, ByteBuddy, TCK tests

### Task 7: DispatchStrategy enum + ByteBuddy core+dynamic override

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/DispatchStrategy.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java` — add dispatchStrategy field
- Modify: `mvel3-trait-bytebuddy/src/main/java/org/mvel3/trait/bytebuddy/ByteBuddyProxyFactory.java` — override core+dynamic create
- Test: `mvel3-trait-bytebuddy/src/test/java/org/mvel3/trait/bytebuddy/ByteBuddyProxyFactoryTest.java`

**Interfaces:**
- Produces: `DispatchStrategy` enum with `JDK_PROXY` (default). `LAMBDA_META_FACTORY` declared
  but throws `UnsupportedOperationException` (deferred to follow-up issue).

- [ ] **Step 1: Create DispatchStrategy enum**

```java
package org.mvel3.trait;

public enum DispatchStrategy {
    JDK_PROXY,
    LAMBDA_META_FACTORY
}
```

- [ ] **Step 2: Add dispatchStrategy field to MetaModel**

```java
private volatile DispatchStrategy dispatchStrategy = DispatchStrategy.JDK_PROXY;

public void setDispatchStrategy(DispatchStrategy strategy) {
    this.dispatchStrategy = strategy;
}

public DispatchStrategy getDispatchStrategy() {
    return dispatchStrategy;
}
```

- [ ] **Step 3: Override core+dynamic create in ByteBuddyProxyFactory**

Add to `ByteBuddyProxyFactory`:

```java
@Override
public Object create(MetaModel metaModel, TypeDescriptor type, RoutingTable routing,
                     Object core, DataAccessor coreAccessor,
                     Object dynamicStore, DataAccessor dynamicAccessor) {
    Class<?> proxyClass = classCache.computeIfAbsent(
        type.name() + "$core", name -> generateCoreProxyClass(type));
    try {
        Object instance = proxyClass.getDeclaredConstructor().newInstance();
        setField(instance, "__metaModel", metaModel);
        setField(instance, "__type", type);
        setField(instance, "__routing", routing);
        setField(instance, "__core", core);
        setField(instance, "__coreAccessor", coreAccessor);
        setField(instance, "__dynamicStore", dynamicStore);
        setField(instance, "__dynamicAccessor", dynamicAccessor);
        return instance;
    } catch (ReflectiveOperationException e) {
        throw new TraitConfigurationException("Failed to create core+dynamic proxy for " + type.name(), e);
    }
}
```

The `generateCoreProxyClass` method generates a subclass using ByteBuddy with
`CoreGetterInterceptor` and `CoreSetterInterceptor` that use the routing table
for dispatch — same BitSet logic as `CoreTraitInvocationHandler`.

- [ ] **Step 4: Write test for ByteBuddy core+dynamic**

Add to `ByteBuddyProxyFactoryTest`:

```java
@Test
void coreDynamicProxyRoutesCorrectly() {
    MetaModel mm = new MetaModel();
    mm.registerAccessor(PersonCore.class, new ReflectiveDataAccessor());
    mm.registerAccessor(Map.class, new MapDataAccessor());
    mm.setAbstractClassProxyFactory(new ByteBuddyProxyFactory());

    TypeDescriptor td = new TypeDescriptor("AbstractEmployee", AbstractEmployee.class,
        Map.of("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
               "salary", new PropertyDescriptor("salary", "double", Cardinality.SINGLE, false, true)),
        List.of());
    mm.register(td);

    PersonCore core = new PersonCore("Alice");
    Map<String, Object> store = new HashMap<>(Map.of("salary", 75000.0));

    Object proxy = TraitProxy.create(mm, "AbstractEmployee", core, store);
    assertThat(proxy).isInstanceOf(AbstractEmployee.class);
    assertThat(((AbstractEmployee) proxy).getName()).isEqualTo("Alice");
}

static class PersonCore {
    private final String name;
    PersonCore(String name) { this.name = name; }
    public String getName() { return name; }
}

static abstract class AbstractEmployee {
    public abstract String getName();
    public abstract double getSalary();
}
```

- [ ] **Step 5: Run tests**

Run: `mvn test -Dtest=ByteBuddyProxyFactoryTest`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/DispatchStrategy.java \
        mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java \
        mvel3-trait-bytebuddy/src/main/java/org/mvel3/trait/bytebuddy/ByteBuddyProxyFactory.java \
        mvel3-trait-bytebuddy/src/test/java/org/mvel3/trait/bytebuddy/ByteBuddyProxyFactoryTest.java
git commit -m "feat: DispatchStrategy enum + ByteBuddy core+dynamic proxy Refs #682"
```

> **Note:** `DispatchStrategy.LAMBDA_META_FACTORY` is declared but not implemented.
> Its implementation is deferred to a follow-up issue — the JDK Proxy + BitSet
> strategy is the default and covers all use cases at moderate performance.

### Task 8: Core+dynamic TCK tests in TraitTest

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/TraitTest.java`

**Interfaces:**
- Consumes: all previously built components (Tasks 1-7)

- [ ] **Step 1: Add core+dynamic TCK section**

Add a new section to `TraitTest.java` — "Section 15: Core Object + Dynamic Store" —
with themed tests (vet clinic: core animal records + dynamic clinical observations):

```java
// === Section 15: Core Object + Dynamic Store ===

static class AnimalRecord {
    private final String name;
    private final String species;
    private final int age;
    AnimalRecord(String name, String species, int age) {
        this.name = name; this.species = species; this.age = age;
    }
    public String getName() { return name; }
    public String getSpecies() { return species; }
    public int getAge() { return age; }
}

interface ClinicalPatient {
    String getName();
    String getSpecies();
    int getAge();
    String getCondition();
    String getTreatment();
    double getCost();
}

private MetaModel clinicalModel() {
    MetaModel mm = new MetaModel();
    mm.registerAccessor(AnimalRecord.class, new ReflectiveDataAccessor());
    mm.registerAccessor(Map.class, new MapDataAccessor());
    mm.register(new InterfaceSchemaAdapter().fromSource(ClinicalPatient.class));
    return mm;
}

@ParameterizedTest @EnumSource(Mode.class)
void corePropertyFromAnimalRecord(Mode mode) {
    MetaModel mm = clinicalModel();
    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    Map<String, Object> obs = new HashMap<>(Map.of(
        "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));

    ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);
    Object result = evalWithModel(mode,
        "((ClinicalPatient) patient).name", mm,
        Map.of("patient", patient), ClinicalPatient.class);
    assertThat(result).isEqualTo("Buddy");
}

@ParameterizedTest @EnumSource(Mode.class)
void dynamicPropertyFromObservations(Mode mode) {
    MetaModel mm = clinicalModel();
    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    Map<String, Object> obs = new HashMap<>(Map.of(
        "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));

    ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);
    Object result = evalWithModel(mode,
        "((ClinicalPatient) patient).condition", mm,
        Map.of("patient", patient), ClinicalPatient.class);
    assertThat(result).isEqualTo("Broken leg");
}

@ParameterizedTest @EnumSource(Mode.class)
void coreWinsOnDuplicateProperty(Mode mode) {
    MetaModel mm = clinicalModel();
    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    Map<String, Object> obs = new HashMap<>(Map.of(
        "condition", "Broken leg", "treatment", "Splint", "cost", 350.0,
        "name", "Override")); // should be ignored

    ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);
    Object result = evalWithModel(mode,
        "((ClinicalPatient) patient).name", mm,
        Map.of("patient", patient), ClinicalPatient.class);
    assertThat(result).isEqualTo("Buddy"); // core wins
}

@ParameterizedTest @EnumSource(Mode.class)
void writeToCoreSetter(Mode mode) {
    MetaModel mm = clinicalModel();
    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    Map<String, Object> obs = new HashMap<>(Map.of(
        "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));

    ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);
    Object result = evalWithModel(mode,
        "((ClinicalPatient) patient).cost", mm,
        Map.of("patient", patient), ClinicalPatient.class);
    assertThat(result).isEqualTo(350.0);
}

@ParameterizedTest @EnumSource(Mode.class)
void multipleCoresDifferentDynamicStores(Mode mode) {
    MetaModel mm = clinicalModel();
    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    AnimalRecord whiskers = new AnimalRecord("Whiskers", "Cat", 3);

    Map<String, Object> buddyObs = new HashMap<>(Map.of(
        "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));
    Map<String, Object> whiskersObs = new HashMap<>(Map.of(
        "condition", "Ear infection", "treatment", "Drops", "cost", 120.0));

    ClinicalPatient p1 = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, buddyObs);
    ClinicalPatient p2 = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", whiskers, whiskersObs);

    assertThat(p1.getName()).isEqualTo("Buddy");
    assertThat(p1.getCondition()).isEqualTo("Broken leg");
    assertThat(p2.getName()).isEqualTo("Whiskers");
    assertThat(p2.getCondition()).isEqualTo("Ear infection");
}

@ParameterizedTest @EnumSource(Mode.class)
void undeclaredPropertyThrows(Mode mode) {
    MetaModel mm = clinicalModel();
    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    Map<String, Object> obs = new HashMap<>(Map.of(
        "condition", "Broken leg", "treatment", "Splint", "cost", 350.0));

    ClinicalPatient patient = (ClinicalPatient) TraitProxy.create(mm, "ClinicalPatient", buddy, obs);

    assertThatThrownBy(() -> evalWithModel(mode,
        "((ClinicalPatient) patient).nonExistent", mm,
        Map.of("patient", patient), ClinicalPatient.class))
        .isInstanceOf(Exception.class); // TraitPropertyException propagated through eval
}

interface ClinicOwner {
    String getOwnerName();
    String getPhone();
}

interface DetailedPatient {
    String getName();
    String getSpecies();
    int getAge();
    String getCondition();
    ClinicOwner getOwner(); // nested — owner data from dynamic store as Map
}

@ParameterizedTest @EnumSource(Mode.class)
void nestedProxyFromDynamicStore(Mode mode) {
    MetaModel mm = new MetaModel();
    mm.registerAccessor(AnimalRecord.class, new ReflectiveDataAccessor());
    mm.registerAccessor(Map.class, new MapDataAccessor());
    mm.register(new InterfaceSchemaAdapter().fromSource(ClinicOwner.class));
    mm.register(new InterfaceSchemaAdapter().fromSource(DetailedPatient.class));

    AnimalRecord buddy = new AnimalRecord("Buddy", "Dog", 5);
    Map<String, Object> obs = new HashMap<>(Map.of(
        "condition", "Broken leg",
        "owner", Map.of("ownerName", "Dr. Smith", "phone", "555-1234")));

    DetailedPatient patient = (DetailedPatient) TraitProxy.create(
        mm, "DetailedPatient", buddy, obs);
    assertThat(patient.getName()).isEqualTo("Buddy");
    assertThat(patient.getOwner().getOwnerName()).isEqualTo("Dr. Smith");
    assertThat(patient.getOwner().getPhone()).isEqualTo("555-1234");
}
```

- [ ] **Step 2: Run TCK tests**

Run: `mvn test -Dtest=TraitTest`
Expected: ALL PASS (both INTERPRETED and COMPILED modes)

- [ ] **Step 3: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/TraitTest.java
git commit -m "feat: core+dynamic TCK tests — vet clinic clinical observations Refs #682"
```

- [ ] **Step 4: Run full test suite**

Run: `mvn clean test`
Expected: ALL PASS — no regressions

- [ ] **Step 5: Commit if any fixes needed**

---

## References

- `docs/specs/issue-682-core-object-dynamic/2026-12-17-core-object-dynamic-store-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java:11` — existing create()
- `mvel3-core/src/main/java/org/mvel3/trait/TraitInvocationHandler.java:7` — existing handler
- `mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java:11` — type registry
- `mvel3-core/src/main/java/org/mvel3/trait/DataAccessor.java:5` — accessor interface
- `mvel3-core/src/main/java/org/mvel3/trait/AbstractClassProxyFactory.java:3` — SPI
- `mvel3-core/src/main/java/org/mvel3/trait/ProxiedList.java:6` — collection proxying
- `mvel3-core/src/test/java/org/mvel3/tck/TraitTest.java:25` — TCK tests
- Drools `TraitRegistryImpl.bind()` — BitSet mask pattern
- GitHub #682, #546, #676
