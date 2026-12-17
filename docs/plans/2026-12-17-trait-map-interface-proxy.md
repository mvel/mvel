# Trait-Based Meta-Model and Typed Proxy System — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** docs/specs/issue-546-trait-map-interface-proxy/2026-12-17-trait-map-interface-proxy-design.md
**Focal issue:** #546 — trait-map-interface-proxy
**Issue group:** #546

**Goal:** Implement a meta-model-first trait system that provides type-safe access to heterogeneous backing stores (Map, POJO, etc.) through interface/class proxying and direct accessor calls.

**Architecture:** Schema sources (Java interfaces, etc.) feed TypeDescriptors into a MetaModel registry. At cast time, `TraitProxy.create()` selects a strategy (JDK Proxy for interfaces, ByteBuddy for abstract classes, TraitView for meta-model-only types) and delegates property access through a pluggable DataAccessor. The interpreter and transpiler both check MetaModel before existing type resolution.

**Tech Stack:** Java 17+, JDK Proxy, ByteBuddy (optional module), ANTLR4 visitor, JavaParser AST rewriter

## Global Constraints

- Package: `org.mvel3.trait` in `mvel3-core`
- ByteBuddy in optional `mvel3-trait-bytebuddy` module
- MetaModel is not a singleton — instance-based, passed via EvalContext/CompilerParameters
- TypeDescriptor records are immutable (defensive copies in compact constructor)
- TraitProxy.create() is the single entry point for all proxy creation
- MetaModel check always precedes resolveClass()/convertToUsage()
- All TCK tests run in both COMPILED and INTERPRETED modes

---

## Batch 1: Meta-Model Foundation

Safe wrap point: core API types compile and pass unit tests. No MVEL integration yet.

### Task 1: Core Types and Exceptions

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/Cardinality.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/PropertyDescriptor.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TypeDescriptor.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitView.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitPropertyException.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitConfigurationException.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitCommand.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitProxied.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/AbstractClassProxyFactory.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/TypeDescriptorTest.java`

**Interfaces:**
- Produces: `TypeDescriptor(String name, Class<?> javaType, Map<String, PropertyDescriptor> properties, List<String> supertypes)`, `PropertyDescriptor(String name, String typeName, Cardinality cardinality, boolean required, boolean writable)`, `Cardinality.{SINGLE, LIST, SET, MAP}`, `TraitView(Object target, TypeDescriptor type, DataAccessor accessor)`, `TraitPropertyException(String propertyName, String typeName, Object target)`, `TraitConfigurationException(String message)`, `@TraitCommand`, `TraitProxied.traitTarget()`, `AbstractClassProxyFactory.create(MetaModel, TypeDescriptor, DataAccessor, Object)`

- [ ] **Step 1: Write failing tests for TypeDescriptor immutability and PropertyDescriptor**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class TypeDescriptorTest {

    @Test
    void typeDescriptorEnforcesImmutableProperties() {
        Map<String, PropertyDescriptor> props = new HashMap<>();
        props.put("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false));
        TypeDescriptor td = new TypeDescriptor("Person", null, props, List.of());

        assertThatThrownBy(() -> td.properties().put("age",
                new PropertyDescriptor("age", "int", Cardinality.SINGLE, false, true)))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void typeDescriptorEnforcesImmutableSupertypes() {
        List<String> supers = new ArrayList<>(List.of("Person"));
        TypeDescriptor td = new TypeDescriptor("Employee", null, Map.of(), supers);

        assertThatThrownBy(() -> td.supertypes().add("Manager"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void typeDescriptorDefensiveCopyPreventsExternalMutation() {
        Map<String, PropertyDescriptor> props = new HashMap<>();
        props.put("name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false));
        TypeDescriptor td = new TypeDescriptor("Person", null, props, List.of());

        props.put("injected", new PropertyDescriptor("injected", "String", Cardinality.SINGLE, false, false));
        assertThat(td.properties()).doesNotContainKey("injected");
    }

    @Test
    void traitPropertyExceptionCarriesContext() {
        var ex = new TraitPropertyException("salary", "Employee",
                Map.of("name", "Alice"));
        assertThat(ex.propertyName()).isEqualTo("salary");
        assertThat(ex.typeName()).isEqualTo("Employee");
        assertThat(ex.target()).isInstanceOf(Map.class);
        assertThat(ex.getMessage()).contains("salary").contains("Employee");
    }

    @Test
    void propertyDescriptorWritableFlag() {
        var ro = new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false);
        var rw = new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, true);
        assertThat(ro.writable()).isFalse();
        assertThat(rw.writable()).isTrue();
    }
}
```

