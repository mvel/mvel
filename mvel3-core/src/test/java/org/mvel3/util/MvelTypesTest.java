package org.mvel3.util;

import org.junit.jupiter.api.Test;
import org.mvel3.MvelTypes;
import org.mvel3.units.Reifiable;
import org.mvel3.units.ReifiableArrayList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MvelTypesTest {

    @Test
    void wrapListPreservesContents() {
        List<String> original = new ArrayList<>(List.of("a", "b", "c"));
        ReifiableArrayList<String> typed = MvelTypes.list(String.class, original);
        assertThat(typed).containsExactly("a", "b", "c");
        assertThat(typed).isInstanceOf(ArrayList.class);
    }

    @Test
    void wrapListHasSignatureKey() {
        ReifiableArrayList<String> typed = MvelTypes.list(String.class, List.of("a"));
        assertThat(typed.signatureKey()).isEqualTo("List<String>");
    }

    @Test
    void wrapSetHasSignatureKey() {
        var typed = MvelTypes.set(String.class, Set.of("a"));
        assertThat(typed.signatureKey()).isEqualTo("Set<String>");
        assertThat(typed).isInstanceOf(Reifiable.class);
        assertThat(typed).isInstanceOf(HashSet.class);
    }

    @Test
    void wrapMapHasSignatureKey() {
        var typed = MvelTypes.map(String.class, Integer.class, Map.of("a", 1));
        assertThat(typed.signatureKey()).isEqualTo("Map<String, Integer>");
        assertThat(typed).isInstanceOf(Reifiable.class);
        assertThat(typed).isInstanceOf(HashMap.class);
    }

    @Test
    void wrapEmptyList() {
        ReifiableArrayList<Integer> typed = MvelTypes.list(Integer.class, List.of());
        assertThat(typed).isEmpty();
        assertThat(typed.signatureKey()).isEqualTo("List<Integer>");
    }
}
