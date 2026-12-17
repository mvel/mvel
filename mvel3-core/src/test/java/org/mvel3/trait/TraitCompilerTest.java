package org.mvel3.trait;

import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.Mode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TraitCompilerTest {

    public interface Employee {
        String name();

        int age();

        boolean isActive();
    }

    public interface Department {
        String name();
    }

    public interface EmployeeWithDept {
        String name();

        Department department();
    }

    @Test
    void castMapToInterfaceInCompiled() {
        MetaModel model = new MetaModel();
        model.register(new InterfaceSchemaAdapter().fromSource(Employee.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> context = new HashMap<>();
        context.put("data", Map.of("name", "Alice", "age", 30, "active", true));

        Object result = MVEL.<Object>map(MVELBuilder.TypesBuilder.add("data", Object.class))
                            .out(Object.class)
                            .expression("((Employee) data).name()")
                            .importing(Employee.class)
                            .metaModel(model)
                            .compile(Mode.COMPILED)
                            .eval(context);

        assertThat(result).isEqualTo("Alice");
    }

    @Test
    void nestedMapProxyInCompiled() {
        MetaModel model   = new MetaModel();
        var       adapter = new InterfaceSchemaAdapter();
        model.register(adapter.fromSource(Department.class));
        model.register(adapter.fromSource(EmployeeWithDept.class));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> dept    = Map.of("name", "Engineering");
        Map<String, Object> emp     = Map.of("name", "Alice", "department", dept);
        Map<String, Object> context = new HashMap<>();
        context.put("data", emp);

        Object result = MVEL.<Object>map(MVELBuilder.TypesBuilder.add("data", Object.class))
                            .out(Object.class)
                            .expression("((EmployeeWithDept) data).department().name()")
                            .importing(EmployeeWithDept.class, Department.class)
                            .metaModel(model)
                            .compile(Mode.COMPILED)
                            .eval(context);

        assertThat(result).isEqualTo("Engineering");
    }

    @Test
    void requiredPropertyMissingThrowsInCompiled() {
        MetaModel model = new MetaModel();
        model.register(new TypeDescriptor("Strict", Strict.class, Map.of(
                "id", new PropertyDescriptor("id", "String", Cardinality.SINGLE, true, false)
                                                                        ), List.of()));
        model.registerAccessor(Map.class, new MapDataAccessor());

        Map<String, Object> context = new HashMap<>();
        context.put("data", Map.of());

        assertThatThrownBy(() -> MVEL.<Object>map(MVELBuilder.TypesBuilder.add("data", Object.class))
                                     .out(Object.class)
                                     .expression("((Strict) data).id()")
                                     .importing(Strict.class)
                                     .metaModel(model)
                                     .compile(Mode.COMPILED)
                                     .eval(context))
                .isInstanceOf(TraitPropertyException.class);
    }

    public interface Strict {
        String id();
    }
}