- [ ] **Step 2: Run tests — verify they fail (classes don't exist)**

Run: `mvn test -pl mvel3-core -Dtest=TypeDescriptorTest -DfailIfNoTests=false`
Expected: Compilation failure

- [ ] **Step 3: Implement all core types**

Create each file per the spec. Key implementation details:
- `TypeDescriptor`: record with compact constructor doing defensive copies (see spec §Core API)
- `PropertyDescriptor`: simple record with 5 fields
- `Cardinality`: enum with SINGLE, LIST, SET, MAP
- `TraitView`: simple record with 3 fields (target, type, accessor) — DataAccessor will compile once Task 2 creates it
- `TraitPropertyException`: RuntimeException with propertyName, typeName, target fields and accessors
- `TraitConfigurationException`: RuntimeException with message constructor
- `@TraitCommand`: runtime annotation on METHOD
- `TraitProxied`: interface with `Object traitTarget()`
- `AbstractClassProxyFactory`: interface with `Object create(MetaModel, TypeDescriptor, DataAccessor, Object)`

Note: `TraitView` and `AbstractClassProxyFactory` reference `DataAccessor` and `MetaModel` which are created in Tasks 2 and 3. Create stub interfaces first so this compiles, then fill in Tasks 2-3.

- [ ] **Step 4: Run tests — verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=TypeDescriptorTest`
Expected: All 5 tests PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/ mvel3-core/src/test/java/org/mvel3/trait/
git commit -m "feat: add core trait types — TypeDescriptor, PropertyDescriptor, Cardinality, exceptions Refs #546"
```

### Task 2: DataAccessor + Built-in Implementations

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/DataAccessor.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/MapDataAccessor.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/ReflectiveDataAccessor.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/DataAccessorTest.java`

**Interfaces:**
- Produces: `DataAccessor.{get, set, has, propertyNames}`, `MapDataAccessor`, `ReflectiveDataAccessor`

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class DataAccessorTest {

    @Test
    void mapAccessorGetAndSet() {
        var accessor = new MapDataAccessor();
        Map<String, Object> map = new HashMap<>(Map.of("name", "Alice"));

        assertThat(accessor.get(map, "name")).isEqualTo("Alice");
        accessor.set(map, "age", 30);
        assertThat(accessor.get(map, "age")).isEqualTo(30);
    }

    @Test
    void mapAccessorHasAndPropertyNames() {
        var accessor = new MapDataAccessor();
        Map<String, Object> map = new HashMap<>(Map.of("name", "Alice", "active", true));

        assertThat(accessor.has(map, "name")).isTrue();
        assertThat(accessor.has(map, "missing")).isFalse();
        assertThat(accessor.propertyNames(map)).containsExactlyInAnyOrder("name", "active");
    }

    @Test
    void mapAccessorDistinguishesAbsentFromNull() {
        var accessor = new MapDataAccessor();
        Map<String, Object> map = new HashMap<>();
        map.put("present", null);

        assertThat(accessor.has(map, "present")).isTrue();
        assertThat(accessor.get(map, "present")).isNull();
        assertThat(accessor.has(map, "absent")).isFalse();
    }

    @Test
    void reflectiveAccessorGetAndSet() {
        var accessor = new ReflectiveDataAccessor();
        var person = new TestPerson("Alice", 30);

        assertThat(accessor.get(person, "name")).isEqualTo("Alice");
        accessor.set(person, "name", "Bob");
        assertThat(accessor.get(person, "name")).isEqualTo("Bob");
    }

    @Test
    void reflectiveAccessorHas() {
        var accessor = new ReflectiveDataAccessor();
        var person = new TestPerson("Alice", 30);

        assertThat(accessor.has(person, "name")).isTrue();
        assertThat(accessor.has(person, "nonexistent")).isFalse();
    }

    public static class TestPerson {
        private String name;
        private int age;
        public TestPerson(String name, int age) { this.name = name; this.age = age; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public int getAge() { return age; }
        public void setAge(int age) { this.age = age; }
    }
}
```

- [ ] **Step 2: Run tests — verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=DataAccessorTest -DfailIfNoTests=false`
Expected: Compilation failure

- [ ] **Step 3: Implement DataAccessor interface + MapDataAccessor + ReflectiveDataAccessor**

- `DataAccessor`: interface with get/set/has/propertyNames (see spec §DataAccessor)
- `MapDataAccessor`: delegates to `Map.get/put/containsKey/keySet`, casts target to `Map<String, Object>`
- `ReflectiveDataAccessor`: uses `Introspector.decapitalize` + reflection to find getters/setters. `has()` checks if a getter exists. Cache method lookups per class.

- [ ] **Step 4: Run tests — verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=DataAccessorTest`
Expected: All 5 tests PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/DataAccessor.java mvel3-core/src/main/java/org/mvel3/trait/MapDataAccessor.java mvel3-core/src/main/java/org/mvel3/trait/ReflectiveDataAccessor.java mvel3-core/src/test/java/org/mvel3/trait/DataAccessorTest.java
git commit -m "feat: add DataAccessor interface + MapDataAccessor + ReflectiveDataAccessor Refs #546"
```

### Task 3: MetaModel Registry

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/MetaModelTest.java`

**Interfaces:**
- Consumes: TypeDescriptor, PropertyDescriptor, DataAccessor, AbstractClassProxyFactory
- Produces: `MetaModel.{getType, getTypeForClass, register, registerAccessor, findAccessor, setAbstractClassProxyFactory, getAbstractClassProxyFactory, resolve, isSubtype, findProperty, collectJavaInterfaces}`

- [ ] **Step 1: Write failing tests for MetaModel**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class MetaModelTest {

    @Test
    void registerAndLookupByName() {
        var model = new MetaModel();
        var td = new TypeDescriptor("Person", null, Map.of(
            "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false)
        ), List.of());
        model.register(td);
        assertThat(model.getType("Person")).isSameAs(td);
    }

    @Test
    void registerDuplicateNameThrows() {
        var model = new MetaModel();
        var td1 = new TypeDescriptor("Person", null, Map.of(), List.of());
        var td2 = new TypeDescriptor("Person", null, Map.of(), List.of());
        model.register(td1);
        assertThatThrownBy(() -> model.register(td2))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void supertypesMustBeRegisteredFirst() {
        var model = new MetaModel();
        var employee = new TypeDescriptor("Employee", null, Map.of(), List.of("Person"));
        assertThatThrownBy(() -> model.register(employee))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void isSubtypeWalksHierarchy() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Person", null, Map.of(), List.of()));
        model.register(new TypeDescriptor("Employee", null, Map.of(), List.of("Person")));
        model.register(new TypeDescriptor("Manager", null, Map.of(), List.of("Employee")));

        assertThat(model.isSubtype("Manager", "Person")).isTrue();
        assertThat(model.isSubtype("Person", "Manager")).isFalse();
        assertThat(model.isSubtype("Manager", "Manager")).isTrue();
    }

    @Test
    void findPropertyWalksSupertypeChain() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Person", null, Map.of(
            "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, true, false)
        ), List.of()));
        model.register(new TypeDescriptor("Employee", null, Map.of(
            "salary", new PropertyDescriptor("salary", "double", Cardinality.SINGLE, false, true)
        ), List.of("Person")));

        assertThat(model.findProperty("Employee", "salary").name()).isEqualTo("salary");
        assertThat(model.findProperty("Employee", "name").name()).isEqualTo("name");
        assertThat(model.findProperty("Employee", "missing")).isNull();
    }

    @Test
    void findPropertyChildShadowsParent() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Base", null, Map.of(
            "x", new PropertyDescriptor("x", "String", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.register(new TypeDescriptor("Child", null, Map.of(
            "x", new PropertyDescriptor("x", "int", Cardinality.SINGLE, true, true)
        ), List.of("Base")));

        assertThat(model.findProperty("Child", "x").typeName()).isEqualTo("int");
    }

    @Test
    void findAccessorResolutionOrder() {
        var model = new MetaModel();
        var mapAccessor = new MapDataAccessor();
        model.registerAccessor(Map.class, mapAccessor);

        Map<String, Object> map = new HashMap<>();
        assertThat(model.findAccessor(map)).isSameAs(mapAccessor);
        assertThat(model.findAccessor("not a map")).isNull();
    }

    @Test
    void collectJavaInterfacesFromHierarchy() {
        var model = new MetaModel();
        model.register(new TypeDescriptor("Person", Person.class, Map.of(), List.of()));
        model.register(new TypeDescriptor("Employee", Employee.class, Map.of(), List.of("Person")));

        List<Class<?>> ifaces = model.collectJavaInterfaces("Employee");
        assertThat(ifaces).contains(Employee.class, Person.class);
    }

    interface Person { String name(); }
    interface Employee extends Person { String department(); }
}
```

- [ ] **Step 2: Run tests — verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MetaModelTest -DfailIfNoTests=false`

