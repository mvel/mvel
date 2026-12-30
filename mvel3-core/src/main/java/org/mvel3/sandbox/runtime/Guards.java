package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.Charge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.BaseStream;

/**
 * What a script calls for each member that {@code SandboxPolicy.VALUES} allows. This is the only place that says so: the compiler asks it, and so do the tests that nothing is missing.
 */
public final class Guards {

    public enum Kind {
        /** The object charges itself: it is one of ours or of the script. */
        OURS,
        /** The static method {@link Guard#replacement} is called. Its parameters are the {@link Values}, what the member was called on unless that is static, and the arguments. */
        REPLACED,
        /** The member itself is called, and charged with {@link Guard#steps} and {@link Guard#bytes}. */
        AS_IT_IS
    }

    /**
     * @param replacement      null unless the kind is {@code REPLACED}
     * @param isReceiverChecked whether what the member is called on has to pass {@link ScriptObjects#receiver}
     * @param checkedArguments  the arguments that have to pass {@link ScriptObjects#value}, as the JDK calls something on them
     * @param steps             what the caller has to charge before the call. 0 unless the kind is {@code AS_IT_IS}: all others charge themselves
     * @param bytes             the memory to charge, as much as the result can take. What Java makes and drops on the way is up to 1.5 kB with dates; the steps limit that
     */
    public record Guard(Kind kind, Method replacement, boolean isReceiverChecked, Set<Integer> checkedArguments, int steps, int bytes) {}

    private static final List<Class<?>> CLASSES = List.of(ScriptCollections.class, ScriptComparators.class, ScriptObjects.class, ScriptFunctions.class, ScriptErrors.class, ScriptTexts.class, ScriptNumbers.class, ScriptDates.class, ScriptArrays.class, ScriptStreams.class, ScriptCollectors.class);

    /** Types whose static methods keep their names, as no two are the same. */
    private static final Set<Class<?>> WITHOUT_PREFIX = Set.of(Collections.class, Comparator.class);

    /** They work the same way on any object. */
    private static final Set<String> OF_ANY_OBJECT = Set.of("equals", "hashCode", "toString", "compareTo");

    private static final Map<String, List<Method>> BY_NAME = new HashMap<>();

    static {
        for (Class<?> type : CLASSES) {
            for (Method method : type.getDeclaredMethods()) {
                if (Modifier.isPublic(method.getModifiers()) && method.getParameterCount() > 0 && method.getParameterTypes()[0] == Values.class) {
                    BY_NAME.computeIfAbsent(method.getName(), n -> new ArrayList<>()).add(method);
                }
            }
        }
    }

    private Guards() {}

    /**
     * @param charge as {@code values.txt} says. Only a {@code DIRECT} or {@code SLOW} member may be called as it is
     * @throws IllegalStateException if it is not, and nothing stands for it
     */
    public static Guard of(Member member, Charge charge) {
        boolean  isDirect   = charge == Charge.DIRECT || charge == Charge.SLOW;
        Class<?> type       = member.getDeclaringClass();
        boolean  isInstance = member instanceof Method && !Modifier.isStatic(member.getModifiers());
        if (isInstance && isOurs(type, (Method) member)) {return new Guard(Kind.OURS, null, true, Set.of(), 0, 0);}
        Method replacement = isDirect && isInstance && OF_ANY_OBJECT.contains(member.getName()) ? null : replacementOf(member, isInstance);
        if (isDirect && isInstance && replacement != null && replacement.getParameterTypes()[1] != type) {replacement = null;} // meant for others, as Number is not meant for Integer
        if (replacement != null) {return new Guard(Kind.REPLACED, replacement, false, Set.of(), 0, 0);}
        if (!isDirect) {throw new IllegalStateException("Nothing charges for " + member);}
        Set<Integer> checked = Set.of();
        if (member instanceof Executable executable) {
            Class<?>[]    parameters = executable.getParameterTypes();
            List<Integer> open       = new ArrayList<>();
            for (int i = 0; i < parameters.length; i++) {
                if (parameters[i] != Object.class && isOpen(parameters[i])) {open.add(i);}
            }
            checked = Set.copyOf(open);
        }
        return new Guard(Kind.AS_IT_IS, null, isInstance && isOpen(type), checked, charge == Charge.SLOW ? 2 : 1, bytesOf(member));
    }

