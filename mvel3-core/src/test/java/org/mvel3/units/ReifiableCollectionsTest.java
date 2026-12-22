package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

class ReifiableCollectionsTest {

    @Test
    void reifiableArrayListIsArrayList() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>", List.of("a", "b"));
        assertThat(list).isInstanceOf(ArrayList.class);
        assertThat(list).containsExactly("a", "b");
        assertThat(list.signatureKey()).isEqualTo("List<String>");
    }

    @Test
    void reifiableLinkedListIsLinkedList() {
        ReifiableLinkedList<String> list = ReifiableLinkedList.of("LinkedList<String>", List.of("a", "b"));
        assertThat(list).isInstanceOf(LinkedList.class);
        assertThat(list).containsExactly("a", "b");
        assertThat(list.signatureKey()).isEqualTo("LinkedList<String>");
    }

    @Test
    void reifiableHashSetIsHashSet() {
        ReifiableHashSet<String> set = ReifiableHashSet.of("Set<String>", List.of("a", "b"));
        assertThat(set).isInstanceOf(HashSet.class);
        assertThat(set).containsExactlyInAnyOrder("a", "b");
        assertThat(set.signatureKey()).isEqualTo("Set<String>");
    }

    @Test
    void reifiableTreeSetIsTreeSet() {
        ReifiableTreeSet<String> set = ReifiableTreeSet.of("TreeSet<String>", List.of("b", "a"));
        assertThat(set).isInstanceOf(TreeSet.class);
        assertThat(set).containsExactly("a", "b");
        assertThat(set.signatureKey()).isEqualTo("TreeSet<String>");
    }

    @Test
    void reifiableHashMapIsHashMap() {
        ReifiableHashMap<String, Integer> map = ReifiableHashMap.of("Map<String, Integer>",
                Map.of("a", 1, "b", 2));
        assertThat(map).isInstanceOf(HashMap.class);
        assertThat(map).containsEntry("a", 1).containsEntry("b", 2);
        assertThat(map.signatureKey()).isEqualTo("Map<String, Integer>");
    }

    @Test
    void allImplementReifiable() {
        assertThat(ReifiableArrayList.of("List<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableLinkedList.of("LinkedList<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableHashSet.of("Set<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableTreeSet.of("TreeSet<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableHashMap.of("Map<String, Integer>", Map.of())).isInstanceOf(Reifiable.class);
    }

    @Test
    void emptyConstructorWorks() {
        ReifiableArrayList<String> list = new ReifiableArrayList<>("List<String>");
        list.add("a");
        assertThat(list).containsExactly("a");
        assertThat(list.signatureKey()).isEqualTo("List<String>");
    }
// === #674 MvelIterable eager operations ===

    @Test
    void filterReturnsEagerReifiableArrayList() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
                                                                List.of("Alice", "Bob", "Charlie"));
        ReifiableArrayList<String> filtered = list.filter(n -> n.length() > 3);
        assertThat(filtered).containsExactly("Alice", "Charlie");
        assertThat(filtered).isInstanceOf(ReifiableArrayList.class);
        assertThat(filtered.signatureKey()).isEqualTo("List<String>");
    }

    @Test
    void mapReturnsEagerReifiableArrayList() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
                                                                List.of("Alice", "Bob"));
        ReifiableArrayList<Integer> lengths = list.map(String::length);
        assertThat(lengths).containsExactly(5, 3);
        assertThat(lengths).isInstanceOf(ReifiableArrayList.class);
    }

    @Test
    void flatMapReturnsEagerReifiableArrayList() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
                                                                List.of("hello world", "foo bar"));
        ReifiableArrayList<String> words = list.flatMap(s -> List.of(s.split(" ")));
        assertThat(words).containsExactly("hello", "world", "foo", "bar");
    }

    @Test
    void takeReturnsEagerReifiableArrayList() {
        ReifiableArrayList<Integer> list = ReifiableArrayList.of("List<Integer>",
                                                                 List.of(10, 20, 30, 40, 50));
        ReifiableArrayList<Integer> first3 = list.take(3);
        assertThat(first3).containsExactly(10, 20, 30);
    }

    @Test
    void dropReturnsEagerReifiableArrayList() {
        ReifiableArrayList<Integer> list = ReifiableArrayList.of("List<Integer>",
                                                                 List.of(10, 20, 30, 40, 50));
        ReifiableArrayList<Integer> after2 = list.drop(2);
        assertThat(after2).containsExactly(30, 40, 50);
    }

    @Test
    void takeWhileReturnsEagerReifiableArrayList() {
        ReifiableArrayList<Integer> list = ReifiableArrayList.of("List<Integer>",
                                                                 List.of(1, 2, 3, 5, 4, 6));
        ReifiableArrayList<Integer> result = list.takeWhile(n -> n < 5);
        assertThat(result).containsExactly(1, 2, 3);
    }

    @Test
    void dropWhileReturnsEagerReifiableArrayList() {
        ReifiableArrayList<Integer> list = ReifiableArrayList.of("List<Integer>",
                                                                 List.of(1, 2, 3, 5, 4, 6));
        ReifiableArrayList<Integer> result = list.dropWhile(n -> n < 5);
        assertThat(result).containsExactly(5, 4, 6);
    }

    @Test
    void distinctReturnsEagerReifiableArrayList() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
                                                                List.of("a", "b", "a", "c", "b"));
        ReifiableArrayList<String> unique = list.distinct();
        assertThat(unique).containsExactly("a", "b", "c");
    }

    @Test
    void peekReturnsEagerReifiableArrayList() {
        java.util.List<String> observed = new java.util.ArrayList<>();
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
                                                                List.of("x", "y"));
        ReifiableArrayList<String> result = list.peek(observed::add);
        assertThat(result).containsExactly("x", "y");
        assertThat(observed).containsExactly("x", "y");
    }

    @Test
    void chainingEagerOpsWorks() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>",
                                                                List.of("Alice", "Bob", "Charlie", "Dave", "Eve"));
        List<String> result = list.filter(n -> n.length() > 3)
                                  .map(String::toUpperCase)
                                  .take(2)
                                  .toList();
        assertThat(result).containsExactly("ALICE", "CHARLIE");
    }


