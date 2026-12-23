package org.mvel3.graph.jgrapht;

import org.jgrapht.Graph;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.jgrapht.graph.DefaultEdge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.oopath.Finder;
import org.mvel3.oopath.PatternNFA;
import org.mvel3.oopath.PatternStep;
import org.mvel3.trait.MetaModel;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JGraphTGraphPatternTest {

    static class Hospital {
        private final String name;
        Hospital(String name) { this.name = name; }
        public String getName() { return name; }
    }

    static class Department {
        private final String name;
        private final int budget;
        Department(String name, int budget) { this.name = name; this.budget = budget; }
        public String getName() { return name; }
        public int getBudget() { return budget; }
    }

    static class Employee {
        private final String name;
        private final int salary;
        Employee(String name, int salary) { this.name = name; this.salary = salary; }
        public String getName() { return name; }
        public int getSalary() { return salary; }
    }

    static class Manager extends Employee {
        private final String level;
        Manager(String name, int salary, String level) { super(name, salary); this.level = level; }
        public String getLevel() { return level; }
    }

    static class DepartmentsEdge extends DefaultEdge {}
    static class EmployeesEdge extends DefaultEdge {}

    private MetaModel metaModel;
    private JGraphTDataAccessor accessor;
    private Hospital hospital;

    @BeforeEach
    void setUp() {
        metaModel = MetaModel.fromJson(Path.of("src/test/resources/hospital-graph.json"));

        Graph<Object, DefaultEdge> graph = new DefaultDirectedGraph<>(DefaultEdge.class);

        hospital = new Hospital("City General");
        Department surgery = new Department("Surgery", 200000);
        Department research = new Department("Research", 50000);
        Employee alice = new Employee("Alice", 80000);
        Manager bob = new Manager("Bob", 90000, "VP");
        Employee carol = new Employee("Carol", 70000);
        Employee dave = new Employee("Dave", 60000);

        graph.addVertex(hospital);
        graph.addVertex(surgery);
        graph.addVertex(research);
        graph.addVertex(alice);
        graph.addVertex(bob);
        graph.addVertex(carol);
        graph.addVertex(dave);

        graph.addEdge(hospital, surgery, new DepartmentsEdge());
        graph.addEdge(hospital, research, new DepartmentsEdge());
        graph.addEdge(surgery, alice, new EmployeesEdge());
        graph.addEdge(surgery, bob, new EmployeesEdge());
        graph.addEdge(surgery, carol, new EmployeesEdge());
        graph.addEdge(research, dave, new EmployeesEdge());

        accessor = new JGraphTDataAccessor(graph);
        metaModel.registerAccessor(Object.class, accessor);
    }

    @Test
    void wildcardFindsAllEmployees() {
        PatternNFA nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Employee")
        ), metaModel, accessor);

        Finder<Object> finder = new Finder<>(hospital, nfa, Object.class, metaModel);
        List<Object> employees = finder.toList();

        List<String> names = employees.stream()
                .filter(e -> e instanceof Employee)
                .map(e -> ((Employee) e).getName())
                .toList();
        assertThat(names).contains("Alice", "Bob", "Carol", "Dave");
    }

    @Test
    void getTypeNameReturnsSimpleClassName() {
        assertThat(accessor.getTypeName(hospital)).isEqualTo("Hospital");
        assertThat(accessor.getTypeName(new Department("X", 0))).isEqualTo("Department");
    }

    @Test
    void edgeTraversalViaTypedEdgeClasses() {
        Object departments = accessor.get(hospital, "DepartmentsEdge");
        assertThat(departments).isInstanceOf(List.class);
        @SuppressWarnings("unchecked")
        List<Object> depts = (List<Object>) departments;
        assertThat(depts).hasSize(2);
    }

    @Test
    void finderLimitWorks() {
        PatternNFA nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Employee")
        ), metaModel, accessor);

        Finder<Object> finder = new Finder<>(hospital, nfa, Object.class, metaModel);
        assertThat(finder.limit(2).toList()).hasSize(2);
    }
}
