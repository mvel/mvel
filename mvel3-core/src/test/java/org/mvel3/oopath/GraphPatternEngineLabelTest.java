package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.DataAccessor;
import org.mvel3.trait.MetaModel;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GraphPatternEngineLabelTest {

    private MetaModel buildSchema() {
        MetaModel mm = new MetaModel();
        mm.register(new TypeDescriptor("Hospital", null, Map.of(
                "departments", new PropertyDescriptor("departments", "Department", Cardinality.LIST, false, false)
        ), List.of()));
        mm.register(new TypeDescriptor("Department", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
                "budget", new PropertyDescriptor("budget", "Integer", Cardinality.SINGLE, false, false),
                "teams", new PropertyDescriptor("teams", "Team", Cardinality.LIST, false, false)
        ), List.of()));
        mm.register(new TypeDescriptor("Team", null, Map.of(
                "members", new PropertyDescriptor("members", "Doctor", Cardinality.LIST, false, false)
        ), List.of()));
        mm.register(new TypeDescriptor("Doctor", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
                "salary", new PropertyDescriptor("salary", "Integer", Cardinality.SINGLE, false, false)
        ), List.of()));
        mm.registerAccessor(Map.class, new MapGraphDataAccessor());
        return mm;
    }

    private Map<String, Object> sampleGraph() {
        Map<String, Object> drSmith = Map.of("__type", "Doctor", "name", "Dr. Smith", "salary", 150000);
        Map<String, Object> drJones = Map.of("__type", "Doctor", "name", "Dr. Jones", "salary", 120000);
        Map<String, Object> drWilson = Map.of("__type", "Doctor", "name", "Dr. Wilson", "salary", 180000);

        Map<String, Object> alpha = Map.of("__type", "Team", "members", List.of(drSmith, drJones));
        Map<String, Object> beta = Map.of("__type", "Team", "members", List.of(drWilson));

        Map<String, Object> cardiology = Map.of("__type", "Department", "name", "Cardiology",
                "budget", 500000, "teams", List.of(alpha));
        Map<String, Object> neurology = Map.of("__type", "Department", "name", "Neurology",
                "budget", 300000, "teams", List.of(beta));

        return Map.of("__type", "Hospital", "departments", List.of(cardiology, neurology));
    }

    @Test
    void findAllDoctorsByLabel() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);
        var engine = new GraphPatternEngine<>(nfa, Object.class, mm);
        List<Object> results = new ArrayList<>();
        engine.match(sampleGraph()).forEachRemaining(results::add);

        assertThat(results).hasSize(3);
        assertThat(results.stream().map(o -> (String) ((Map<?, ?>) o).get("name")).toList())
                .containsExactly("Dr. Smith", "Dr. Jones", "Dr. Wilson");
    }

    @Test
    void typeStepMatchesByLabel() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.type("Department").star(),
                PatternStep.select("Doctor")
        ), mm, accessor);
        var engine = new GraphPatternEngine<>(nfa, Object.class, mm);
        List<Object> results = new ArrayList<>();
        engine.match(sampleGraph()).forEachRemaining(results::add);

        assertThat(results).hasSize(3);
    }

    @Test
    void predicateOnLabelBasedNode() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor").where(o -> {
                    Object salary = accessor.get(o, "salary");
                    return salary instanceof Integer i && i > 140000;
                })
        ), mm, accessor);
        var engine = new GraphPatternEngine<>(nfa, Object.class, mm);
        List<Object> results = new ArrayList<>();
        engine.match(sampleGraph()).forEachRemaining(results::add);

        assertThat(results).hasSize(2);
        assertThat(results.stream().map(o -> (String) ((Map<?, ?>) o).get("name")).toList())
                .containsExactly("Dr. Smith", "Dr. Wilson");
    }

    @Test
    void subtypeMatchingByLabel() {
        MetaModel mm = buildSchema();
        mm.register(new TypeDescriptor("Surgeon", null, Map.of(
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false),
                "salary", new PropertyDescriptor("salary", "Integer", Cardinality.SINGLE, false, false)
        ), List.of("Doctor")));

        Map<String, Object> surgeon = Map.of("__type", "Surgeon", "name", "Dr. Patel", "salary", 200000);
        Map<String, Object> team = Map.of("__type", "Team", "members", List.of(surgeon));
        Map<String, Object> dept = Map.of("__type", "Department", "name", "Surgery",
                "budget", 800000, "teams", List.of(team));
        Map<String, Object> hospital = Map.of("__type", "Hospital", "departments", List.of(dept));

        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);
        var engine = new GraphPatternEngine<>(nfa, Object.class, mm);
        List<Object> results = new ArrayList<>();
        engine.match(hospital).forEachRemaining(results::add);

        assertThat(results).hasSize(1);
        assertThat(results.stream().map(o -> (String) ((Map<?, ?>) o).get("name")).toList())
                .containsExactly("Dr. Patel");
    }

    @Test
    void missingEdgeLabelSilentlyNoMatch() {
        MetaModel mm = buildSchema();
        Map<String, Object> orphanDept = Map.of("__type", "Department", "name", "Empty");
        Map<String, Object> hospital = Map.of("__type", "Hospital", "departments", List.of(orphanDept));

        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);
        var engine = new GraphPatternEngine<>(nfa, Object.class, mm);
        List<Object> results = new ArrayList<>();
        engine.match(hospital).forEachRemaining(results::add);

        assertThat(results).isEmpty();
    }
}
