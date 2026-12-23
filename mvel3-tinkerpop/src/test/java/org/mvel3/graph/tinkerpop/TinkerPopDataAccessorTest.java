package org.mvel3.graph.tinkerpop;

import org.apache.tinkerpop.gremlin.structure.Graph;
import org.apache.tinkerpop.gremlin.structure.Vertex;
import org.apache.tinkerpop.gremlin.tinkergraph.structure.TinkerGraph;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TinkerPopDataAccessorTest {

    private TinkerPopDataAccessor accessor;
    private Vertex hospital;
    private Vertex surgery;
    private Vertex alice;

    @BeforeEach
    void setUp() {
        accessor = new TinkerPopDataAccessor();

        Graph graph = TinkerGraph.open();
        hospital = graph.addVertex("Hospital");
        hospital.property("name", "City General");

        surgery = graph.addVertex("Department");
        surgery.property("name", "Surgery");
        surgery.property("budget", 200000);

        alice = graph.addVertex("Employee");
        alice.property("name", "Alice");
        alice.property("salary", 80000);

        hospital.addEdge("departments", surgery);
        surgery.addEdge("employees", alice);
    }

    @Test
    void getTypeNameReturnsVertexLabel() {
        assertThat(accessor.getTypeName(hospital)).isEqualTo("Hospital");
        assertThat(accessor.getTypeName(surgery)).isEqualTo("Department");
        assertThat(accessor.getTypeName(alice)).isEqualTo("Employee");
    }

    @Test
    void getScalarPropertyReturnsValue() {
        assertThat(accessor.get(hospital, "name")).isEqualTo("City General");
        assertThat(accessor.get(surgery, "budget")).isEqualTo(200000);
    }

    @Test
    void getEdgeReturnsAdjacentVerticesAsList() {
        Object result = accessor.get(hospital, "departments");
        assertThat(result).isInstanceOf(List.class);
        @SuppressWarnings("unchecked")
        List<Vertex> departments = (List<Vertex>) result;
        assertThat(departments).hasSize(1);
        assertThat(departments.get(0).property("name").value()).isEqualTo("Surgery");
    }

    @Test
    void getMissingPropertyReturnsNull() {
        assertThat(accessor.get(hospital, "nonexistent")).isNull();
    }

    @Test
    void hasReturnsTrueForScalarAndEdge() {
        assertThat(accessor.has(hospital, "name")).isTrue();
        assertThat(accessor.has(hospital, "departments")).isTrue();
        assertThat(accessor.has(hospital, "nonexistent")).isFalse();
    }

    @Test
    void propertyNamesIncludesScalarsAndEdges() {
        Set<String> names = accessor.propertyNames(hospital);
        assertThat(names).contains("name", "departments");
    }

    @Test
    void setUpdatesVertexProperty() {
        accessor.set(alice, "salary", 90000);
        assertThat(alice.property("salary").value()).isEqualTo(90000);
    }
}
