package org.mvel3.tck;

import org.mvel3.test.res.Person;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.List;
import java.util.Map;
import org.mvel3.Type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TCK: Lazy iterable type syntax {T} and {T+}.
 * Theme: Library catalog — books, authors, genres.
 * Dual-mode: compiled and interpreted.
 */
public class IterableTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {}

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void iterableLiteralCreatesLazyIterable(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} genres = {\"fiction\", \"history\", \"science\"}; genres.toList();");
        assertThat(result).isEqualTo(List.of("fiction", "history", "science"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listLiteralAdaptsToIterableTargetType(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} authors = [\"Tolkien\", \"Asimov\"]; authors.toList();");
        assertThat(result).isEqualTo(List.of("Tolkien", "Asimov"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyIterableLiteral(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListLiteralWithIterableTarget(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = []; empty.isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void filterSelectsMatchingBooks(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} books = {\"Dune\", \"Foundation\", \"Dracula\"}; " +
                             "books.filter(b -> b.length() > 4).toList();");
        assertThat(result).isEqualTo(List.of("Foundation", "Dracula"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapTransformsTitlesToUpperCase(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} titles = {\"dune\", \"it\"}; " +
                             "titles.map(t -> t.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "IT"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedFilterAndMap(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} catalog = {\"Dune\", \"It\", \"Foundation\", \"1984\"}; " +
                             "catalog.filter(b -> b.length() > 2).map(b -> b.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "FOUNDATION", "1984"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void takeReturnsFirstN(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} pages = {120, 350, 200, 500, 180}; " +
                             "pages.take(3).toList();");
        assertThat(result).isEqualTo(List.of(120, 350, 200));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void distinctRemovesDuplicateGenres(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} tags = {\"fiction\", \"science\", \"fiction\", \"history\", \"science\"}; " +
                             "tags.distinct().toList();");
        assertThat(result).isEqualTo(List.of("fiction", "science", "history"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void countReturnsNumberOfElements(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} shelf = {\"A\", \"B\", \"C\", \"D\"}; shelf.count();");
        assertThat(result).isEqualTo(4L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anyDetectsLongTitle(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} books = {\"It\", \"Dune\", \"Foundation\"}; " +
                             "books.any(b -> b.length() > 5);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void findFirstReturnsFirstBook(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} books = {\"Dune\", \"It\"}; books.findFirst().get();");
        assertThat(result).isEqualTo("Dune");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void reduceAccumulatesPageCounts(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} pages = {100, 200, 300}; pages.reduce((a, b) -> a + b).get();");
        assertThat(result).isEqualTo(600);
    }

    @Override
    public java.util.Set<String> getImports() {
        java.util.Set<String> imports = DualModeTest.super.getImports();
        imports.add("java.util.stream.Collectors");
        imports.add("java.util.Deque");
        imports.add("java.util.ArrayDeque");
        return imports;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void streamBridgeEnablesCollectors(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} words = {\"a\", \"b\", \"c\"}; " +
                             "words.stream().collect(Collectors.joining(\", \"));");
        assertThat(result).isEqualTo("a, b, c");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nonEmptyConstraintPassesWithElements(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String+} required = {\"admin\"}; required.toList();");
        assertThat(result).isEqualTo(List.of("admin"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nonEmptyConstraintThrowsOnEmpty(ExecutionMode mode) {
        assertThatThrownBy(() ->
                                   eval(mode,
                                        "{String+} required = {}; required.toList();"))
                .isInstanceOf(org.mvel3.collections.MVELConstraintViolationException.class)
                .hasMessageContaining("{String+}");
    }

    // --- Additional lazy operations for TCK completeness ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dropSkipsFirstNBooks(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} shelf = {\"A\", \"B\", \"C\", \"D\", \"E\"}; shelf.drop(2).toList();");
        assertThat(result).isEqualTo(List.of("C", "D", "E"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void takeWhileStopsAtFirstMismatch(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} prices = {5, 10, 15, 25, 30}; prices.takeWhile(p -> p < 20).toList();");
        assertThat(result).isEqualTo(List.of(5, 10, 15));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dropWhileSkipsUntilMatch(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} prices = {5, 10, 15, 25, 30}; prices.dropWhile(p -> p < 20).toList();");
        assertThat(result).isEqualTo(List.of(25, 30));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void flatMapExpandsNestedIterables(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} nums = {10, 20}; " +
                             "nums.flatMap(n -> MvelIterable.of(n, n + 1)).toList();");
        assertThat(result).isEqualTo(List.of(10, 11, 20, 21));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void toSetDeduplicatesAuthors(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} authors = {\"Tolkien\", \"Asimov\", \"Tolkien\"}; authors.toSet();");
        assertThat(result).isEqualTo(java.util.Set.of("Tolkien", "Asimov"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void findLastReturnsLastBook(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} books = {\"Dune\", \"Foundation\", \"1984\"}; books.findLast().get();");
        assertThat(result).isEqualTo("1984");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void allChecksEveryElement(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} ages = {25, 30, 35}; ages.all(a -> a >= 18);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void noneChecksNoMatch(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} nums = {1, 3, 5}; nums.none(n -> n % 2 == 0);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void foldAccumulatesWithIdentity(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} nums = {2, 3, 4}; nums.fold(1, (a, b) -> a * b);");
        assertThat(result).isEqualTo(24);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void containsChecksForElement(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} genres = {\"fiction\", \"history\", \"science\"}; genres.contains(\"history\");");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void isEmptyOnPopulatedReturnsFalse(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} books = {\"Dune\"}; books.isEmpty();");
        assertThat(result).isEqualTo(false);
    }

    // === #700 Empty collection edge cases ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void filterOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.filter(b -> b.length() > 3).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.map(b -> b.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void takeOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} empty = {}; empty.take(5).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void distinctOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.distinct().toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void findFirstOnEmptyReturnsEmptyOptional(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.findFirst().isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dropOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.drop(3).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void flatMapOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} empty = {}; empty.flatMap(n -> MvelIterable.of(n, n + 1)).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void takeWhileOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} empty = {}; empty.takeWhile(n -> n < 10).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dropWhileOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} empty = {}; empty.dropWhile(n -> n < 10).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void countOnEmptyReturnsZero(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.count();");
        assertThat(result).isEqualTo(0L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anyOnEmptyReturnsFalse(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.any(b -> true);");
        assertThat(result).isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void allOnEmptyReturnsTrue(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.all(b -> false);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void noneOnEmptyReturnsTrue(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.none(b -> true);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void reduceOnEmptyReturnsEmptyOptional(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} empty = {}; empty.reduce((a, b) -> a + b).isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void foldOnEmptyReturnsIdentity(ExecutionMode mode) {
        Object result = eval(mode,
                             "{Integer} empty = {}; empty.fold(0, (a, b) -> a + b);");
        assertThat(result).isEqualTo(0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void findLastOnEmptyReturnsEmptyOptional(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.findLast().isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void containsOnEmptyReturnsFalse(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.contains(\"Dune\");");
        assertThat(result).isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void toSetOnEmptyReturnsEmptySet(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.toSet();");
        assertThat(result).isEqualTo(java.util.Set.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedOpsOnEmptyReturnsEmpty(ExecutionMode mode) {
        Object result = eval(mode,
                             "{String} empty = {}; empty.filter(b -> true).map(b -> b.toUpperCase()).take(10).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    // === #700 Empty collection operations on List/Set ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListFilterE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = []; " +
                             "names.filter(n -> n.length() > 3).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListMapE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = []; " +
                             "names.map(n -> n.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListTakeE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = []; " +
                             "names.take(5).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListDistinctE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = []; " +
                             "names.distinct().toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyListFindFirstE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = []; " +
                             "names.findFirst().isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptySetMapE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "Set<String> tags = []; " +
                             "tags.map(t -> t.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of());
    }

// === #674 Collection operations on List/Set ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listFilterE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = [\"Alice\", \"Bob\", \"Charlie\"]; " +
                             "names.filter(n -> n.length() > 3).toList();");
        assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listMapE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = [\"Alice\", \"Bob\"]; " +
                             "names.map(n -> n.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("ALICE", "BOB"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listChainedOpsE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = [\"Alice\", \"Bob\", \"Charlie\", \"Dave\", \"Eve\"]; " +
                             "names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).take(2).toList();");
        assertThat(result).isEqualTo(List.of("ALICE", "CHARLIE"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listCountE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<Integer> nums = [1, 2, 3, 4, 5]; " +
                             "nums.filter(n -> n > 2).count();");
        assertThat(result).isEqualTo(3L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void setFilterE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "Set<String> tags = [\"java\", \"kotlin\", \"go\"]; " +
                             "tags.filter(t -> t.length() > 2).toList();");
        @SuppressWarnings("unchecked")
        List<String> list = (List<String>) result;
        assertThat(list).containsExactlyInAnyOrder("java", "kotlin");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listDistinctE2E(ExecutionMode mode) {
        Object result = eval(mode,
                             "List<String> names = [\"a\", \"b\", \"a\", \"c\"]; " +
                             "names.distinct().toList();");
        assertThat(result).isEqualTo(List.of("a", "b", "c"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void listFindFirstE2E(ExecutionMode mode) {
        Object result = eval(mode,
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

    // --- Memoization tests ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void memoizeReturnsSameElementsOnRepeatedIteration(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} catalog = {\"fiction\", \"history\", \"science\"}.memoize(); " +
                "List first = catalog.toList(); List second = catalog.toList(); first == second;");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void memoizePreservesFilterChain(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} genres = {\"fiction\", \"history\", \"science\", \"sci-fi\"}" +
                ".filter(g -> g.length() > 6).memoize(); genres.toList();");
        assertThat(result).isEqualTo(List.of("fiction", "history", "science"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void memoizeOnEmptyIterable(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} books = {\"Dune\"}.filter(b -> b.length() > 100).memoize(); books.isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void memoizeThenTakeReturnsPrefix(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} books = {\"Dune\", \"Foundation\", \"Neuromancer\"}.memoize(); " +
                "books.take(2).toList();");
        assertThat(result).isEqualTo(List.of("Dune", "Foundation"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void memoizeIdempotent(ExecutionMode mode) {
        Object result = eval(mode,
                "{String} books = {\"Dune\", \"Foundation\"}.memoize().memoize(); books.toList();");
        assertThat(result).isEqualTo(List.of("Dune", "Foundation"));
    }

    // === #699 External collection MvelIterable operations ===

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void externalListFilterE2E(ExecutionMode mode) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(mode,
                             "names.filter(n -> n.length() > 3).toList()", types, vars);
        assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void externalListMapE2E(ExecutionMode mode) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(mode,
                             "names.map(n -> n.toUpperCase()).toList()", types, vars);
        assertThat(result).isEqualTo(List.of("ALICE", "BOB"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void externalListChainedOpsE2E(ExecutionMode mode) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie", "Dave", "Eve"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(mode,
                             "names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).take(2).toList()", types, vars);
        assertThat(result).isEqualTo(List.of("ALICE", "CHARLIE"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void externalListCountE2E(ExecutionMode mode) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("nums", List.of(1, 2, 3, 4, 5));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "nums", org.mvel3.Type.of(List.class, Integer.class));
        Object result = eval(mode,
                             "nums.filter(n -> n > 2).count()", types, vars);
        assertThat(result).isEqualTo(3L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void externalListAnyE2E(ExecutionMode mode) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(mode,
                             "names.any(n -> n.startsWith(\"A\"))", types, vars);
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void externalListNativeMethodsStillWork(ExecutionMode mode) {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(mode,
                             "names.size()", types, vars);
        assertThat(result).isEqualTo(3);
    }

    // A collection's own method comes before the MvelIterable method of the same name.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aQueuesOwnPeek_isCalled(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("waiting", Type.type(Deque.class, "<String>"));
        Map<String, Object> vars = Map.of("waiting", new ArrayDeque<>(List.of("Ann", "Bob")));

        assertThat(eval(mode, "waiting.peek()", types, new HashMap<>(vars))).isEqualTo("Ann");
        assertThat(eval(mode, "{ Deque<String> calls = new ArrayDeque<>(); calls.push(\"z\"); calls.peek(); }", types, new HashMap<>(vars))).isEqualTo("z");
    }

    @Test
    void peekWithAnAction_isStillTheIterables() {
        Map<String, Type<?>> types = Map.of("waiting", Type.type(Deque.class, "<String>"));
        Map<String, Object> vars = Map.of("waiting", new ArrayDeque<>(List.of("Ann", "Bob")));

        assertThat(eval(ExecutionMode.COMPILED, "{ var seen = new ArrayList<String>(); waiting.peek(w -> seen.add(w)).toList(); seen; }", types, new HashMap<>(vars)))
                .isEqualTo(List.of("Ann", "Bob"));
    }

    // Any collection has the methods of {T}. The parameter of a lambda has the type of the elements.

    private static final Map<String, Type<?>> CATALOG = Map.of("readers", Type.type(List.class, "<org.mvel3.test.res.Person>"),
                                                               "loans", Type.type(List.class, "<Integer>"));

    private static Map<String, Object> catalog() {
        Person ann = new Person("Ann");
        ann.setAge(41);
        Person bob = new Person("Bob");
        bob.setAge(7);
        return new HashMap<>(Map.of("readers", List.of(ann, bob), "loans", List.of(3, 5)));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodsOfAnIterable_onAList(ExecutionMode mode) {
        assertThat(eval(mode, "readers.map(r -> r.name).toList()", CATALOG, catalog())).isEqualTo(List.of("Ann", "Bob"));
        assertThat(eval(mode, "readers.filter(r -> r.age > 18).map(r -> r.name).toList()", CATALOG, catalog())).isEqualTo(List.of("Ann"));
        assertThat(eval(mode, "readers.any(r -> r.age > 90)", CATALOG, catalog())).isEqualTo(false);
        assertThat(eval(mode, "loans.count()", CATALOG, catalog())).isEqualTo(2L);
        assertThat(eval(mode, "loans.fold(0, (sum, count) -> sum + count)", CATALOG, catalog())).isEqualTo(8);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodsOfAnIterable_onAListLiteral(ExecutionMode mode) {
        assertThat(eval(mode, "[1, 2, 3].map(copies -> copies + 1).toList()")).isEqualTo(List.of(2, 3, 4));
        assertThat(eval(mode, "[1, 2, 3].filter(copies -> copies > 1).count()")).isEqualTo(2L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anEmptyIterable_fromALambda(ExecutionMode mode) {
        // Without the parentheses, the braces are an empty block, as in Java
        assertThat(eval(mode, "{ java.util.function.Supplier<Iterable<String>> shelf = () -> ({}); shelf.get().iterator().hasNext(); }"))
                .isEqualTo(false);
    }
}
