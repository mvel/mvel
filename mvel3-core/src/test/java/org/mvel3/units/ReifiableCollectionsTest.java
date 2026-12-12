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
}
