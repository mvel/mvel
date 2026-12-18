package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import org.mvel3.Address;
import org.mvel3.Person;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InterpreterOOPathTest {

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
}
