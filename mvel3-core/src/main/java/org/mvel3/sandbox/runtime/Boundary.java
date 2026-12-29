package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.lang.reflect.Array;
import java.util.AbstractMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.BaseStream;

/**
 * What passes between the host and a script. A collection of the host comes in as a view for reading; a collection of the script goes out as a copy in the classes of the JDK, so that no code of the
 * script runs in the host later.
 *
 * <p>There is one for each evaluation. It gives the same view each time for the same collection.
 */
final class Boundary {

    /** Exact classes whose methods are known to be quick. For any other one the clock is read at each call. */
    private static final Set<Class<?>> FAST = new HashSet<>(Arrays.asList(
            ArrayList.class, LinkedList.class, Arrays.asList(1).getClass(), List.of().getClass(), List.of(1).getClass(), ArrayDeque.class, HashMap.class, LinkedHashMap.class, TreeMap.class,
            ConcurrentHashMap.class, Map.of().getClass(), Map.of(1, 1).getClass(), HashSet.class, LinkedHashSet.class, TreeSet.class, Set.of().getClass(), Set.of(1).getClass()));

    /** What {@link #enter} has to do with an object, by its class. */
    private enum Kind {AS_IT_IS, OURS, LIST, LINKED_LIST, SET, DEQUE, COLLECTION, MAP, ENTRY, OPTIONAL, ARRAY, ITERATOR, STREAM}

    private static final ClassValue<Kind> KIND = new ClassValue<>() {
        @Override
        protected Kind computeValue(Class<?> type) {
            if (ScriptValue.class.isAssignableFrom(type)) {return Kind.OURS;}
            boolean isDeque = Deque.class.isAssignableFrom(type);
            if (List.class.isAssignableFrom(type)) {return isDeque ? Kind.LINKED_LIST : Kind.LIST;}
            if (Set.class.isAssignableFrom(type)) {return Kind.SET;}
            if (isDeque) {return Kind.DEQUE;}
            if (Collection.class.isAssignableFrom(type)) {return Kind.COLLECTION;}
            if (Map.class.isAssignableFrom(type)) {return Kind.MAP;}
            if (Map.Entry.class.isAssignableFrom(type)) {return Kind.ENTRY;}
            if (Iterator.class.isAssignableFrom(type)) {return Kind.ITERATOR;}
            if (BaseStream.class.isAssignableFrom(type)) {return Kind.STREAM;}
            if (type == Optional.class) {return Kind.OPTIONAL;}
            return type.isArray() ? Kind.ARRAY : Kind.AS_IT_IS;
        }
    };

    final Values values;
    final Meter  meter;

    private final int                  maxDepth;
    private final Map<Object, Object>  views           = new IdentityHashMap<>();
    private final Map<Object, Object>  viewsToChange   = new IdentityHashMap<>();

    /** @param maxDepth how deep collections can be nested in what leaves */
    Boundary(Values values, int maxDepth) {
        this.values   = values;
        this.meter    = values.meter;
        this.maxDepth = maxDepth;
    }

    /** A script gets a copy of each array, so what it wrote there is lost if that is not stored. */
    static boolean holdsArray(Object entered) {
        if (entered instanceof Optional<?> optional) {return optional.isPresent() && holdsArray(optional.get());}
        if (entered instanceof ScriptEntry.Fixed<?, ?> entry) {return holdsArray(entry.key) || holdsArray(entry.value);}
        return entered != null && entered.getClass().isArray();
    }

    static boolean isFast(Object host) {
        return FAST.contains(host.getClass());
    }

    // In

