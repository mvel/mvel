package org.mvel3.trait;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.Mode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TraitTCKTest {

    public interface Patient {
        String name();
        int age();
        Vitals vitals();
    }

    public interface Vitals {
        int heartRate();
        String bloodPressure();
    }

    public interface Product {
        String name();
        String category();
        double price();
    }

    public interface Account {
        String owner();
        double getBalance();
        void setBalance(double balance);
    }

    public interface StrictRecord {
        String id();
    }

    private Object evalTrait(Mode mode, String expr, MetaModel model, Map<String, Object> vars, Class<?>... traitTypes) {
        MVELBuilder<Map<String, Object>, Void, Object> builder = MVEL.<Object>map(MVELBuilder.TypesBuilder.add("data", Object.class))
                .out(Object.class)
                .expression(expr)
                .importing(traitTypes)
                .metaModel(model);

        if (mode == Mode.INTERPRETED) {
            return builder.interpreted().compile().eval(vars);
        }
        return builder.compile(Mode.COMPILED).eval(vars);
    }

    private MetaModel buildMedicalModel() {
        MetaModel model = new MetaModel();
        var adapter = new InterfaceSchemaAdapter();
        model.register(adapter.fromSource(Vitals.class));
        model.register(adapter.fromSource(Patient.class));
        model.registerAccessor(Map.class, new MapDataAccessor());
        return model;
    }

    @ParameterizedTest(name = "medical triage — nested proxy [{0}]")
    @EnumSource(Mode.class)
    void medicalTriageNestedProxy(Mode mode) {
        MetaModel model = buildMedicalModel();

        Map<String, Object> vitals = Map.of("heartRate", 72, "bloodPressure", "120/80");
        Map<String, Object> patient = Map.of("name", "Jane Doe", "age", 42, "vitals", vitals);
        Map<String, Object> vars = new HashMap<>();
        vars.put("data", patient);

        assertThat(evalTrait(mode, "((Patient) data).vitals().bloodPressure()", model, vars,
                Patient.class, Vitals.class))
                .isEqualTo("120/80");
    }

    @ParameterizedTest(name = "medical triage — patient name [{0}]")
    @EnumSource(Mode.class)
    void medicalTriagePatientName(Mode mode) {
        MetaModel model = buildMedicalModel();

        Map<String, Object> vitals = Map.of("heartRate", 72, "bloodPressure", "120/80");
        Map<String, Object> patient = Map.of("name", "Jane Doe", "age", 42, "vitals", vitals);
        Map<String, Object> vars = new HashMap<>();
        vars.put("data", patient);

        assertThat(evalTrait(mode, "((Patient) data).name()", model, vars, Patient.class))
                .isEqualTo("Jane Doe");
    }

    @ParameterizedTest(name = "inventory — product category [{0}]")
    @EnumSource(Mode.class)
    void inventoryProductCategory(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Product.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> vars = new HashMap<>();
        vars.put("data", Map.of("name", "Widget", "category", "Hardware", "price", 29.99));

        assertThat(evalTrait(mode, "((Product) data).category()", model, vars, Product.class))
                .isEqualTo("Hardware");
    }

    @ParameterizedTest(name = "read-write — setter delegation [{0}]")
    @EnumSource(Mode.class)
    void readWriteSetterDelegation(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Account.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> accountMap = new HashMap<>(Map.of("owner", "Alice", "balance", 100.0));
        Map<String, Object> vars = new HashMap<>();
        vars.put("data", accountMap);

        evalTrait(mode, "((Account) data).setBalance(250.0)", model, vars, Account.class);
        assertThat(accountMap.get("balance")).isEqualTo(250.0);
    }

    @ParameterizedTest(name = "null cast returns null [{0}]")
    @EnumSource(Mode.class)
    void nullCastReturnsNull(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Product.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> vars = new HashMap<>();
        vars.put("data", null);

        assertThat(evalTrait(mode, "((Product) data)", model, vars, Product.class))
                .isNull();
    }

    @ParameterizedTest(name = "required property missing throws [{0}]")
    @EnumSource(Mode.class)
    void requiredPropertyMissingThrows(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("StrictRecord", StrictRecord.class, Map.of(
                "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, true, false)
        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> vars = new HashMap<>();
        vars.put("data", Map.of());

        assertThatThrownBy(() -> evalTrait(mode, "((StrictRecord) data).id()", model, vars, StrictRecord.class))
                .satisfiesAnyOf(
                        t -> assertThat(t).isInstanceOf(TraitPropertyException.class).hasMessageContaining("id"),
                        t -> assertThat(t).hasRootCauseInstanceOf(TraitPropertyException.class)
                );
    }

    @ParameterizedTest(name = "type coercion — numeric stored as different type [{0}]")
    @EnumSource(Mode.class)
    void typeCoercionNumeric(Mode mode) {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Product.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> vars = new HashMap<>();
        vars.put("data", Map.of("name", "Widget", "category", "Tools", "price", 42));

        Object result = evalTrait(mode, "((Product) data).price()", model, vars, Product.class);
        assertThat(((Number) result).doubleValue()).isEqualTo(42.0);
    }
}
