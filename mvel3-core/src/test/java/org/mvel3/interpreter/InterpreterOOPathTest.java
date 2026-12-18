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
}
