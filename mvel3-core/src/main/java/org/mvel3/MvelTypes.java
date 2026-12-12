package org.mvel3;

import org.mvel3.units.ReifiableArrayList;
import org.mvel3.units.ReifiableHashMap;
import org.mvel3.units.ReifiableHashSet;

import java.util.Collection;
import java.util.Map;

public final class MvelTypes {

    private MvelTypes() {}

    public static <T> ReifiableArrayList<T> list(Class<T> elementType, Collection<? extends T> source) {
        return ReifiableArrayList.of("List<" + elementType.getSimpleName() + ">", source);
    }

    public static <T> ReifiableHashSet<T> set(Class<T> elementType, Collection<? extends T> source) {
        return ReifiableHashSet.of("Set<" + elementType.getSimpleName() + ">", source);
    }

    public static <K, V> ReifiableHashMap<K, V> map(Class<K> keyType, Class<V> valueType, Map<? extends K, ? extends V> source) {
        return ReifiableHashMap.of("Map<" + keyType.getSimpleName() + ", " + valueType.getSimpleName() + ">", source);
    }
}
