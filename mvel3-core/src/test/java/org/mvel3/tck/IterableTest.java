package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mvel3.test.KnownIssues.assumeCompiledLambdasWork;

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
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{String} books = {\"Dune\", \"Foundation\", \"Dracula\"}; " +
                             "books.filter(b -> b.length() > 4).toList();");
        assertThat(result).isEqualTo(List.of("Foundation", "Dracula"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mapTransformsTitlesToUpperCase(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{String} titles = {\"dune\", \"it\"}; " +
                             "titles.map(t -> t.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("DUNE", "IT"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void chainedFilterAndMap(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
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
        assumeCompiledLambdasWork(mode);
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
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{Integer} pages = {100, 200, 300}; pages.reduce((a, b) -> a + b).get();");
        assertThat(result).isEqualTo(600);
    }

    @Override
    public java.util.Set<String> getImports() {
        java.util.Set<String> imports = DualModeTest.super.getImports();
        imports.add("java.util.stream.Collectors");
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
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{Integer} prices = {5, 10, 15, 25, 30}; prices.takeWhile(p -> p < 20).toList();");
        assertThat(result).isEqualTo(List.of(5, 10, 15));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void dropWhileSkipsUntilMatch(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{Integer} prices = {5, 10, 15, 25, 30}; prices.dropWhile(p -> p < 20).toList();");
        assertThat(result).isEqualTo(List.of(25, 30));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void flatMapExpandsNestedIterables(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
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
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{Integer} ages = {25, 30, 35}; ages.all(a -> a >= 18);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void noneChecksNoMatch(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                             "{Integer} nums = {1, 3, 5}; nums.none(n -> n % 2 == 0);");
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void foldAccumulatesWithIdentity(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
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

    @Test
    void emptyListFilterE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = []; " +
                             "names.filter(n -> n.length() > 3).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @Test
    void emptyListMapE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = []; " +
                             "names.map(n -> n.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @Test
    void emptyListTakeE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = []; " +
                             "names.take(5).toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @Test
    void emptyListDistinctE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = []; " +
                             "names.distinct().toList();");
        assertThat(result).isEqualTo(List.of());
    }

    @Test
    void emptyListFindFirstE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = []; " +
                             "names.findFirst().isEmpty();");
        assertThat(result).isEqualTo(true);
    }

    @Test
    void emptySetMapE2E() {
        Object result = eval(ExecutionMode.COMPILED,
                             "Set<String> tags = []; " +
                             "tags.map(t -> t.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of());
    }

// === #674 Collection operations on List/Set ===

    @Test
    void listFilterE2E() {
        assumeCompiledLambdasWork();
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = [\"Alice\", \"Bob\", \"Charlie\"]; " +
                             "names.filter(n -> n.length() > 3).toList();");
        assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
    }

    @Test
    void listMapE2E() {
        assumeCompiledLambdasWork();
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = [\"Alice\", \"Bob\"]; " +
                             "names.map(n -> n.toUpperCase()).toList();");
        assertThat(result).isEqualTo(List.of("ALICE", "BOB"));
    }

    @Test
    void listChainedOpsE2E() {
        assumeCompiledLambdasWork();
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = [\"Alice\", \"Bob\", \"Charlie\", \"Dave\", \"Eve\"]; " +
                             "names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).take(2).toList();");
        assertThat(result).isEqualTo(List.of("ALICE", "CHARLIE"));
    }

    @Test
    void listCountE2E() {
        assumeCompiledLambdasWork();
        Object result = eval(ExecutionMode.COMPILED,
                             "List<Integer> nums = [1, 2, 3, 4, 5]; " +
                             "nums.filter(n -> n > 2).count();");
        assertThat(result).isEqualTo(3L);
    }

    @Test
    void setFilterE2E() {
        assumeCompiledLambdasWork();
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
        assumeCompiledLambdasWork();
        Object result = eval(ExecutionMode.COMPILED,
                             "List<String> names = [\"Alice\", \"Bob\"]; " +
                             "names.filter(n -> n.length() > 3).findFirst().get();");
        assertThat(result).isEqualTo("Alice");
    }

    @Test
    void listAnyE2E() {
        assumeCompiledLambdasWork();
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
        assumeCompiledLambdasWork(mode);
        Object result = eval(mode,
                "{String} genres = {\"fiction\", \"history\", \"science\", \"sci-fi\"}" +
                ".filter(g -> g.length() > 6).memoize(); genres.toList();");
        assertThat(result).isEqualTo(List.of("fiction", "history", "science"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void memoizeOnEmptyIterable(ExecutionMode mode) {
        assumeCompiledLambdasWork(mode);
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

    @Test
    void externalListFilterE2E() {
        assumeCompiledLambdasWork();
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(ExecutionMode.COMPILED,
                             "names.filter(n -> n.length() > 3).toList()", types, vars);
        assertThat(result).isEqualTo(List.of("Alice", "Charlie"));
    }

    @Test
    void externalListMapE2E() {
        assumeCompiledLambdasWork();
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(ExecutionMode.COMPILED,
                             "names.map(n -> n.toUpperCase()).toList()", types, vars);
        assertThat(result).isEqualTo(List.of("ALICE", "BOB"));
    }

    @Test
    void externalListChainedOpsE2E() {
        assumeCompiledLambdasWork();
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie", "Dave", "Eve"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(ExecutionMode.COMPILED,
                             "names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).take(2).toList()", types, vars);
        assertThat(result).isEqualTo(List.of("ALICE", "CHARLIE"));
    }

    @Test
    void externalListCountE2E() {
        assumeCompiledLambdasWork();
        var vars = new java.util.HashMap<String, Object>();
        vars.put("nums", List.of(1, 2, 3, 4, 5));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "nums", org.mvel3.Type.of(List.class, Integer.class));
        Object result = eval(ExecutionMode.COMPILED,
                             "nums.filter(n -> n > 2).count()", types, vars);
        assertThat(result).isEqualTo(3L);
    }

    @Test
    void externalListAnyE2E() {
        assumeCompiledLambdasWork();
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(ExecutionMode.COMPILED,
                             "names.any(n -> n.startsWith(\"A\"))", types, vars);
        assertThat(result).isEqualTo(true);
    }

    @Test
    void externalListNativeMethodsStillWork() {
        var vars = new java.util.HashMap<String, Object>();
        vars.put("names", List.of("Alice", "Bob", "Charlie"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "names", org.mvel3.Type.of(List.class, String.class));
        Object result = eval(ExecutionMode.COMPILED,
                             "names.size()", types, vars);
        assertThat(result).isEqualTo(3);
    }

}