- [ ] **Step 3: Implement MetaModel**

Implement per spec §MetaModel Registry, §MetaModel invariants, §Accessor resolution order, §isSubtype cycle guard. Key implementation:
- `ConcurrentHashMap<String, TypeDescriptor>` for type registry
- `ConcurrentHashMap<Class<?>, DataAccessor>` for accessor registry
- `isSubtype()` with visited-set cycle guard
- `findProperty()` walking supertype chain, child shadows parent
- `findAccessor()` with exact class → superclass chain → interfaces BFS
- `collectJavaInterfaces()` BFS over supertypes collecting interface javaTypes
- Registration validation: name uniqueness, javaType uniqueness, supertype pre-validation

- [ ] **Step 4: Run tests — verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MetaModelTest`
Expected: All 8 tests PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java mvel3-core/src/test/java/org/mvel3/trait/MetaModelTest.java
git commit -m "feat: add MetaModel registry with type hierarchy, property resolution, accessor lookup Refs #546"
```

---

## Batch 2: Schema Adapter + Proxy Layer

Safe wrap point: can create proxies programmatically and test them directly (no MVEL integration yet).

### Task 4: InterfaceSchemaAdapter

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/SchemaAdapter.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/InterfaceSchemaAdapter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/InterfaceSchemaAdapterTest.java`

**Interfaces:**
- Consumes: TypeDescriptor, PropertyDescriptor, Cardinality, @TraitCommand
- Produces: `SchemaAdapter<S>.fromSource(S)`, `InterfaceSchemaAdapter.fromSource(Class<?>)`

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class InterfaceSchemaAdapterTest {

    interface SimpleEmployee {
        String getName();
        boolean isActive();
        void setName(String name);
    }

    interface RecordStyleEmployee {
        String name();
        int age();
        List<String> skills();
    }

    interface WithCommand {
        String name();
        @TraitCommand boolean close();
    }

    interface WithDefault {
        String name();
        default String greeting() { return "Hello, " + name(); }
    }

    @Test
    void javaBeanGetterBecomesReadProperty() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(SimpleEmployee.class);
        assertThat(td.name()).isEqualTo("SimpleEmployee");
        assertThat(td.javaType()).isEqualTo(SimpleEmployee.class);

        var nameProp = td.properties().get("name");
        assertThat(nameProp).isNotNull();
        assertThat(nameProp.typeName()).isEqualTo("String");
        assertThat(nameProp.writable()).isTrue();

        var activeProp = td.properties().get("active");
        assertThat(activeProp).isNotNull();
        assertThat(activeProp.typeName()).isEqualTo("boolean");
    }

    @Test
    void recordStyleMethodBecomesProperty() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(RecordStyleEmployee.class);
        assertThat(td.properties()).containsKeys("name", "age", "skills");
        assertThat(td.properties().get("skills").cardinality()).isEqualTo(Cardinality.LIST);
        assertThat(td.properties().get("skills").typeName()).isEqualTo("String");
    }

    @Test
    void traitCommandMethodExcluded() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(WithCommand.class);
        assertThat(td.properties()).containsKey("name");
        assertThat(td.properties()).doesNotContainKey("close");
    }

    @Test
    void defaultMethodExcluded() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(WithDefault.class);
        assertThat(td.properties()).containsKey("name");
        assertThat(td.properties()).doesNotContainKey("greeting");
    }

    @Test
    void requiredDefaultsFalse() {
        var adapter = new InterfaceSchemaAdapter();
        TypeDescriptor td = adapter.fromSource(SimpleEmployee.class);
        assertThat(td.properties().get("name").required()).isFalse();
    }
}
```

