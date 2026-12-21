package org.mvel3.shadow;

import org.mvel3.util.ScalarTypeInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

public class ShadowSchema {

    private static final ConcurrentHashMap<Class<?>, ShadowSchema> CACHE = new ConcurrentHashMap<>();

    private static final Set<String> OBJECT_METHODS = Set.of(
            "toString", "hashCode", "getClass", "notify", "notifyAll", "wait", "equals", "clone", "finalize");

    private final Class<?> pojoClass;
    private final String[] propertyNames;
    private final Map<String, Integer> propertyIndex;
    private final String[] dimensionTags;
    private final Map<String, Integer> dimensionIndex;
    private final Class<?>[] dimensionTypes;
    private final ScalarTypeInfo[] scalarInfos;

    private ShadowSchema(Class<?> pojoClass, String[] propertyNames, Map<String, Integer> propertyIndex,
                          String[] dimensionTags, Map<String, Integer> dimensionIndex,
                          Class<?>[] dimensionTypes, ScalarTypeInfo[] scalarInfos) {
        this.pojoClass = pojoClass;
        this.propertyNames = propertyNames;
        this.propertyIndex = propertyIndex;
        this.dimensionTags = dimensionTags;
        this.dimensionIndex = dimensionIndex;
        this.dimensionTypes = dimensionTypes;
        this.scalarInfos = scalarInfos;
    }

    public Class<?> pojoClass() { return pojoClass; }
    public int propertyCount() { return propertyNames.length; }
    public int dimensionCount() { return dimensionTags.length; }

    public int propertyIndex(String name) {
        Integer idx = propertyIndex.get(name);
        if (idx == null) {
            throw new IllegalArgumentException(
                    "Unknown property '" + name + "' on " + pojoClass.getName() +
                    ". Valid properties: " + String.join(", ", propertyNames));
        }
        return idx;
    }

    public int dimensionIndex(String tag) {
        Integer idx = dimensionIndex.get(tag);
        if (idx == null) {
            throw new IllegalArgumentException(
                    "Unknown dimension tag '" + tag + "' on " + pojoClass.getName() +
                    ". Valid tags: " + String.join(", ", dimensionTags));
        }
        return idx;
    }

    public boolean hasDimension(String tag) { return dimensionIndex.containsKey(tag); }
    public boolean hasProperty(String name) { return propertyIndex.containsKey(name); }
    public Class<?> dimensionType(int index) { return dimensionTypes[index]; }
    public String dimensionTag(int index) { return dimensionTags[index]; }
    public String propertyName(int index) { return propertyNames[index]; }
    public ScalarTypeInfo scalarInfo(int dimIdx) { return scalarInfos[dimIdx]; }
    public boolean isScalar(int dimIdx) { return scalarInfos[dimIdx] != null; }

