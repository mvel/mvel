package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TCK: Lazy iterable type syntax {T} and {T+}.
 * Theme: Library catalog — books, authors, genres.
 * Compiled mode only — interpreter support deferred to follow-up issue.
 */
public class IterableTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {}

    @Test
    void iterableLiteralCreatesLazyIterable() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} genres = {\"fiction\", \"history\", \"science\"}; genres.toList();");
        assertThat(result).isEqualTo(List.of("fiction", "history", "science"));
    }

    @Test
    void listLiteralAdaptsToIterableTargetType() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} authors = [\"Tolkien\", \"Asimov\"]; authors.toList();");
        assertThat(result).isEqualTo(List.of("Tolkien", "Asimov"));
    }

    @Test
    void emptyIterableLiteral() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} empty = {}; empty.isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void emptyListLiteralWithIterableTarget() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} empty = []; empty.isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void filterSelectsMatchingBooks() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} books = {\"Dune\", \"Foundation\", \"Dracula\"}; " +
                "books.filter(b -> b.length() > 4).toList();");
        assertThat(result).isEqualTo(List.of("Foundation", "Dracula"));
    }

    @Test
    void mapTransformsTitlesToUpperCase() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} titles = {\"dune\", \"it\"}; " +
                "titles.map(t -> t.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "IT"));
    }

    @Test
    void chainedFilterAndMap() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} catalog = {\"Dune\", \"It\", \"Foundation\", \"1984\"}; " +
                "catalog.filter(b -> b.length() > 2).map(b -> b.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "FOUNDATION", "1984"));
    }

    @Test
    void takeReturnsFirstN() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} pages = {120, 350, 200, 500, 180}; " +
                "pages.take(3).toList();");
        assertThat(result).isEqualTo(List.of(120, 350, 200));
    }

    @Test
    void distinctRemovesDuplicateGenres() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} tags = {\"fiction\", \"science\", \"fiction\", \"history\", \"science\"}; " +
                "tags.distinct().toList();");
        assertThat(result).isEqualTo(List.of("fiction", "science", "history"));
    }

    @Test
    void countReturnsNumberOfElements() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} shelf = {\"A\", \"B\", \"C\", \"D\"}; shelf.count();");
        assertThat(result).isEqualTo(4L);
    }

    @Test
    void anyDetectsLongTitle() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} books = {\"It\", \"Dune\", \"Foundation\"}; " +
                "books.any(b -> b.length() > 5);");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void firstReturnsFirstBook() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} books = {\"Dune\", \"It\"}; books.first().get();");
        assertThat(result).isEqualTo("Dune");
    }

    @Test
    void reduceAccumulatesPageCounts() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} pages = {100, 200, 300}; pages.reduce((a, b) -> a + b).get();");
        assertThat(result).isEqualTo(600);
    }

    @Override
    public java.util.Set<String> getImports() {
        java.util.Set<String> imports = DualModeTest.super.getImports();
        imports.add("java.util.stream.Collectors");
        return imports;
    }

    @Test
    void streamBridgeEnablesCollectors() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} words = {\"a\", \"b\", \"c\"}; " +
                "words.stream().collect(Collectors.joining(\", \"));");
        assertThat(result).isEqualTo("a, b, c");
    }

    @Test
    void nonEmptyConstraintPassesWithElements() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String+} required = {\"admin\"}; required.toList();");
        assertThat(result).isEqualTo(List.of("admin"));
    }

    @Test
    void nonEmptyConstraintThrowsOnEmpty() {
        assertThatThrownBy(() ->
            eval(ExecutionMode.COMPILED,
                "{String+} required = {}; required.toList();"))
            .isInstanceOf(org.mvel3.collections.MVELConstraintViolationException.class)
            .hasMessageContaining("{String+}");
    }
}