// === #674 MvelIterable on HashSet, LinkedList, TreeSet ===

    @Test
    void hashSetFilterReturnsReifiableArrayList() {
        ReifiableHashSet<String> set = ReifiableHashSet.of("Set<String>",
                                                           List.of("Alice", "Bob", "Charlie"));
        ReifiableArrayList<String> filtered = set.filter(n -> n.length() > 3);
        assertThat(filtered).contains("Alice", "Charlie");
        assertThat(filtered).isInstanceOf(ReifiableArrayList.class);
    }

    @Test
    void hashSetMapReturnsReifiableArrayList() {
        ReifiableHashSet<String> set = ReifiableHashSet.of("Set<String>",
                                                           List.of("Alice", "Bob"));
        ReifiableArrayList<Integer> lengths = set.map(String::length);
        assertThat(lengths).containsExactlyInAnyOrder(5, 3);
    }

    @Test
    void linkedListFilterReturnsReifiableArrayList() {
        ReifiableLinkedList<String> list = ReifiableLinkedList.of("LinkedList<String>",
                                                                  List.of("Alice", "Bob", "Charlie"));
        ReifiableArrayList<String> filtered = list.filter(n -> n.length() > 3);
        assertThat(filtered).containsExactly("Alice", "Charlie");
    }

    @Test
    void linkedListChainingWorks() {
        ReifiableLinkedList<Integer> list = ReifiableLinkedList.of("LinkedList<Integer>",
                                                                   List.of(1, 2, 3, 4, 5));
        List<Integer> result = list.filter(n -> n > 2).map(n -> n * 10).toList();
        assertThat(result).containsExactly(30, 40, 50);
    }

    @Test
    void treeSetFilterReturnsReifiableArrayList() {
        ReifiableTreeSet<String> set = ReifiableTreeSet.of("TreeSet<String>",
                                                           List.of("Charlie", "Alice", "Bob"));
        ReifiableArrayList<String> filtered = set.filter(n -> n.length() > 3);
        assertThat(filtered).contains("Alice", "Charlie");
    }

    @Test
    void treeSetDistinctIsNoOp() {
        ReifiableTreeSet<String> set = ReifiableTreeSet.of("TreeSet<String>",
                                                           List.of("a", "b", "c"));
        ReifiableArrayList<String> unique = set.distinct();
        assertThat(unique).containsExactlyInAnyOrder("a", "b", "c");
    }
}