- [ ] **Step 2: Run tests — verify they fail**
- [ ] **Step 3: Implement SchemaAdapter interface + InterfaceSchemaAdapter**

Implement per spec §SchemaAdapter. Key: reflect on interface methods, apply JavaBean naming via `Introspector.decapitalize()`, detect get/is/set patterns, exclude default methods, exclude @TraitCommand, resolve generic return types per the spec's resolution table.

- [ ] **Step 4: Run tests — verify they pass**
- [ ] **Step 5: Commit**

### Task 5: TraitInvocationHandler + TraitProxy

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitInvocationHandler.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/TraitProxyTest.java`

**Interfaces:**
- Consumes: MetaModel, TypeDescriptor, DataAccessor, MapDataAccessor, InterfaceSchemaAdapter, TraitView, AbstractClassProxyFactory
- Produces: `TraitProxy.create(MetaModel, String, Object)`, `TraitInvocationHandler` (package-visible `target()` accessor)

- [ ] **Step 1: Write failing tests for proxy creation and property delegation**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class TraitProxyTest {

    interface Employee {
        String name();
        int age();
        boolean isActive();
    }

    interface Department {
        String name();
    }

    interface EmployeeWithDept {
        String name();
        Department department();
    }

    @Test
    void proxyDelegatesGettersToMap() {
        MetaModel model = buildModel();
        Map<String, Object> map = Map.of("name", "Alice", "age", 30, "active", true);

        Employee emp = (Employee) TraitProxy.create(model, "Employee", map);
        assertThat(emp.name()).isEqualTo("Alice");
        assertThat(emp.age()).isEqualTo(30);
        assertThat(emp.isActive()).isTrue();
    }

    @Test
    void proxyNestedAutoProxy() {
        MetaModel model = new MetaModel();
        var adapter = new InterfaceSchemaAdapter();
        model.register(adapter.fromSource(Department.class));
        model.register(adapter.fromSource(EmployeeWithDept.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> dept = Map.of("name", "Engineering");
        Map<String, Object> emp = Map.of("name", "Alice", "department", dept);

        EmployeeWithDept proxy = (EmployeeWithDept) TraitProxy.create(model, "EmployeeWithDept", emp);
        assertThat(proxy.name()).isEqualTo("Alice");
        assertThat(proxy.department().name()).isEqualTo("Engineering");
    }

    @Test
    void proxyNullTargetReturnsNull() {
        MetaModel model = buildModel();
        assertThat(TraitProxy.create(model, "Employee", null)).isNull();
    }

    @Test
    void proxyNoAccessorThrowsConfigException() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Foo", null, Map.of(), List.of()));

        assertThatThrownBy(() -> TraitProxy.create(model, "Foo", "a string"))
            .isInstanceOf(TraitConfigurationException.class);
    }

    @Test
    void metaModelOnlyTypeReturnsTraitView() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Thing", null, Map.of(
            "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Object result = TraitProxy.create(model, "Thing", Map.of("name", "test"));
        assertThat(result).isInstanceOf(TraitView.class);
    }

    @Test
    void proxyToStringAndEqualsAndHashCode() {
        MetaModel model = buildModel();
        Map<String, Object> map = Map.of("name", "Alice", "age", 30, "active", true);

        Employee emp1 = (Employee) TraitProxy.create(model, "Employee", map);
        Employee emp2 = (Employee) TraitProxy.create(model, "Employee", map);
        assertThat(emp1.toString()).contains("Employee");
        assertThat(emp1).isEqualTo(emp2);
        assertThat(emp1.hashCode()).isEqualTo(emp2.hashCode());
    }

    private MetaModel buildModel() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Employee.class));
        model.registerAccessor(Map.class, new MapDataAccessor());
        return model;
    }
}
```

