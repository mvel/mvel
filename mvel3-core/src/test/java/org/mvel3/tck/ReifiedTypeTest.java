package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.units.ReifiableArrayList;
import org.mvel3.units.ReifiableHashMap;
import org.mvel3.units.ReifiableHashSet;
import org.mvel3.units.ReifiedType;
import org.mvel3.units.BaseTuple.Tuple2;
import org.mvel3.units.BaseTuple.Tuple3;
import org.mvel3.units.TupleTypeRegistry;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end: MVEL expression → Reifiable result → TupleTypeRegistry.reify() → ReifiedType.
 * Verifies the full bridge from runtime values to structured type introspection.
 */
class ReifiedTypeTest {

    private final TupleTypeRegistry registry = new TupleTypeRegistry();
    private final ClassLoader       cl       = getClass().getClassLoader();

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression) {
        return (T) new InterpretedEvaluator<>(expression,
                Set.of("org.mvel3.units.BaseTuple.Tuple2", "org.mvel3.units.BaseTuple.Tuple3")).eval(Map.of());
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expression,
                Set.of("org.mvel3.units.BaseTuple.Tuple2", "org.mvel3.units.BaseTuple.Tuple3")).eval(vars);
    }

    // --- Employee records: tuple reification ---

    @Test
    void employeeRecordTupleReifiesNameAndAge() {
        Tuple2<?, ?> employee = eval("(\"Alice\", 30)");
        ReifiedType  type     = registry.reify(employee.signatureKey(), cl);

        assertThat(type.isTuple()).isTrue();
        assertThat(type.arity()).isEqualTo(2);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
    }

    @Test
    void employeeRecordTuple3ReifiesNameAgeDepartment() {
        Tuple3<?, ?, ?> employee = eval("(\"Bob\", 42, \"Engineering\")");
        ReifiedType     type     = registry.reify(employee.signatureKey(), cl);

        assertThat(type.isTuple()).isTrue();
        assertThat(type.arity()).isEqualTo(3);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
        assertThat(type.typeArg(2).rawType()).isEqualTo(String.class);
    }

    @Test
    void employeeRecordFromVariablesReifiesSameType() {
        Tuple2<?, ?> fromLiteral = eval("(\"Alice\", 30)");
        Tuple2<?, ?> fromVars = eval("(name, age)", Map.of("name", "Bob", "age", 25));

        ReifiedType t1 = registry.reify(fromLiteral.signatureKey(), cl);
        ReifiedType t2 = registry.reify(fromVars.signatureKey(), cl);
        assertThat(t1).isSameAs(t2);
    }

    // --- Inventory tracking: collection reification ---

    @Test
    void inventoryListReifiesElementType() {
        ReifiableArrayList<String> inventory =
                ReifiableArrayList.of("List<String>", List.of("widget", "gadget", "sprocket"));
        ReifiedType type = registry.reify(inventory.signatureKey(), cl);

        assertThat(type.isTuple()).isFalse();
        assertThat(type.rawType()).isEqualTo(List.class);
        assertThat(type.arity()).isEqualTo(1);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
    }

    @Test
    void priceMapReifiesKeyAndValueTypes() {
        ReifiableHashMap<String, Integer> prices =
                ReifiableHashMap.of("Map<String, Integer>", Map.of("widget", 10, "gadget", 25));
        ReifiedType type = registry.reify(prices.signatureKey(), cl);

        assertThat(type.rawType()).isEqualTo(Map.class);
        assertThat(type.arity()).isEqualTo(2);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
        assertThat(type.typeArg(1).rawType()).isEqualTo(Integer.class);
    }

    // --- Nested generics: catalogue with categories ---

    @Test
    void catalogueWithCategoriesReifiesNestedStructure() {
        ReifiedType type = registry.reify("Map<String, List<Integer>>", cl);

        assertThat(type.rawType()).isEqualTo(Map.class);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);

        ReifiedType valueType = type.typeArg(1);
        assertThat(valueType.rawType()).isEqualTo(List.class);
        assertThat(valueType.typeArg(0).rawType()).isEqualTo(Integer.class);
    }

    // --- Caching: same signature key → same ReifiedType instance ---

    @Test
    void cachingAcrossMultipleEmployeeRecords() {
        Tuple2<?, ?> alice = eval("(\"Alice\", 30)");
        Tuple2<?, ?> bob = eval("(\"Bob\", 42)");

        ReifiedType t1 = registry.reify(alice.signatureKey(), cl);
        ReifiedType t2 = registry.reify(bob.signatureKey(), cl);
        assertThat(t1).isSameAs(t2);
    }

    @Test
    void setReifiesElementType() {
        ReifiableHashSet<String> tags =
                ReifiableHashSet.of("Set<String>", Set.of("urgent", "review"));
        ReifiedType type = registry.reify(tags.signatureKey(), cl);

        assertThat(type.rawType()).isEqualTo(Set.class);
        assertThat(type.arity()).isEqualTo(1);
        assertThat(type.typeArg(0).rawType()).isEqualTo(String.class);
    }
}
