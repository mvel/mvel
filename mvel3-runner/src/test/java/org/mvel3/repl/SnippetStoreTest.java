package org.mvel3.repl;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SnippetStoreTest {

    @Test
    void addAndRetrieve() {
        var store = new SnippetStore();
        var id = new SnippetId("x");
        var snippet = new Snippet(id, SnippetKind.VARIABLE, "var x = 10",
            SnippetStatus.VALID, 10, int.class);
        store.add(snippet);
        assertThat(store.get(id)).isEqualTo(snippet);
    }

    @Test
    void autoIdIncrements() {
        var store = new SnippetStore();
        assertThat(store.nextAutoId()).isEqualTo(new SnippetId("$1"));
        store.add(new Snippet(store.allocateAutoId(), SnippetKind.EXPRESSION,
            "1+2", SnippetStatus.VALID, 3, int.class));
        assertThat(store.nextAutoId()).isEqualTo(new SnippetId("$2"));
    }

    @Test
    void removeByName() {
        var store = new SnippetStore();
        var id = new SnippetId("p");
        store.add(new Snippet(id, SnippetKind.VARIABLE, "var p = 1",
            SnippetStatus.VALID, 1, int.class));
        assertThat(store.remove(id)).isTrue();
        assertThat(store.get(id)).isNull();
    }

    @Test
    void removeNonexistent_returnsFalse() {
        var store = new SnippetStore();
        assertThat(store.remove(new SnippetId("ghost"))).isFalse();
    }

    @Test
    void replaceSnippet() {
        var store = new SnippetStore();
        var id = new SnippetId("x");
        store.add(new Snippet(id, SnippetKind.VARIABLE, "var x = 1",
            SnippetStatus.VALID, 1, int.class));
        var replacement = new Snippet(id, SnippetKind.VARIABLE, "var x = 2",
            SnippetStatus.VALID, 2, int.class);
        store.replace(id, replacement);
        assertThat(store.get(id).value()).isEqualTo(2);
    }

    @Test
    void byNameReturnsNullForUnknown() {
        var store = new SnippetStore();
        assertThat(store.byName("nonexistent")).isNull();
    }

    @Test
    void allPreservesOrder() {
        var store = new SnippetStore();
        store.add(new Snippet(new SnippetId("a"), SnippetKind.VARIABLE,
            "var a = 1", SnippetStatus.VALID, 1, int.class));
        store.add(new Snippet(new SnippetId("b"), SnippetKind.VARIABLE,
            "var b = 2", SnippetStatus.VALID, 2, int.class));
        assertThat(store.all()).extracting(s -> s.id().name())
            .containsExactly("a", "b");
    }

    @Test
    void clearResetsEverything() {
        var store = new SnippetStore();
        store.add(new Snippet(store.allocateAutoId(), SnippetKind.EXPRESSION,
            "1", SnippetStatus.VALID, 1, int.class));
        store.add(new Snippet(new SnippetId("x"), SnippetKind.VARIABLE,
            "var x = 1", SnippetStatus.VALID, 1, int.class));
        store.clear();
        assertThat(store.all()).isEmpty();
        assertThat(store.nextAutoId()).isEqualTo(new SnippetId("$1"));
    }

    @Test
    void rapidAddRemoveCycles_noOrphanedState() {
        var store = new SnippetStore();
        for (int i = 0; i < 100; i++) {
            var id = new SnippetId("item" + i);
            store.add(new Snippet(id, SnippetKind.VARIABLE,
                "var item" + i + " = " + i, SnippetStatus.VALID, i, int.class));
        }
        assertThat(store.all()).hasSize(100);
        for (int i = 0; i < 100; i++) {
            store.remove(new SnippetId("item" + i));
        }
        assertThat(store.all()).isEmpty();
    }
}
