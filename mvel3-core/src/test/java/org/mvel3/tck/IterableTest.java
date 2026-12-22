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
    void findFirstReturnsFirstBook() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} books = {\"Dune\", \"It\"}; books.findFirst().get();");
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

    // --- Additional lazy operations for TCK completeness ---

    @Test
    void dropSkipsFirstNBooks() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} shelf = {\"A\", \"B\", \"C\", \"D\", \"E\"}; shelf.drop(2).toList();");
        assertThat(result).isEqualTo(List.of("C", "D", "E"));
    }

    @Test
    void takeWhileStopsAtFirstMismatch() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} prices = {5, 10, 15, 25, 30}; prices.takeWhile(p -> p < 20).toList();");
        assertThat(result).isEqualTo(List.of(5, 10, 15));
    }

    @Test
    void dropWhileSkipsUntilMatch() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} prices = {5, 10, 15, 25, 30}; prices.dropWhile(p -> p < 20).toList();");
        assertThat(result).isEqualTo(List.of(25, 30));
    }

    @Test
    void flatMapExpandsNestedIterables() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} nums = {10, 20}; " +
                "nums.flatMap(n -> MvelIterable.of(n, n + 1)).toList();");
        assertThat(result).isEqualTo(List.of(10, 11, 20, 21));
    }

    @Test
    void toSetDeduplicatesAuthors() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} authors = {\"Tolkien\", \"Asimov\", \"Tolkien\"}; authors.toSet();");
        assertThat(result).isEqualTo(java.util.Set.of("Tolkien", "Asimov"));
    }

    @Test
    void findLastReturnsLastBook() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} books = {\"Dune\", \"Foundation\", \"1984\"}; books.findLast().get();");
        assertThat(result).isEqualTo("1984");
    }

    @Test
    void allChecksEveryElement() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} ages = {25, 30, 35}; ages.all(a -> a >= 18);");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void noneChecksNoMatch() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} nums = {1, 3, 5}; nums.none(n -> n % 2 == 0);");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void foldAccumulatesWithIdentity() {
        Object result = eval(ExecutionMode.COMPILED,
                "{Integer} nums = {2, 3, 4}; nums.fold(1, (a, b) -> a * b);");
        assertThat(result).isEqualTo(24);
    }

    @Test
    void containsChecksForElement() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} genres = {\"fiction\", \"history\", \"science\"}; genres.contains(\"history\");");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void isEmptyOnPopulatedReturnsFalse() {
        Object result = eval(ExecutionMode.COMPILED,
                "{String} books = {\"Dune\"}; books.isEmpty();");
        assertThat(result).isEqualTo(false);
    }

// === #674 Collection operations on List/Set ===

    @Test
    void listFilterE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<String> names = [\"Alice\", \"Bob\", \"Charlie\"]; " +
                "names.filter(n -> n.length() > 3).toList();");
        assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
    }

    @Test
    void listMapE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<String> names = [\"Alice\", \"Bob\"]; " +
                "names.map(n -> n.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("ALICE", "BOB"));
    }

    @Test
    void listChainedOpsE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<String> names = [\"Alice\", \"Bob\", \"Charlie\", \"Dave\", \"Eve\"]; " +
                "names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).take(2).toList();");
        assertThat(result).isEqualTo(List.of("ALICE", "CHARLIE"));
    }

    @Test
    void listCountE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<Integer> nums = [1, 2, 3, 4, 5]; " +
                "nums.filter(n -> n > 2).count();");
        assertThat(result).isEqualTo(3L);
    }

    @Test
    void setFilterE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "Set<String> tags = [\"java\", \"kotlin\", \"go\"]; " +
                "tags.filter(t -> t.length() > 2).toList();");
        @SuppressWarnings("unchecked")
        List<String> list = (List<String>) result;
        assertThat(list).containsExactlyInAnyOrder("java", "kotlin");
    }

    @Test
    void listDistinctE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<String> names = [\"a\", \"b\", \"a\", \"c\"]; " +
                "names.distinct().toList();");
        assertThat(result).isEqualTo(List.of("a", "b", "c"));
    }

    @Test
    void listFindFirstE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<String> names = [\"Alice\", \"Bob\"]; " +
                "names.filter(n -> n.length() > 3).findFirst().get();");
        assertThat(result).isEqualTo("Alice");
    }

    @Test
    void listAnyE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                "List<Integer> ages = [18, 25, 30]; " +
                "ages.any(a -> a >= 21);");
        assertThat(result).isEqualTo(true);
    }
}
