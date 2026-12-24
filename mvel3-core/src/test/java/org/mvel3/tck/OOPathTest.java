/*
 * Copyright 2025 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.mvel3.tck;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mvel3.test.res.Address;
import org.mvel3.test.res.Person;
import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.interpreter.InterpreterException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OOPathTest {

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expression).eval(vars);
    }

    private Map<String, Object> personWithAddresses() {
        Person person = new Person("Alice");
        Address london = new Address();
        london.setCity("London");
        london.setZipCode("SW1A 1AA");
        london.setActive(true);
        Address paris = new Address();
        paris.setCity("Paris");
        paris.setZipCode("75001");
        paris.setActive(false);
        person.setAddresses(List.of(london, paris));
        return Map.of("person", person);
    }

    @Test
    void singleLevelTraversalWithoutPredicate() {
        List<String> cities = eval("person./addresses/city", personWithAddresses());
        assertThat(cities).containsExactly("London", "Paris");
    }

    @Test
    void singleLevelWithPredicate() {
        List<String> zips = eval("person./addresses[city == \"London\"]/zipCode", personWithAddresses());
        assertThat(zips).containsExactly("SW1A 1AA");
    }

    @Test
    void predicateWithCompoundCondition() {
        List<String> cities = eval("person./addresses[city == \"London\" && active]/city", personWithAddresses());
        assertThat(cities).containsExactly("London");
    }

    @Test
    void predicateFiltersAllOut() {
        List<String> cities = eval("person./addresses[city == \"Berlin\"]/city", personWithAddresses());
        assertThat(cities).isEmpty();
    }

    @Test
    void nullRootReturnsEmptyList() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("person", null);
        List<?> result = eval("person./addresses/city", vars);
        assertThat(result).isEmpty();
    }

    @Test
    void nullMidPathSingleValueReturnsNull() {
        Person              person = new Person("Bob");
        Map<String, Object> vars   = Map.of("person", person);
        Object              result = eval("person./address/city", vars);
        assertThat(result).isNull();
    }

    @Test
    void scalarPathReturnsSingleValue() {
        Person  person = new Person("Alice");
        Address addr   = new Address();
        addr.setCity("London");
        person.setAddress(addr);
        Map<String, Object> vars = Map.of("person", person);
        String              city = eval("person./address/city", vars);
        assertThat(city).isEqualTo("London");
    }

    @Test
    void multiSegmentScalarChain() {
        Person              bob        = new Person("Bob");
        Person              alice      = new Person("Alice", bob);
        Map<String, Object> vars       = Map.of("person", alice);
        String              parentName = eval("person./parent/name", vars);
        assertThat(parentName).isEqualTo("Bob");
    }

    @Test
    void predicateOnlySegmentFiltersRoot() {
        Person alice = new Person("Alice");
        alice.setAge(30);
        Person bob = new Person("Bob");
        bob.setAge(17);
        Map<String, Object> vars  = Map.of("people", List.of(alice, bob));
        List<String>        names = eval("people./[age > 25]/name", vars);
        assertThat(names).containsExactly("Alice");
    }

    @Test
    void multiLevelCollectionThenScalar() {
        Person  person = new Person("Alice");
        Address london = new Address();
        london.setCity("London");
        london.setZipCode("SW1A 1AA");
        Address paris = new Address();
        paris.setCity("Paris");
        paris.setZipCode("75001");
        person.setAddresses(List.of(london, paris));
        Map<String, Object> vars = Map.of("person", person);
        List<String>        zips = eval("person./addresses/zipCode", vars);
        assertThat(zips).containsExactly("SW1A 1AA", "75001");
    }

    @Test
    void predicateOnlyOnSingleObjectReturnsScalar() {
        Person alice = new Person("Alice");
        alice.setAge(30);
        Map<String, Object> vars = Map.of("person", alice);
        String              name = eval("person./[age > 25]/name", vars);
        assertThat(name).isEqualTo("Alice");
    }

    @Test
    void predicateOnlyOnSingleObjectFiltersOut() {
        Person alice = new Person("Alice");
        alice.setAge(17);
        Map<String, Object> vars   = Map.of("person", alice);
        Object              result = eval("person./[age > 25]/name", vars);
        assertThat(result).isNull();
    }

    // --- Expression roots ---

    @Test
    void methodCallAsRoot() {
        List<String> cities = eval("department.getManager()./addresses/city", department());
        assertThat(cities).containsExactly("London", "Paris");
    }

    @Test
    void methodCallWithArgumentAsRoot() {
        String city = eval("department.findEmployee(\"Carol\")./address/city", department());
        assertThat(city).isEqualTo("Madrid");
    }

    @Test
    void memberAccessAsRoot() {
        List<String> cities = eval("department.manager./addresses[active]/city", department());
        assertThat(cities).containsExactly("London");
    }

    @Test
    void indexedElementAsRoot() {
        Map<String, Object> vars = Map.of("departments", List.of(department().get("department")));
        String              name = eval("departments[0]./manager/name", vars);
        assertThat(name).isEqualTo("Alice");
    }

    // --- Arrays and sets ---

    @Test
    void arrayPropertyIsTraversedInOrder() {
        List<String> names = eval("department./employees/name", department());
        assertThat(names).containsExactly("Bob", "Carol");
    }

    @Test
    void arrayPropertyWithPredicate() {
        List<String> names = eval("department./employees[age >= 40]/name", department());
        assertThat(names).containsExactly("Carol");
    }

    @Test
    void nullArrayElementsAreSkipped() {
        Department engineering = new Department(new Person("Alice"), new Person("Bob"), null, new Person("Carol"));
        List<String> names = eval("department./employees/name", Map.of("department", engineering));
        assertThat(names).containsExactly("Bob", "Carol");
    }

    @Test
    void primitiveArrayFieldYieldsItsBoxedElements() {
        Person alice = new Person("Alice");
        alice.publicIntArray = new int[]{3, 7, 12};
        List<Integer> values = eval("person./publicIntArray", Map.of("person", alice));
        assertThat(values).containsExactly(3, 7, 12);
    }

    @Test
    void nullArrayPropertyReturnsNull() {
        // Person.getRoads() returns null, so no collection is seen and the path counts as scalar
        Object roads = eval("person./roads", Map.of("person", new Person("Alice")));
        assertThat(roads).isNull();
    }

    @Test
    void setPropertyWithPredicate() {
        List<String> names = eval("department./onCall[age < 40]/name", department());
        assertThat(names).containsExactly("Bob");
    }

    @Test
    void setPropertyIsCollectedIntoAList() {
        Object names = eval("department./onCall/name", department());
        assertThat(names).isInstanceOf(List.class);
        assertThat((List<?>) names).isEqualTo(List.of("Bob", "Carol"));
    }

    // --- OOPath inside a larger expression ---

    @Test
    void scalarPathInStringConcatenation() {
        String label = eval("department./manager/name + \" (manager)\"", department());
        assertThat(label).isEqualTo("Alice (manager)");
    }

    @Test
    void scalarPathInArithmetic() {
        // '/' separates path segments, but a following number makes it a division
        int halfAge = eval("department./manager/age / 2", department());
        assertThat(halfAge).isEqualTo(25);
    }

    @Test
    void methodCallOnScalarPathResult() {
        int length = eval("department./manager/name.length()", department());
        assertThat(length).isEqualTo(5);
    }

    @Test
    void methodCallOnCollectionPathAppliesToTheList() {
        int     count     = eval("department./employees/name.size()", department());
        boolean hasLondon = eval("department./manager/addresses/city.contains(\"London\")", department());
        assertThat(count).isEqualTo(2);
        assertThat(hasLondon).isTrue();
    }

    // --- Empty collections ---

    @Test
    void emptyCollectionReturnsEmptyList() {
        List<String> cities = eval("person./addresses/city", Map.of("person", new Person("Alice")));
        assertThat(cities).isEmpty();
    }

    @Test
    void emptyCollectionWithPredicateReturnsEmptyList() {
        List<String> zips = eval("person./addresses[city == \"London\"]/zipCode", Map.of("person", new Person("Alice")));
        assertThat(zips).isEmpty();
    }

    @Test
    void emptyArrayReturnsEmptyList() {
        Department empty = new Department(new Person("Alice"));
        List<String> names = eval("department./employees/name", Map.of("department", empty));
        assertThat(names).isEmpty();
    }

    // --- Errors ---

    @Test
    @Disabled("Fails on all JDKs: root cause is 'Property not found' instead of the getter's exception (mvel/mvel#721)")
    void failingGetterInPredicateReportsTheSegmentPosition() {
        Map<String, Object> vars = Map.of("accounts", List.of(new LockedAccount()));
        assertThatThrownBy(() -> eval("1 +\n  accounts./[owner == \"Alice\"]", vars))
                .isInstanceOfSatisfying(InterpreterException.class, e -> {
                    assertThat(e).hasMessageContaining("Failed to read property 'balance'");
                    assertThat(e).hasRootCauseMessage("account is locked");
                    assertThat(e.getLine()).isEqualTo(2);
                    assertThat(e.getColumn()).isEqualTo(12);
                });
    }

    /** Alice (50) manages Bob (30) and Carol (45), who are both on call. */
    private Map<String, Object> department() {
        Person alice = (Person) personWithAddresses().get("person");
        alice.setAge(50);
        Person bob = new Person("Bob");
        bob.setAge(30);
        Person carol = new Person("Carol");
        carol.setAge(45);
        Address madrid = new Address();
        madrid.setCity("Madrid");
        carol.setAddress(madrid);
        return Map.of("department", new Department(alice, bob, carol));
    }

    public static class Department {
        private final Person   manager;
        private final Person[] employees;

        public Department(Person manager, Person... employees) {
            this.manager = manager;
            this.employees = employees;
        }

        public Person getManager() {
            return manager;
        }

        public Person[] getEmployees() {
            return employees;
        }

        public Set<Person> getOnCall() {
            return new LinkedHashSet<>(Arrays.asList(employees));
        }

        public Person findEmployee(String name) {
            return Arrays.stream(employees).filter(e -> e.getName().equals(name)).findFirst().orElse(null);
        }
    }

    public static class LockedAccount {
        public String getOwner() {
            return "Alice";
        }

        public int getBalance() {
            throw new IllegalStateException("account is locked");
        }
    }
}