    public String fingerprint() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < propertyNames.length; i++) {
            if (i > 0) {sb.append(',');}
            sb.append(propertyNames[i]);
        }
        sb.append('|');
        for (int i = 0; i < dimensionTags.length; i++) {
            if (i > 0) {sb.append(',');}
            sb.append(dimensionTags[i]);
        }
        return sb.toString();
    }

    public static void validateFingerprints(java.util.Map<String, String> expected, ShadowRegistry registry) {
        for (java.util.Map.Entry<String, String> entry : expected.entrySet()) {
            String   className           = entry.getKey();
            String   expectedFingerprint = entry.getValue();
            Class<?> clazz;
            try {
                clazz = Class.forName(className);
            } catch (ClassNotFoundException e) {
                throw new SchemaVersionMismatchException(
                        "Shadow schema class not found: " + className +
                        " — the POJO class may have been removed or renamed since this expression was compiled");
            }
            ShadowSchema liveSchema = (registry != null) ? registry.schemaFor(clazz) : null;
            if (liveSchema == null) {
                liveSchema = fromClass(clazz);
            }
            String liveFingerprint = liveSchema.fingerprint();
            if (!expectedFingerprint.equals(liveFingerprint)) {
                throw new SchemaVersionMismatchException(
                        "Shadow schema mismatch for " + className +
                        ": compiled with [" + expectedFingerprint +
                        "] but current schema is [" + liveFingerprint +
                        "]. Recompile the MVEL expression against the updated POJO.");
            }
        }
    }


    public static ShadowSchema fromClass(Class<?> clazz) {
        return CACHE.computeIfAbsent(clazz, ShadowSchema::buildFromClass);
    }

    private static ShadowSchema buildFromClass(Class<?> clazz) {
        Imperfect annotation = clazz.getAnnotation(Imperfect.class);
        if (annotation == null) {
            throw new IllegalArgumentException(
                    "Class " + clazz.getName() + " does not carry @Imperfect — use ShadowSchema.builder() for unannotated types.");
        }

        List<String> props = discoverProperties(clazz);
        List<DimEntry> dims = resolveDimensions(annotation);

        return buildSchema(clazz, props, dims);
    }

    public static Builder builder(Class<?> clazz) {
        return new Builder(clazz);
    }

    private static List<String> discoverProperties(Class<?> clazz) {
        if (clazz.isRecord()) {
            RecordComponent[] components = clazz.getRecordComponents();
            List<String> names = new ArrayList<>(components.length);
            for (RecordComponent rc : components) {
                names.add(rc.getName());
            }
            return names;
        }

        TreeMap<String, Boolean> props = new TreeMap<>();

        for (Method m : clazz.getMethods()) {
            if (Modifier.isStatic(m.getModifiers())) continue;
            if (m.getParameterCount() != 0) continue;
            if (m.getReturnType() == void.class) continue;
            if (m.getDeclaringClass() == Object.class) continue;
            if (OBJECT_METHODS.contains(m.getName())) continue;

            String name = m.getName();
            if (name.startsWith("get") && name.length() > 3) {
                String prop = Character.toLowerCase(name.charAt(3)) + name.substring(4);
                props.putIfAbsent(prop, true);
            } else if (name.startsWith("is") && name.length() > 2 &&
                       (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {
                String prop = Character.toLowerCase(name.charAt(2)) + name.substring(3);
                props.putIfAbsent(prop, true);
            } else {
                props.putIfAbsent(name, true);
            }
        }

        for (Field f : clazz.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            props.putIfAbsent(f.getName(), true);
        }

        // Remove 'shadow' property if Shadowed is implemented
        if (Shadowed.class.isAssignableFrom(clazz)) {
            props.remove("shadow");
        }

        return new ArrayList<>(props.keySet());
    }

    private static List<DimEntry> resolveDimensions(Imperfect annotation) {
        TreeMap<String, Class<?>> dims = new TreeMap<>();

        for (Class<?> dimClass : annotation.dimensions()) {
            ShadowDimension sd = dimClass.getAnnotation(ShadowDimension.class);
            if (sd == null) {
                throw new IllegalArgumentException(
                        "Custom dimension type " + dimClass.getName() +
                        " must carry @ShadowDimension annotation.");
            }
            String tag = sd.value();
            if (dims.containsKey(tag)) {
                throw new IllegalArgumentException(
                        "Duplicate dimension tag '" + tag + "' — declared by both built-in and " + dimClass.getName());
            }
            dims.put(tag, dimClass);
        }

        List<DimEntry> result = new ArrayList<>();
        for (Map.Entry<String, Class<?>> e : dims.entrySet()) {
            result.add(new DimEntry(e.getKey(), e.getValue()));
        }
        return result;
    }

    private static ShadowSchema buildSchema(Class<?> clazz, List<String> props, List<DimEntry> dims) {
        String[] propNames = props.toArray(String[]::new);
        Map<String, Integer> propIndex = new LinkedHashMap<>();
        for (int i = 0; i < propNames.length; i++) {
            propIndex.put(propNames[i], i);
        }

        String[] dimTags = new String[dims.size()];
        Map<String, Integer> dimIndex = new LinkedHashMap<>();
        Class<?>[] dimTypes = new Class<?>[dims.size()];
        for (int i = 0; i < dims.size(); i++) {
            dimTags[i] = dims.get(i).tag;
            dimIndex.put(dims.get(i).tag, i);
            dimTypes[i] = dims.get(i).type;
        }

        ScalarTypeInfo[] scalarInfos = new ScalarTypeInfo[dims.size()];
        for (int i = 0; i < dims.size(); i++) {
            scalarInfos[i] = ScalarTypeInfo.of(dimTypes[i]);
        }

        return new ShadowSchema(clazz, propNames, propIndex, dimTags, dimIndex, dimTypes, scalarInfos);
    }

    private record DimEntry(String tag, Class<?> type) {}

    public static class Builder {
        private final Class<?> clazz;
        private final List<String> properties = new ArrayList<>();
        private final TreeMap<String, Class<?>> dimensions = new TreeMap<>();

        Builder(Class<?> clazz) {
            this.clazz = clazz;
        }

        public Builder property(String name) {
            properties.add(name);
            return this;
        }

        public Builder dimension(String tag, Class<?> type) {
            if (dimensions.containsKey(tag)) {
                throw new IllegalArgumentException(
                        "Duplicate dimension tag '" + tag + "'");
            }
            dimensions.put(tag, type);
            return this;
        }

        public ShadowSchema build() {
            validateProperties();

            List<String> canonicalProps = canonicalPropertyOrder();

            List<DimEntry> dims = new ArrayList<>();
            for (Map.Entry<String, Class<?>> e : dimensions.entrySet()) {
                dims.add(new DimEntry(e.getKey(), e.getValue()));
            }

            return buildSchema(clazz, canonicalProps, dims);
        }

        private void validateProperties() {
            List<String> allProps = discoverProperties(clazz);
            Set<String> validProps = Set.copyOf(allProps);
            for (String p : properties) {
                if (!validProps.contains(p)) {
                    throw new IllegalArgumentException(
                            "Property '" + p + "' not found on " + clazz.getName() +
                            ". Valid properties: " + String.join(", ", allProps));
                }
            }
        }

        private List<String> canonicalPropertyOrder() {
            if (properties.isEmpty()) {
                return discoverProperties(clazz);
            }
            if (clazz.isRecord()) {
                RecordComponent[] components = clazz.getRecordComponents();
                List<String> declared = new ArrayList<>();
                Set<String> requested = Set.copyOf(properties);
                for (RecordComponent rc : components) {
                    if (requested.contains(rc.getName())) {
                        declared.add(rc.getName());
                    }
                }
                return declared;
            }
            List<String> sorted = new ArrayList<>(properties);
            sorted.sort(String::compareTo);
            return sorted;
        }
    }
}