- [ ] **Step 2: Run tests — verify they fail**
- [ ] **Step 3: Implement TraitInvocationHandler + TraitProxy**

Implement per spec §TraitInvocationHandler (priority-ordered method dispatch) and §TraitProxy (single entry point with routing: interface → JDK Proxy, abstract class → SPI, null → TraitView). Include type coercion reusing castTo() pattern. Include nested auto-proxying.

- [ ] **Step 4: Run tests — verify they pass**
- [ ] **Step 5: Commit**

### Task 6: TraitViewPropertyResolver + ProxiedList

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/trait/TraitViewPropertyResolver.java`
- Create: `mvel3-core/src/main/java/org/mvel3/trait/ProxiedList.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/TraitViewPropertyResolverTest.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/ProxiedListTest.java`

**Interfaces:**
- Consumes: TraitView, MetaModel, TypeDescriptor, PropertyDescriptor, DataAccessor, TraitProxy, TraitInvocationHandler, TraitProxied
- Produces: `TraitViewPropertyResolver implements PropertyResolver`, `ProxiedList<T> extends AbstractList<T>`

- [ ] **Step 1: Write failing tests for TraitViewPropertyResolver**

Test that it resolves properties on TraitView targets, throws for undeclared properties, throws for missing required properties, returns null for missing optional properties.

- [ ] **Step 2: Write failing tests for ProxiedList**

Test lazy element proxying via `get()`, write-through via `set()`/`add()`, null element passthrough on read, null element rejection on write, `unwrap()` for JDK Proxy and TraitView inputs.

- [ ] **Step 3: Implement both**

TraitViewPropertyResolver per spec §DataAccessor / PropertyResolver relationship. ProxiedList per spec §Collections — ProxiedList.

- [ ] **Step 4: Run tests — verify they pass**
- [ ] **Step 5: Commit**

---

## Batch 3: Interpreter Integration

Safe wrap point: trait casts work in MVEL interpreted mode.

### Task 7: EvalContext.withMetaModel() + Interpreter Cast Changes

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/InterpretedEvaluator.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/TraitInterpreterTest.java`

