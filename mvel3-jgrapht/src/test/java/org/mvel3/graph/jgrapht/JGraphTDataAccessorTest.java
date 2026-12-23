package org.mvel3.graph.jgrapht;

import org.jgrapht.Graph;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.jgrapht.graph.DefaultEdge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JGraphTDataAccessorTest {

    static class Department {
        private String name;
        private int budget;

        Department(String name, int budget) {
            this.name = name;
            this.budget = budget;
        }

        public String getName() { return name; }
        public int getBudget() { return budget; }
        public void setBudget(int budget) { this.budget = budget; }
    }

    static class Employee {
        private String name;
        private int salary;

        Employee(String name, int salary) {
            this.name = name;
            this.salary = salary;
        }

        public String getName() { return name; }
        public int getSalary() { return salary; }
    }

    static class EmployeesEdge extends DefaultEdge {}

    private JGraphTDataAccessor accessor;
    private Department surgery;
    private Employee alice;
    private Employee bob;

    @BeforeEach
    void setUp() {
        Graph<Object, DefaultEdge> graph = new DefaultDirectedGraph<>(DefaultEdge.class);

        surgery = new Department("Surgery", 200000);
        alice = new Employee("Alice", 80000);
        bob = new Employee("Bob", 60000);

        graph.addVertex(surgery);
        graph.addVertex(alice);
        graph.addVertex(bob);
        graph.addEdge(surgery, alice, new EmployeesEdge());
        graph.addEdge(surgery, bob, new EmployeesEdge());

        accessor = new JGraphTDataAccessor(graph);
    }

    @Test
    void getTypeNameReturnsSimpleClassName() {
        assertThat(accessor.getTypeName(surgery)).isEqualTo("Department");
        assertThat(accessor.getTypeName(alice)).isEqualTo("Employee");
    }

    @Test
    void getScalarPropertyReturnsValue() {
        assertThat(accessor.get(surgery, "name")).isEqualTo("Surgery");
        assertThat(accessor.get(surgery, "budget")).isEqualTo(200000);
    }

    @Test
    void getEdgeReturnsAdjacentVerticesAsList() {
        Object result = accessor.get(surgery, "EmployeesEdge");
        assertThat(result).isInstanceOf(List.class);
        @SuppressWarnings("unchecked")
        List<Object> employees = (List<Object>) result;
        assertThat(employees).hasSize(2).contains(alice, bob);
    }

    @Test
    void getMissingPropertyReturnsNull() {
        assertThat(accessor.get(surgery, "nonexistent")).isNull();
    }

    @Test
    void hasReturnsTrueForPropertyAndEdge() {
        assertThat(accessor.has(surgery, "name")).isTrue();
        assertThat(accessor.has(surgery, "EmployeesEdge")).isTrue();
        assertThat(accessor.has(surgery, "nonexistent")).isFalse();
    }

    @Test
    void propertyNamesIncludesGettersAndEdges() {
        Set<String> names = accessor.propertyNames(surgery);
        assertThat(names).contains("name", "budget", "EmployeesEdge");
    }

    @Test
    void setUpdatesProperty() {
        accessor.set(surgery, "budget", 300000);
        assertThat(surgery.getBudget()).isEqualTo(300000);
    }
}
