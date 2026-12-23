package org.mvel3.graph.tinkerpop;

import org.apache.tinkerpop.gremlin.structure.Graph;
import org.apache.tinkerpop.gremlin.structure.Vertex;
import org.apache.tinkerpop.gremlin.tinkergraph.structure.TinkerGraph;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.oopath.Finder;
import org.mvel3.oopath.PatternNFA;
import org.mvel3.oopath.PatternStep;
import org.mvel3.trait.MetaModel;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TinkerPopGraphPatternTest {

    private MetaModel metaModel;
    private TinkerPopDataAccessor accessor;
    private Vertex hospital;

    @BeforeEach
    void setUp() {
        metaModel = MetaModel.fromJson(Path.of("src/test/resources/hospital-graph.json"));
        accessor = new TinkerPopDataAccessor();
        metaModel.registerAccessor(Vertex.class, accessor);

        Graph graph = TinkerGraph.open();

        hospital = graph.addVertex("Hospital");
        hospital.property("name", "City General");

        Vertex surgery = graph.addVertex("Department");
        surgery.property("name", "Surgery");
        surgery.property("budget", 200000);

        Vertex research = graph.addVertex("Department");
        research.property("name", "Research");
        research.property("budget", 50000);

        Vertex cardiacTeam = graph.addVertex("Team");
        cardiacTeam.property("name", "CardiacTeam");

        Vertex alice = graph.addVertex("Employee");
        alice.property("name", "Alice");
        alice.property("salary", 80000);

        Vertex bob = graph.addVertex("Manager");
        bob.property("name", "Bob");
        bob.property("salary", 90000);
        bob.property("level", "VP");

        Vertex carol = graph.addVertex("Employee");
        carol.property("name", "Carol");
        carol.property("salary", 70000);

        Vertex dave = graph.addVertex("Employee");
        dave.property("name", "Dave");
        dave.property("salary", 60000);

        hospital.addEdge("departments", surgery);
        hospital.addEdge("departments", research);
        surgery.addEdge("teams", cardiacTeam);
        cardiacTeam.addEdge("members", alice);
        cardiacTeam.addEdge("members", bob);
        surgery.addEdge("employees", carol);
        research.addEdge("employees", dave);
    }

    @Test
    void wildcardFindsAllEmployeesAnywhere() {
        PatternNFA nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Employee")
        ), metaModel, accessor);

        Finder<Vertex> finder = new Finder<>(hospital, nfa, Vertex.class, metaModel);
        List<Vertex> employees = finder.toList();

        List<String> names = employees.stream()
                .map(v -> (String) v.property("name").value())
                .toList();
        assertThat(names).contains("Alice", "Bob", "Carol", "Dave");
    }

    @Test
    void typeStepFiltersByLabel() {
        PatternNFA nfa = PatternNFA.compile(List.of(
                PatternStep.type("Department").star(),
                PatternStep.select("Employee")
        ), metaModel, accessor);

        Finder<Vertex> finder = new Finder<>(hospital, nfa, Vertex.class, metaModel);
        List<Vertex> employees = finder.toList();

        List<String> names = employees.stream()
                .map(v -> (String) v.property("name").value())
                .toList();
        assertThat(names).isNotEmpty();
    }

    @Test
    void subtypeMatchingManagerIsEmployee() {
        assertThat(metaModel.isSubtype("Manager", "Employee")).isTrue();
    }

    @Test
    void finderLimitShortCircuits() {
        PatternNFA nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Employee")
        ), metaModel, accessor);

        Finder<Vertex> finder = new Finder<>(hospital, nfa, Vertex.class, metaModel);
        List<Vertex> limited = finder.limit(2).toList();
        assertThat(limited).hasSize(2);
    }

    @Test
    void finderCountWithoutMaterialization() {
        PatternNFA nfa = PatternNFA.compile(List.of(
                PatternStep.wildcard().star(),
                PatternStep.select("Employee")
        ), metaModel, accessor);

        Finder<Vertex> finder = new Finder<>(hospital, nfa, Vertex.class, metaModel);
        assertThat(finder.count()).isGreaterThanOrEqualTo(4);
    }
}