**Interfaces:**
- Consumes: MetaModel, TraitProxy, TraitViewPropertyResolver
- Produces: `EvalContext.withMetaModel(MetaModel)`, `EvalContext.getMetaModel()`, modified `visitCastExpression`, `visitInlineCastExpression`

- [ ] **Step 1: Write failing TCK-style tests for interpreted mode**

```java
package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class TraitInterpreterTest {

    interface Foo {
        String bar();
    }

    interface Bar {
        String name();
    }

    interface FooWithNested {
        Bar bar();
        boolean happy();
    }

    @Test
    void castMapToInterfaceInInterpreted() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Foo.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> context = new HashMap<>();
        context.put("data", Map.of("bar", "hello"));

        Object result = MVEL.map()
            .metaModel(model)
            .importing(Foo.class)
            .out(Object.class)
            .expression("((Foo) data).bar()")
            .interpreted()
            .compile()
            .eval(context);

        assertThat(result).isEqualTo("hello");
    }

    @Test
    void nestedMapProxyInInterpreted() {
        MetaModel model = new MetaModel();
        var adapter = new InterfaceSchemaAdapter();
        model.register(adapter.fromSource(Bar.class));
        model.register(adapter.fromSource(FooWithNested.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> bar = Map.of("name", "dog");
        Map<String, Object> foo = Map.of("bar", bar, "happy", true);
        Map<String, Object> context = new HashMap<>();
        context.put("data", foo);

        Object result = MVEL.map()
            .metaModel(model)
            .importing(FooWithNested.class, Bar.class)
            .out(Object.class)
            .expression("((FooWithNested) data).bar().name()")
            .interpreted()
            .compile()
            .eval(context);

        assertThat(result).isEqualTo("dog");
    }

    @Test
    void requiredPropertyMissingThrows() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Strict", Strict.class, Map.of(
            "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, true, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> context = new HashMap<>();
        context.put("data", Map.of());

        assertThatThrownBy(() -> MVEL.map()
            .metaModel(model)
            .importing(Strict.class)
            .out(Object.class)
            .expression("((Strict) data).id()")
            .interpreted()
            .compile()
            .eval(context))
            .isInstanceOf(TraitPropertyException.class);
    }

    interface Strict { String id(); }
}
```

