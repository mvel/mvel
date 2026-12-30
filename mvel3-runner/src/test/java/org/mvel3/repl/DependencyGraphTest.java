package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;

import static org.assertj.core.api.Assertions.assertThat;

class DependencyGraphTest {

    private DependencyGraph graph;

    @BeforeEach
    void setUp() {
        graph = new DependencyGraph();
    }

    // --- Basic dependency tracking ---

    @Test
    void directDependency() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        graph.addDependency(a, b);
        assertThat(graph.dependentsOf(b)).containsExactly(a);
        assertThat(graph.dependenciesOf(a)).containsExactly(b);
    }

    @Test
    void multipleDependents() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        var c = new SnippetId("c");
        graph.addDependency(a, c);
        graph.addDependency(b, c);
        assertThat(graph.dependentsOf(c)).containsExactlyInAnyOrder(a, b);
    }

    @Test
    void multipleDependencies() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        var c = new SnippetId("c");
        graph.addDependency(a, b);
        graph.addDependency(a, c);
        assertThat(graph.dependenciesOf(a)).containsExactlyInAnyOrder(b, c);
    }

    // --- Transitive impact ---

    @Test
    void transitiveDependents() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        var c = new SnippetId("c");
        graph.addDependency(a, b);
        graph.addDependency(b, c);
        var impact = graph.impactOf(c);
        assertThat(impact.invalidated()).containsExactlyInAnyOrder(a, b);
    }

    @Test
    void deepTransitiveChain() {
        var ids = new SnippetId[10];
        for (int i = 0; i < 10; i++) {
            ids[i] = new SnippetId("n" + i);
        }
        for (int i = 1; i < 10; i++) {
            graph.addDependency(ids[i], ids[i - 1]);
        }
        var impact = graph.impactOf(ids[0]);
        assertThat(impact.invalidated()).hasSize(9);
    }

    @Test
    void diamondDependency_noDuplicates() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        var c = new SnippetId("c");
        var d = new SnippetId("d");
        graph.addDependency(b, a);
        graph.addDependency(c, a);
        graph.addDependency(d, b);
        graph.addDependency(d, c);
        var impact = graph.impactOf(a);
        assertThat(impact.invalidated()).containsExactlyInAnyOrder(b, c, d);
    }

    // --- Edge cases ---

    @Test
    void noDependentsForIsolated() {
        var x = new SnippetId("x");
        assertThat(graph.dependentsOf(x)).isEmpty();
    }

    @Test
    void circularDependency_doesNotInfiniteLoop() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        graph.addDependency(a, b);
        graph.addDependency(b, a);
        var impact = graph.impactOf(a);
        assertThat(impact.invalidated()).containsExactly(b);
    }

    @Test
    void threeWayCircle_terminates() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        var c = new SnippetId("c");
        graph.addDependency(a, b);
        graph.addDependency(b, c);
        graph.addDependency(c, a);
        var impact = graph.impactOf(a);
        assertThat(impact.invalidated()).containsExactlyInAnyOrder(b, c);
    }

    @Test
    void selfDependency_handled() {
        var a = new SnippetId("a");
        graph.addDependency(a, a);
        var impact = graph.impactOf(a);
        assertThat(impact.invalidated()).isEmpty();
    }

    // --- Removal ---

    @Test
    void removeClearsAllEdges() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        graph.addDependency(a, b);
        graph.remove(a);
        assertThat(graph.dependentsOf(b)).isEmpty();
        assertThat(graph.dependenciesOf(a)).isEmpty();
    }

    @Test
    void removeMiddleOfChain_breaksChain() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        var c = new SnippetId("c");
        graph.addDependency(a, b);
        graph.addDependency(b, c);
        graph.remove(b);
        assertThat(graph.dependentsOf(c)).isEmpty();
        assertThat(graph.impactOf(c).invalidated()).isEmpty();
    }

    @Test
    void removeNonexistent_noException() {
        graph.remove(new SnippetId("ghost"));
    }

    // --- Stress tests ---

    @Test
    void rapidAddRemove_noOrphanedEdges() {
        for (int i = 0; i < 100; i++) {
            var from = new SnippetId("from" + i);
            var to = new SnippetId("to" + i);
            graph.addDependency(from, to);
        }
        for (int i = 0; i < 100; i++) {
            graph.remove(new SnippetId("from" + i));
        }
        for (int i = 0; i < 100; i++) {
            assertThat(graph.dependentsOf(new SnippetId("to" + i))).isEmpty();
        }
    }

    @Test
    void wideGraph_manyDependentsOnOne() {
        var root = new SnippetId("root");
        for (int i = 0; i < 50; i++) {
            graph.addDependency(new SnippetId("dep" + i), root);
        }
        var impact = graph.impactOf(root);
        assertThat(impact.invalidated()).hasSize(50);
    }

    @Test
    void addRemoveAdd_stateConsistent() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        graph.addDependency(a, b);
        assertThat(graph.dependentsOf(b)).containsExactly(a);
        graph.remove(a);
        assertThat(graph.dependentsOf(b)).isEmpty();
        graph.addDependency(a, b);
        assertThat(graph.dependentsOf(b)).containsExactly(a);
    }

    // --- Clear ---

    @Test
    void clearResetsAll() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        graph.addDependency(a, b);
        graph.clear();
        assertThat(graph.dependentsOf(b)).isEmpty();
        assertThat(graph.dependenciesOf(a)).isEmpty();
    }

    // --- Memory: removed nodes should not retain references ---

    @Test
    void removedNode_notRetainedInGraph() {
        var a = new SnippetId("a");
        var b = new SnippetId("b");
        graph.addDependency(a, b);
        graph.remove(a);
        graph.remove(b);
        assertThat(graph.size()).isEqualTo(0);
    }
}