    /** What a script gets for something of the host. */
    Object enter(Object object) {
        if (object == null) {return null;}
        Kind kind = KIND.get(object.getClass());
        switch (kind) {
            case AS_IT_IS:
                return object;
            case OURS:
                if (((ScriptValue) object).session() != values) {throw new SecurityException("A collection of another evaluation");}
                return object;
            case ENTRY:
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) object;
                return nested(() -> new ScriptEntry.Fixed<>(values, enter(entry.getKey()), enter(entry.getValue())));
            case OPTIONAL:
                Optional<?> optional = (Optional<?>) object;
                return optional.isEmpty() ? optional : nested(() -> {
                    meter.object(1);
                    return Optional.of(enter(optional.get()));
                });
            case ITERATOR:
                if (object instanceof ScriptIterator<?> ours) {
                    if (ours.meter() != meter) {throw new SecurityException("An iterator of another evaluation");}
                    return object;
                }
                return new HostCollection.Items<>(this, (Iterator<?>) object, false);
            case STREAM:
                if (object instanceof AnyStream<?, ?> ours) {
                    if (ours.pipe.values != values) {throw new SecurityException("A stream of another evaluation");}
                    return object;
                }
                meter.object(40); // one for the host as well
                return ScriptStreams.of(this, (BaseStream<?, ?>) object);
            case ARRAY:
                return nested(() -> copy(object, this::enter));
            default:
                return views.computeIfAbsent(object, host -> {
                    meter.object(6);
                    return view(kind, host);
                });
        }
    }

    /** What a script gets for a collection of the host that the policy lets it change. What is in the collection is for reading all the same. */
    Object enterToChange(Object object) {
        if (object == null) {return null;}
        Object reading = enter(object);
        if (reading == object) {return object;}
        Object known = viewsToChange.get(object);
        if (known != null) {return known;}
        meter.object(6);
        Object view;
        switch (KIND.get(object.getClass())) {
            case LIST: view = new ChangingHostList<>(this, ScriptMap.cast(object), (HostList<?>) reading); break;
            case LINKED_LIST: view = new ChangingHostList.Linked<>(this, ScriptMap.cast(object), (HostList<?>) reading); break;
            case SET: view = new HostSet<>(this, ScriptMap.cast(object), (HostSet<?>) reading); break;
            case MAP: view = new HostTable.OfMap<>(this, ScriptMap.cast(object), (HostTable<?, ?>) reading); break;
            default: throw new SecurityException("A script can only change a List, Set or Map of the application, not a " + object.getClass().getName());
        }
        viewsToChange.put(object, view);
        return view;
    }

    private Object view(Kind kind, Object host) {
        switch (kind) {
            case LIST: return new HostList<>(this, (List<?>) host);
            case LINKED_LIST: return new HostEnds.OfList<>(this, (List<?>) host);
            case SET: return new HostSet<>(this, ScriptMap.cast(host), null);
            case DEQUE: return new HostEnds.OfDeque<>(this, (Deque<?>) host);
            case MAP: return new HostTable.OfMap<>(this, ScriptMap.cast(host), null);
            default: return new HostCollection<>(this, (Collection<?>) host);
        }
    }

    private <T> T nested(java.util.function.Supplier<T> code) {
        meter.step();
        meter.enter();
        try {
            return code.get();
        } finally {
            meter.exit();
        }
    }

    /** An array of the same class, with the elements changed by the function. */
    private Object copy(Object array, java.util.function.UnaryOperator<Object> each) {
        int length = Array.getLength(array);
        meter.object(length);
        Class<?> type = array.getClass().getComponentType();
        if (type.isPrimitive() || type == String.class) {
            meter.bulk(length);
            Object result = Array.newInstance(type, length);
            System.arraycopy(array, 0, result, 0, length);
            return result;
        }
        meter.steps(length);
        Object[] result = (Object[]) Array.newInstance(type, length);
        for (int i = 0; i < length; i++) {
            Object element = each.apply(((Object[]) array)[i]);
            if (element != null && !type.isInstance(element)) {throw new SecurityException("An array of " + type.getName() + " cannot pass between the application and a script. Use a list");}
            result[i] = element;
        }
        return result;
    }

    // Out

    /** What becomes of a view for reading. */
    private enum To {
        /** The host gets back its own collection. */
        RESULT,
        /** It gets a view that cannot be changed, nor can what is in it. */
        ARGUMENT,
        /** It gets a copy. Otherwise a script could read the same collection from the new place, where it can perhaps be changed. */
        STORE,
        /** Only for looking something up. */
        KEY
    }

    /** What an evaluation gives. */
    Object result(Object object) {
        return leave(object, To.RESULT, Object.class, 0);
    }

    /** What a script passes to a member of the host, or gives back to it from a lambda. */
    Object argument(Object object, Class<?> type) {
        return leave(object, To.ARGUMENT, type, 0);
    }

    /** What a script writes to a field, a setter, a variable or a collection of the host. */
    Object store(Object object, Class<?> type) {
        return leave(object, To.STORE, type, 0);
    }

    /** What a collection of the host is asked for. */
    Object key(Object object) {
        return leave(object, To.KEY, Object.class, 0);
    }

    private Object leave(Object object, To to, Class<?> type, int depth) {
        if (Values.isPlain(object)) {return object;}
        meter.step();
        if (object instanceof ScriptValue value && value.session() != values) {throw new SecurityException("A collection of another evaluation");}
        if (object instanceof HostView view && !view.isPart()) {
            if (to == To.RESULT || to != To.KEY && view.isForChanging() && type.isInstance(view.host())) {return view.host();}
            if (to == To.ARGUMENT) {
                Object readOnly = ReadOnly.of(view.host());
                if (type.isInstance(readOnly)) {
                    meter.object(2);
                    return readOnly;
                }
            }
        }
        boolean isArray = object.getClass().isArray();
        if (!isArray && !(object instanceof ScriptValue) && !(object instanceof Optional)) {return leaveObject(object, to);}
        if (depth >= maxDepth) {throw meter.over(Limit.DEPTH);}
        meter.enter();
        try {
            java.util.function.UnaryOperator<Object> inner = part -> leave(part, to, Object.class, depth + 1);
            Object copy;
            if (isArray) {
                copy = copy(object, inner);
            } else if (object instanceof Optional<?> optional) {
                meter.object(1);
                copy = optional.map(inner);
            } else if (object instanceof ScriptMap<?, ?> map) {
                copy = copyMap(map, inner);
            } else if (object instanceof ScriptEntry<?, ?> entry) {
                meter.object(2);
                copy = new AbstractMap.SimpleImmutableEntry<>(inner.apply(entry.key), inner.apply(entry.value()));
            } else {
                copy = copyCollection((ScriptCollection<?>) object, inner);
            }
            if (to == To.KEY && object instanceof HostView view && !view.isPart()) {return view.host();} // what is in it is checked now
            if (!type.isInstance(copy)) {throw new SecurityException("A copy of this collection is a " + copy.getClass().getName() + ", but the application wants a " + type.getName());}
            return copy;
        } finally {
            meter.exit();
        }
    }

    private Object leaveObject(Object object, To to) {
        if (object instanceof ScriptIterator) {throw new SecurityException("An iterator cannot be given to the application");}
        if (object instanceof BaseStream || object instanceof ScriptCollector || object instanceof ScriptCollectors.Group) {throw new SecurityException("A stream, a collector or an unfinished group cannot be given to the application. Collect the elements");}
        if (to != To.KEY) {return values.others.leave(object);}
        values.others.checkKey(object);
        return object;
    }

    private Object copyCollection(ScriptCollection<?> collection, java.util.function.UnaryOperator<Object> inner) {
        boolean isSet = collection instanceof Set;
        boolean isOfHost = collection instanceof MapPart<?> part && part.map instanceof HostTable;
        if (isSet && !isOfHost) {checkKeys(collection.elements(), false);}
        Object[] elements = collection.elements();
        meter.object(elements.length * (isSet ? 9L : 1L));
        meter.steps(elements.length);
        for (int i = 0; i < elements.length; i++) {elements[i] = inner.apply(elements[i]);}
        if (collection instanceof Deque) {return collection instanceof List ? new LinkedList<>(Arrays.asList(elements)) : new ArrayDeque<>(Arrays.asList(elements));}
        if (!isSet) {
            List<Object> list = new ArrayList<>(Arrays.asList(elements));
            return collection instanceof FixedList ? Collections.unmodifiableList(list) : list;
        }
        Set<Object> set = collection instanceof HostView view && view.host() instanceof SortedSet<?> sorted ? new TreeSet<>(ScriptMap.<java.util.Comparator<Object>>cast(sorted.comparator()))
                                                                                                            : new LinkedHashSet<>();
        Collections.addAll(set, elements);
        checkSize(set.size(), elements.length);
        return collection instanceof KeySet.Fixed ? Collections.unmodifiableSet(set) : set;
    }

    private Object copyMap(ScriptMap<?, ?> map, java.util.function.UnaryOperator<Object> inner) {
        boolean isNatural = map instanceof ScriptTreeMap<?, ?> tree && tree.isNatural();
        if (!(map instanceof HostView)) {checkKeys(((MapPart<?>) map.keySet()).elements(), isNatural);}
        Map<Object, Object> copy = new LinkedHashMap<>();
        if (isNatural) {copy = new TreeMap<>();}
        if (map instanceof HostView view && view.host() instanceof SortedMap<?, ?> sorted) {copy = new TreeMap<>(ScriptMap.<java.util.Comparator<Object>>cast(sorted.comparator()));}
        int size = 0;
        for (Iterator<? extends ScriptMap.Node<?, ?>> all = map.nodes(); all.hasNext(); size++) {
            ScriptMap.Node<?, ?> node = all.next();
            meter.steps(2);
            meter.object(9);
            copy.put(inner.apply(node.key), inner.apply(node.value));
        }
        checkSize(copy.size(), size);
        return map instanceof FixedMap ? Collections.unmodifiableMap(copy) : copy;
    }

    /**
     * Puts keys of the script into a table of ours, before the JDK gets them. That charges for equal hashes and asks whether hashCode and equals are granted. A key can have changed since it was put in, and one in
     * a map with a comparator was never hashed.
     */
    private void checkKeys(Object[] keys, boolean isNatural) {
        ScriptMap<Object, Object> table = isNatural ? new ScriptTreeMap<>(values, null) : new ScriptHashMap<>(values);
        for (Object key : keys) {
            table.put(key, Boolean.TRUE);
        }
        checkSize(table.count(), keys.length);
    }

    private static void checkSize(int size, int expected) {
        if (size != expected) {throw new IllegalStateException("Two keys or elements of a map or set are equal by now, so it cannot be copied");}
    }
}