- [ ] **Step 2: Run tests — verify they fail**

- [ ] **Step 3: Modify EvalContext**

Add `metaModel` field, `withMetaModel()` method, `getMetaModel()` with parent delegation. Change resolver list from `List.of()` to `new ArrayList<>()`. See spec §MetaModel propagation for exact implementation.

- [ ] **Step 4: Modify InterpretedEvaluator**

Thread the MetaModel from MVELBuilder through to EvalContext. Add `metaModel` parameter to `InterpretedEvaluator` constructor, call `evalContext.withMetaModel(metaModel)` in `eval()`.

- [ ] **Step 5: Modify Mvel3InterpreterVisitor.visitCastExpression()**

Add MetaModel check before `resolveClass()` per spec §Interpreter Integration. Steps: extract typeName → check metaModel → null guard → TraitProxy.create() → return. Same for `visitInlineCastExpression` and the infix-cast workaround.

- [ ] **Step 6: Add metaModel() to MVELBuilder fluent API**

Add `.metaModel(MetaModel)` to `MVELBuilder` or the appropriate builder in the chain so tests can pass a MetaModel through the build pipeline.

- [ ] **Step 7: Run tests — verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=TraitInterpreterTest`

- [ ] **Step 8: Run full test suite — verify no regressions**

Run: `mvn test -pl mvel3-core`

- [ ] **Step 9: Commit**

---

## Batch 4: Compiled Mode Integration

Safe wrap point: trait casts work in MVEL compiled mode.

### Task 8: CompilerParameters + Transpiler Changes

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/CompilerParameters.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/MVELCompiler.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/trait/TraitCompilerTest.java`

**Interfaces:**
- Consumes: MetaModel, TraitProxy, CompilerParameters
- Produces: `CompilerParameters.metaModel()` field, modified `processCastExpr()`

- [ ] **Step 1: Write failing TCK-style tests for compiled mode**

Similar to Task 7 tests but using `.compiled()` instead of `.interpreted()`. Test same scenarios: cast, nested proxy, required property missing.

- [ ] **Step 2: Run tests — verify they fail**

- [ ] **Step 3: Add metaModel to CompilerParameters**

Add `MetaModel metaModel` field to the `CompilerParameters` record. Thread it from `MVELBuilder.compile()` through `MVELCompiler`.

- [ ] **Step 4: Modify MVELToJavaRewriter.processCastExpr()**

Add MetaModel check before `convertToUsage()` per spec §Compiled Mode Integration. Extract typeName string from `node.getType().asString()`, check MetaModel, generate `TraitProxy.create()` call or direct accessor calls.

- [ ] **Step 5: Run tests — verify they pass**
- [ ] **Step 6: Run full test suite — verify no regressions**

Run: `mvn test -pl mvel3-core`

- [ ] **Step 7: Commit**

### Task 9: TCK Tests — Both Modes

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/trait/TraitTCKTest.java`

**Interfaces:**
- Consumes: All trait types, MVEL API

- [ ] **Step 1: Write comprehensive TCK tests**

Tests that run in BOTH compiled and interpreted modes using the `TranspilerTest` interface pattern. Themed scenarios:

1. **Medical triage** — `((Patient) record).vitals().bloodPressure()` with nested proxying
2. **Inventory management** — `((Product) item).category()` with type hierarchy (Product extends Item)
3. **Employee records** — `((Employee) data).reports[0].name` with ProxiedList
4. **Data conformance** — required property missing throws, optional returns null
5. **Read-write** — `((Account) map).setBalance(100.0)` setter delegation
6. **Type coercion** — numeric values stored as strings, coerced on read
7. **Null handling** — null cast returns null, null-safe chain with `?.`

- [ ] **Step 2: Run tests — verify they pass in both modes**

Run: `mvn test -pl mvel3-core -Dtest=TraitTCKTest`

- [ ] **Step 3: Commit**

---

## Batch 5: ByteBuddy Optional Module

Safe wrap point: abstract class proxying works via optional module.

### Task 10: mvel3-trait-bytebuddy Module

**Files:**
- Create: `mvel3-trait-bytebuddy/pom.xml`
- Create: `mvel3-trait-bytebuddy/src/main/java/org/mvel3/trait/bytebuddy/ByteBuddyProxyFactory.java`
- Modify: `pom.xml` (parent — add module)
- Test: `mvel3-trait-bytebuddy/src/test/java/org/mvel3/trait/bytebuddy/ByteBuddyProxyFactoryTest.java`

**Interfaces:**
- Consumes: AbstractClassProxyFactory, MetaModel, TypeDescriptor, DataAccessor, TraitProxied
- Produces: `ByteBuddyProxyFactory implements AbstractClassProxyFactory`

- [ ] **Step 1: Create module structure and pom.xml**

New Maven module `mvel3-trait-bytebuddy` with dependency on `mvel3-core` and `net.bytebuddy:byte-buddy`. Add module to parent pom.

- [ ] **Step 2: Write failing tests**

```java
package org.mvel3.trait.bytebuddy;