    /** The largest results are a printed date with its zone and a {@code ZonedDateTime} with all its parts. */
    private static int bytesOf(Member member) {
        if (member instanceof Constructor) {return member.getDeclaringClass() == Object.class ? 16 : 128;}
        if (!(member instanceof Method method)) {return 0;}
        Class<?> result = method.getReturnType();
        if (result.isPrimitive() || result.isEnum() || result == Object.class || result == Boolean.class) {return 0;}
        return Number.class.isAssignableFrom(result) && result.getPackage() == Object.class.getPackage() || result == Character.class ? 24 : 128;
    }

    private static boolean isOurs(Class<?> type, Method method) {
        if (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type) || type == Map.Entry.class || type == Iterator.class || type == Iterable.class || BaseStream.class.isAssignableFrom(type)) {return true;}
        return type.isInterface() && Modifier.isAbstract(method.getModifiers()) && !OF_ANY_OBJECT.contains(method.getName())
               && (type.getPackage() == java.util.function.Function.class.getPackage() || type.getPackage() == BaseStream.class.getPackage() || type == Comparator.class || type == Runnable.class);
    }

    /** Whether a class of the host can stand behind a type. */
    private static boolean isOpen(Class<?> type) {
        if (type.isArray()) {return isOpen(type.getComponentType());}
        return !type.isPrimitive() && !Modifier.isFinal(type.getModifiers()) && !type.isEnum() && type != Enum.class;
    }

    private static Method replacementOf(Member member, boolean isInstance) {
        List<Class<?>> parameters = new ArrayList<>(List.of(Values.class));
        if (isInstance) {parameters.add(member.getDeclaringClass());}
        if (member instanceof Executable executable) {parameters.addAll(argumentsOf(executable));}
        boolean isOfAnyObject = isInstance && OF_ANY_OBJECT.contains(member.getName()) && parameters.size() == (member.getName().equals("equals") || member.getName().equals("compareTo") ? 3 : 2);
        if (isOfAnyObject) {
            Collections.fill(parameters.subList(1, parameters.size()), Object.class);
        }
        List<Method> found = new ArrayList<>();
        for (Method method : BY_NAME.getOrDefault(nameOf(member, isInstance), List.of())) {
            if (matches(method.getParameterTypes(), parameters, isInstance)) {found.add(method);}
        }
        if (found.size() > 1) {throw new IllegalStateException("More than one method stands for " + member + ": " + found);}
        return found.isEmpty() ? null : found.get(0);
    }

    /** {@code List.of(a, b)} and the like become one method that takes an array. */
    private static List<Class<?>> argumentsOf(Executable executable) {
        Class<?> type = executable.getDeclaringClass();
        if (type.isInterface() && (Collection.class.isAssignableFrom(type) || type == Map.class) && (executable.getName().equals("of") || executable.getName().equals("ofEntries"))) {
            return List.of(Object[].class);
        }
        return Arrays.asList(executable.getParameterTypes());
    }

    /** What a member is called on can have a wider type, such as {@code Number}. */
    private static boolean matches(Class<?>[] ours, List<Class<?>> parameters, boolean isInstance) {
        if (ours.length != parameters.size()) {return false;}
        for (int i = 1; i < ours.length; i++) {
            if (isInstance && i == 1 ? !ours[i].isAssignableFrom(parameters.get(i)) : ours[i] != parameters.get(i)) {return false;}
        }
        return true;
    }

    /** An instance member keeps its name. Others get their type in front: {@code localDateParse}, {@code newArrayList}. */
    private static String nameOf(Member member, boolean isInstance) {
        Class<?> type = member.getDeclaringClass();
        String   name = member.getName();
        if (member instanceof Constructor) {return "new" + type.getSimpleName();}
        if (isInstance || WITHOUT_PREFIX.contains(type) || name.startsWith("comparingBy") || type == Arrays.class && name.equals("asList")) {return name;}
        if (member instanceof Field && name.equals("CASE_INSENSITIVE_ORDER")) {return "stringCaseInsensitiveOrder";}
        String prefix = type.getSimpleName();
        prefix = prefix.equals(prefix.toUpperCase(java.util.Locale.ROOT)) ? prefix.toLowerCase(java.util.Locale.ROOT) : Character.toLowerCase(prefix.charAt(0)) + prefix.substring(1);
        return prefix + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
