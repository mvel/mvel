package org.mvel3.trait;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RoutingTable {

    private final BitSet coreMask;
    private final IdentityHashMap<Method, Integer> ordinals;
    private final String[] propertyNames;
    private final Map<String, Integer> nameToOrdinal;

    private RoutingTable(BitSet coreMask, IdentityHashMap<Method, Integer> ordinals,
                         String[] propertyNames, Map<String, Integer> nameToOrdinal) {
        this.coreMask = coreMask;
        this.ordinals = ordinals;
        this.propertyNames = propertyNames;
        this.nameToOrdinal = nameToOrdinal;
    }

    public boolean isCore(int ordinal) {
        return coreMask.get(ordinal);
    }

    public int getOrdinal(Method method) {
        Integer ord = ordinals.get(method);
        if (ord != null) return ord;
        String prop = resolvePropertyName(method);
        ord = nameToOrdinal.get(prop);
        if (ord != null) {
            ordinals.put(method, ord);
            return ord;
        }
        return -1;
    }

    public int getOrdinal(String propertyName) {
        Integer ord = nameToOrdinal.get(propertyName);
        return ord != null ? ord : -1;
    }

    public String[] propertyNames() {
        return propertyNames;
    }

    public int size() {
        return propertyNames.length;
    }

    public void validateRequired(TypeDescriptor td, MetaModel metaModel,
                                  DataAccessor dynamicAccessor, Object dynamicStore) {
        StringBuilder missing = new StringBuilder();
        for (int i = 0; i < propertyNames.length; i++) {
            if (isCore(i)) continue;
            PropertyDescriptor pd = metaModel.findProperty(td.name(), propertyNames[i]);
            if (pd != null && pd.required() && !dynamicAccessor.has(dynamicStore, propertyNames[i])) {
                if (missing.length() > 0) missing.append(", ");
                missing.append(propertyNames[i]);
            }
        }
        if (missing.length() > 0) {
            throw new TraitPropertyException(missing.toString(), td.name(), dynamicStore);
        }
    }

    public static RoutingTable build(TypeDescriptor td, Class<?> coreClass,
                                     List<Class<?>> allInterfaces) {
        Map<String, PropertyDescriptor> allProps = new LinkedHashMap<>(td.properties());
        int size = allProps.size();
        BitSet mask = new BitSet(size);
        String[] names = new String[size];
        Map<String, Integer> nameToOrd = new LinkedHashMap<>();

        int ordinal = 0;
        for (Map.Entry<String, PropertyDescriptor> e : allProps.entrySet()) {
            names[ordinal] = e.getKey();
            nameToOrd.put(e.getKey(), ordinal);
            if (hasGetter(coreClass, e.getKey())) {
                mask.set(ordinal);
            }
            ordinal++;
        }

        IdentityHashMap<Method, Integer> ordinalMap = new IdentityHashMap<>();
        for (Class<?> iface : allInterfaces) {
            for (Method m : iface.getMethods()) {
                if (m.isDefault() || m.getParameterCount() > 1) continue;
                String prop = resolvePropertyName(m);
                Integer ord = nameToOrd.get(prop);
                if (ord != null) {
                    ordinalMap.put(m, ord);
                }
            }
        }

        return new RoutingTable(mask, ordinalMap, names, nameToOrd);
    }

    private static boolean hasGetter(Class<?> clazz, String propertyName) {
        String capitalized = propertyName.substring(0, 1).toUpperCase() + propertyName.substring(1);
        try {
            clazz.getMethod("get" + capitalized);
            return true;
        } catch (NoSuchMethodException e) {
            try {
                Method m = clazz.getMethod("is" + capitalized);
                return m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class;
            } catch (NoSuchMethodException e2) {
                try {
                    clazz.getMethod(propertyName);
                    return true;
                } catch (NoSuchMethodException e3) {
                    return false;
                }
            }
        }
    }

    private static String resolvePropertyName(Method method) {
        String name = method.getName();
        if (name.startsWith("get") && name.length() > 3) {
            return Introspector.decapitalize(name.substring(3));
        }
        if (name.startsWith("is") && name.length() > 2
                && (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class)) {
            return Introspector.decapitalize(name.substring(2));
        }
        if (name.startsWith("set") && name.length() > 3) {
            return Introspector.decapitalize(name.substring(3));
        }
        return name;
    }
}
