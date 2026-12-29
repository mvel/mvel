package org.mvel3.sandbox;

import org.mvel3.sandbox.MemberDescription.Kind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * All types that a script can use under a policy, by their binary names. Names, members and overloads are looked up here and never in a
 * class: what is not here does not exist for the script.
 */
public final class TypeDescriptions {

    private final SortedMap<String, TypeDescription> types;

    TypeDescriptions(Collection<TypeDescription> types) {
        SortedMap<String, TypeDescription> byName = new TreeMap<>();
        for (TypeDescription type : types) {byName.put(type.name(), type);}
        this.types = Collections.unmodifiableSortedMap(byName);
    }

    /** The types in the order of their names. */
    public Collection<TypeDescription> all() {
        return types.values();
    }

    /** The type, which may be one that is only mentioned: see {@link TypeDescription.Flag#NAMEABLE}. */
    public Optional<TypeDescription> type(String name) {
        return Optional.ofNullable(types.get(name));
    }

    /** What reads the property of the type or of one of its supertypes. */
    public Optional<MemberDescription> property(String type, String name) {
        return members(type, Kind.READ, name).stream().findFirst();
    }

    /** What assigns to the property of the type or of one of its supertypes. */
    public Optional<MemberDescription> writer(String type, String name) {
        return members(type, Kind.WRITE, name).stream().findFirst();
    }

    /** The methods with that name, of the type and its supertypes. */
    public List<MemberDescription> methods(String type, String name) {
        return members(type, Kind.METHOD, name);
    }

    public Optional<MemberDescription> constant(String type, String name) {
        return members(type, Kind.CONSTANT, name).stream().findFirst();
    }

    /** The constructors of the type. They are not inherited. */
    public List<MemberDescription> constructors(String type) {
        return type(type).stream().flatMap(t -> t.members().stream()).filter(m -> m.kind() == Kind.CONSTRUCTOR).toList();
    }

    private List<MemberDescription> members(String type, Kind kind, String name) {
        return members(type, m -> m.kind() == kind && m.name().equals(name));
    }

    /**
     * The members of the type and its supertypes, the nearest first. A member of a type hides those of its supertypes that are called in the same way.
     */
    private List<MemberDescription> members(String start, Predicate<MemberDescription> filter) {
        TypeDescription first = types.get(start);
        if (first == null) {return List.of();}
        // A type of VALUES has the members of its supertypes already, without those that it refuses
        if (first.has(TypeDescription.Flag.VALUE)) {return first.members().stream().filter(filter).toList();}
        List<MemberDescription> found = new ArrayList<>();
        for (MemberDescription member : allMembers(first, filter)) {
            if (found.stream().noneMatch(member::sameCall)) {found.add(member);}
        }
        return List.copyOf(found);
    }

    /** All members that are not hidden. There can be two with the same call, from supertypes that have nothing to do with each other. */
    private List<MemberDescription> allMembers(TypeDescription first, Predicate<MemberDescription> filter) {
        List<MemberDescription> all = new ArrayList<>();
        for (TypeDescription type : hierarchy(first)) {
            for (MemberDescription member : type.members()) {
                if (filter.test(member) && (type == first || isInherited(type, member))) {all.add(member);}
            }
        }
        return all.stream()
                  .filter(m -> all.stream().noneMatch(n -> n.sameCall(m) && !n.owner().equals(m.owner())
                                                           && hierarchy(types.get(n.owner())).contains(types.get(m.owner()))))
                  .toList();
    }

    /** The type and its supertypes, the nearest first. A type of the host gets nothing from VALUES: OrderLines extends ArrayList has no clear(). */
    private Set<TypeDescription> hierarchy(TypeDescription start) {
        Set<TypeDescription>   result = new LinkedHashSet<>();
        Deque<TypeDescription> queue  = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            TypeDescription type = queue.remove();
            if (type.has(TypeDescription.Flag.VALUE) || !result.add(type)) {continue;}
            type.supertypes().stream().map(types::get).filter(Objects::nonNull).forEach(queue::add);
        }
        return result;
    }

    /** Constructors are not inherited, nor are static methods of an interface, but its constants are. */
    private static boolean isInherited(TypeDescription owner, MemberDescription member) {
        return member.kind() != Kind.CONSTRUCTOR
               && !(member.kind() == Kind.METHOD && member.has(MemberDescription.Flag.STATIC) && owner.kind() == TypeDescription.Kind.INTERFACE);
    }

    /** The members that the type gets from its supertypes. */
    List<MemberDescription> inherited(TypeDescription type) {
        return allMembers(type, m -> true).stream().filter(m -> !m.owner().equals(type.name())).toList();
    }

    /** Members that a type gets from two supertypes with two meanings. One method that both declare has only one, as the object decides. */
    List<String> conflicts() {
        List<String> result = new ArrayList<>();
        for (TypeDescription type : types.values()) {
            if (type.has(TypeDescription.Flag.VALUE)) {continue;}
            List<MemberDescription> all = allMembers(type, m -> m.kind() != Kind.CONSTRUCTOR);
            for (int i = 0; i < all.size(); i++) {
                for (MemberDescription other : all.subList(i + 1, all.size())) {
                    if (all.get(i).sameCall(other) && !sameMeaning(all.get(i), other)) {
                        result.add(type.name() + ": '" + other.name() + "' has two meanings, from " + all.get(i).owner() + " and " + other.owner()
                                   + ". Grant it for " + type.name() + " as well");
                    }
                }
            }
        }
        return result;
    }

    private static boolean sameMeaning(MemberDescription a, MemberDescription b) {
        boolean field = a.has(MemberDescription.Flag.FIELD) || b.has(MemberDescription.Flag.FIELD);
        return a.javaName().equals(b.javaName()) && a.flags().contains(MemberDescription.Flag.MUTABLE) == b.flags().contains(MemberDescription.Flag.MUTABLE)
               && (field ? a.flags().equals(b.flags()) && a.declaredBy().equals(b.declaredBy()) : parameters(a).equals(parameters(b)));
    }

    /** The real types: save(ArrayList) and save(LinkedList) are both described as save(List). The result may differ, as an override can narrow it. */
    private static String parameters(MemberDescription method) {
        return method.descriptor().substring(0, method.descriptor().indexOf(')'));
    }
}
