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

class FinderLabelTest {

    private MetaModel buildSchema() {
        MetaModel mm = new MetaModel();
        mm.register(new TypeDescriptor("Hospital", null, Map.of(
                "departments", new PropertyDescriptor("departments", "Department", Cardinality.LIST, false, false)
        ), List.of()));
        mm.register(new TypeDescriptor("Department", null, Map.of(
                "teams", new PropertyDescriptor("teams", "Team", Cardinality.LIST, false, false),
                "name", new PropertyDescriptor("name", "String", Cardinality.SINGLE, false, false)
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
        Map<String, Object> d1 = Map.of("__type", "Doctor", "name", "Dr. A", "salary", 100000);
        Map<String, Object> d2 = Map.of("__type", "Doctor", "name", "Dr. B", "salary", 200000);
        Map<String, Object> d3 = Map.of("__type", "Doctor", "name", "Dr. C", "salary", 150000);

        Map<String, Object> t1 = Map.of("__type", "Team", "members", List.of(d1, d2));
        Map<String, Object> t2 = Map.of("__type", "Team", "members", List.of(d3));

        Map<String, Object> dept = Map.of("__type", "Department", "name", "Oncology",
                "teams", List.of(t1, t2));
        return Map.of("__type", "Hospital", "departments", List.of(dept));
    }

    @Test
    void finderToListWithLabelBasedPattern() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);

        Finder<Object> finder = new Finder<>(sampleGraph(), nfa, Object.class, mm);
        List<Object> results = finder.toList();

        assertThat(results).hasSize(3);
    }

    @Test
    void finderFirstWithLabelBasedPattern() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);

        Finder<Object> finder = new Finder<>(sampleGraph(), nfa, Object.class, mm);
        Object first = finder.first();

        assertThat(first).isNotNull();
        assertThat(((Map<?, ?>) first).get("name")).isEqualTo("Dr. A");
    }

    @Test
    void finderLimitWithLabelBasedPattern() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);

        Finder<Object> finder = new Finder<>(sampleGraph(), nfa, Object.class, mm);
        List<Object> results = finder.limit(2).toList();

        assertThat(results).hasSize(2);
    }

    @Test
    void finderCountWithLabelBasedPattern() {
        MetaModel mm = buildSchema();
        DataAccessor accessor = mm.findAccessor(Map.of());
        var nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Doctor")
        ), mm, accessor);

        Finder<Object> finder = new Finder<>(sampleGraph(), nfa, Object.class, mm);
        assertThat(finder.count()).isEqualTo(3);
    }
}
