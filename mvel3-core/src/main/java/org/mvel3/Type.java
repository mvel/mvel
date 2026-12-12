package org.mvel3;

import java.util.List;
import java.util.Map;

public class Type<T> {
    public static Type<Void> VOID = Type.type(Void.class);
    public static Type<Object> OBJECT = Type.type(Object.class);
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Type<Map> MAP = (Type) Type.type(Map.class);
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Type<List> LIST = (Type) Type.type(List.class);

    private final Class<T> clazz;

    private final String generics;

    public Type(Class<T> clazz) {
        this.clazz = (Class<T>) clazz;
        this.generics = "";
    }

    @SuppressWarnings("unchecked")
    public Type(Class<?> clazz, String generics) {
        this.clazz = (Class<T>) clazz;
        this.generics = generics != null ? generics : "";
    }

    public static <K> Type<K> type(Class<K> clazz) {
        return new Type<>(clazz, "");
    }

    @SuppressWarnings("unchecked")
    public static <K> Type<K> type(Class<?> clazz, String generics) {
        return new Type(clazz, generics);
    }

    public Class<T> getClazz() {
        return clazz;
    }

    public String getGenerics() {
        return generics;
    }

    public String getCanonicalGenericsName() {
        return clazz.getCanonicalName() + generics;
    }

    public boolean isVoid() {
        return clazz == Void.class;
    };

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        Type<T> type = (Type<T>) o;

        if (!clazz.equals(type.clazz)) {
            return false;
        }
        return generics.equals(type.generics);
    }

    @Override
    public int hashCode() {
        int result = clazz.hashCode();
        result = 31 * result + generics.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "Type{" +
               "clazz=" + clazz +
               ", generics='" + generics + '\'' +
               '}';
    }
}
