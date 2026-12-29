package org.mvel3.sandbox;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.runtime.ScriptCollections;
import org.mvel3.sandbox.runtime.ScriptComparators;
import org.mvel3.sandbox.runtime.Values;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** For each member of a collection that values.txt allows there is one that charges. */
class ScriptCollectionsCompleteTest {

    private static final String RUNTIME = "org.mvel3.sandbox.runtime.";

    /** The types, with what their static methods start with in our classes. */
    private static final Map<Class<?>, String> STATIC = Map.of(List.class, "list", Set.class, "set", Map.class, "map", Map.Entry.class, "entry", Collections.class, "", Comparator.class, "", Arrays.class, "");

    private static final List<Class<?>> MADE = List.of(ArrayList.class, ArrayDeque.class, HashSet.class, LinkedHashSet.class, HashMap.class, LinkedHashMap.class, TreeMap.class);

    private static final Map<Class<?>, String> CLASSES = Map.of(ArrayList.class, "ScriptArrayList", ArrayDeque.class, "ScriptDeque", HashSet.class, "ScriptHashSet", LinkedHashSet.class, "ScriptLinkedHashSet",
                                                                HashMap.class, "ScriptHashMap", LinkedHashMap.class, "ScriptLinkedHashMap", TreeMap.class, "ScriptTreeMap");

    private static List<Member> allowed(Class<?> type) {
        ValuesList.Entry entry = ValuesList.get().entries().stream().filter(e -> e.type == type).findFirst().orElseThrow();
        return List.copyOf(entry.members.values());
    }

    @Test
    void eachStaticMethodAndConstructorIsThere() {
        List<String> missing = new ArrayList<>();
        int          found   = 0;
        List<Class<?>> types = new ArrayList<>(MADE);
        STATIC.keySet().stream().filter(t -> !types.contains(t)).forEach(types::add);
        for (Class<?> type : types) {
            for (Member member : allowed(type)) {
                String     name;
                Class<?>[] parameters;
                if (member instanceof Constructor<?> constructor) {
                    name       = "new" + type.getSimpleName();
                    parameters = constructor.getParameterTypes();
                } else if (member instanceof Method method && Modifier.isStatic(method.getModifiers())) {
                    String prefix = method.getName().startsWith("comparingBy") ? "" : STATIC.get(type);
                    name       = prefix.isEmpty() ? method.getName() : prefix + Character.toUpperCase(method.getName().charAt(0)) + method.getName().substring(1);
                    parameters = method.getParameterTypes();
                    if (type == Arrays.class && !method.getName().equals("asList")) {continue;} // arrays come with their own step
                    if (method.getName().equals("of") || method.getName().equals("ofEntries")) {parameters = new Class<?>[] {Object[].class};}
                } else {
                    continue;
                }
                if (isThere(name, parameters)) {found++;} else {missing.add(type.getSimpleName() + " " + name + Arrays.toString(parameters));}
            }
        }
        assertThat(missing).isEmpty();
        assertThat(found).isGreaterThan(80);
    }

    /** Those of the JDK give comparators of the JDK. */
    @Test
    void eachMethodOfAComparatorIsThere() {
        List<String> missing = new ArrayList<>();
        for (Member member : allowed(Comparator.class)) {
            if (!(member instanceof Method method) || Modifier.isStatic(method.getModifiers()) || Modifier.isAbstract(method.getModifiers())) {continue;}
            List<Class<?>> parameters = new ArrayList<>(List.of(Comparator.class));
            parameters.addAll(List.of(method.getParameterTypes()));
            if (!isThere(method.getName(), parameters.toArray(Class<?>[]::new))) {missing.add(method.toString());}
        }
        assertThat(missing).isEmpty();
    }

    private static boolean isThere(String name, Class<?>... parameters) {
        Class<?>[] all = new Class<?>[parameters.length + 1];
        all[0] = Values.class;
        System.arraycopy(parameters, 0, all, 1, parameters.length);
        for (Class<?> ours : List.of(ScriptCollections.class, ScriptComparators.class)) {
            try {
                ours.getMethod(name, all);
                return true;
            } catch (NoSuchMethodException e) {
                // perhaps in the other one
            }
        }
        return false;
    }

    /** A default method of the JDK would work, but charge too little or run code of the script at a bad moment. */
    @Test
    void noClassUsesADefaultMethodOfTheJdk() throws Exception {
        List<String> inherited = new ArrayList<>();
        int          checked   = 0;
        for (Class<?> ours : classes()) {
            for (ValuesList.Entry entry : ValuesList.get().entries()) {
                if (entry.type == Iterator.class && !ours.getSuperclass().getSimpleName().equals("ScriptIterator")) {continue;} // only used inside
                if (!entry.type.isAssignableFrom(ours) || !entry.type.isInterface() || entry.type == Comparator.class) {continue;}
                for (Member member : entry.members.values()) {
                    if (!(member instanceof Method method) || Modifier.isStatic(method.getModifiers())) {continue;}
                    checked++;
                    Class<?> by = ours.getMethod(method.getName(), method.getParameterTypes()).getDeclaringClass();
                    if (!by.getName().startsWith(RUNTIME)) {inherited.add(ours.getSimpleName() + ": " + method);}
                }
            }
        }
        for (Class<?> type : MADE) {
            Class<?> ours = Class.forName(RUNTIME + CLASSES.get(type));
            for (Member member : allowed(type)) {
                if (!(member instanceof Method method) || Modifier.isStatic(method.getModifiers())) {continue;}
                checked++;
                try {
                    if (!ours.getMethod(method.getName(), method.getParameterTypes()).getDeclaringClass().getName().startsWith(RUNTIME)) {inherited.add(ours.getSimpleName() + ": " + method);}
                } catch (NoSuchMethodException e) {
                    inherited.add(ours.getSimpleName() + " has no " + method);
                }
            }
        }
        assertThat(inherited).isEmpty();
        assertThat(checked).isGreaterThan(500);
    }

    /** All that a script can get in its hands: not those of {@code ReadOnly}, which are for the host. */
    private static List<Class<?>> classes() throws IOException, URISyntaxException, ClassNotFoundException {
        Path           folder = Path.of(ScriptCollections.class.getProtectionDomain().getCodeSource().getLocation().toURI()).resolve("org/mvel3/sandbox/runtime");
        List<Class<?>> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.sorted().toList()) {
                String   name = file.getFileName().toString();
                Class<?> type = Class.forName(RUNTIME + name.substring(0, name.length() - ".class".length()));
                if (!name.startsWith("ReadOnly") && !type.isInterface() && !type.isEnum() && !Modifier.isAbstract(type.getModifiers())) {result.add(type);}
            }
        }
        return result;
    }
}