import org.junit.jupiter.api.Test;
import org.mvel3.trait.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ByteBuddyProxyFactoryTest {

    static abstract class Vehicle {
        public abstract String make();
        public abstract int year();
    }

    @Test
    void proxyAbstractClassDelegatesToMap() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Vehicle", Vehicle.class, Map.of(
            "make", new PropertyDescriptor("make", "String", Cardinality.SINGLE, false, false),
            "year", new PropertyDescriptor("year", "int", Cardinality.SINGLE, false, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());
        model.setAbstractClassProxyFactory(new ByteBuddyProxyFactory());

        Map<String, Object> data = Map.of("make", "Toyota", "year", 2024);
        Object proxy = TraitProxy.create(model, "Vehicle", data);

        assertThat(proxy).isInstanceOf(Vehicle.class);
        assertThat(proxy).isInstanceOf(TraitProxied.class);
        assertThat(((Vehicle) proxy).make()).isEqualTo("Toyota");
        assertThat(((Vehicle) proxy).year()).isEqualTo(2024);
    }

    @Test
    void proxyClassCachingPreventsDuplicateGeneration() {
        var factory = new ByteBuddyProxyFactory();
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Vehicle", Vehicle.class, Map.of(), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        var accessor = new MapDataAccessor();
        var td = model.getType("Vehicle");
        Object p1 = factory.create(model, td, accessor, Map.of("make", "A", "year", 1));
        Object p2 = factory.create(model, td, accessor, Map.of("make", "B", "year", 2));

        assertThat(p1.getClass()).isSameAs(p2.getClass());
    }
}
```

- [ ] **Step 3: Implement ByteBuddyProxyFactory**

Use ByteBuddy to generate a subclass of the abstract class. Override abstract methods to delegate to DataAccessor. Implement TraitProxied. Cache generated classes with `ConcurrentHashMap.computeIfAbsent()`. See spec §ByteBuddy Proxy.

- [ ] **Step 4: Run tests — verify they pass**

Run: `mvn test -pl mvel3-trait-bytebuddy`

- [ ] **Step 5: Run full project test suite**

Run: `mvn test`

- [ ] **Step 6: Commit**

---

## References

- [2026-12-17-trait-map-interface-proxy-design.md] — design spec this plan implements
- [Mvel3InterpreterVisitor.java:1189] — visitCastExpression (interpreter cast entry point)
- [Mvel3InterpreterVisitor.java:1335] — visitInlineCastExpression
- [Mvel3InterpreterVisitor.java:1357] — castTo() helper (coercion pattern to reuse)
- [MVELToJavaRewriter.java:1738] — processCastExpr (transpiler cast entry point)
- [EvalContext.java] — interpreter evaluation context (MetaModel propagation target)
- [CompilerParameters.java] — compiler parameters record (MetaModel field addition)
- [MethodInvoker.java:252] — existing SAM proxy pattern (reference for Proxy.newProxyInstance usage)
- [PropertyResolver.java] — existing resolver interface (TraitViewPropertyResolver implements this)
- [GitHub #546] — focal issue
- [GitHub #542] — independent cast fixes (coordinate visitCastExpression edits)
