package org.mvel3.sandbox;

import org.mvel3.sandbox.MemberDescription.Kind;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The members of the JDK that {@link SandboxPolicy#VALUES} grants, as written in {@code values.txt}. A member that is not in the file is refused,
 * so a new method of a later JDK is too.
 */
final class ValuesList {

    private static final String FILE = "values.txt";
    private static final String REST = "everything else";

    /** Reads the file when it is first needed. */
    private static final class Holder {
        static final ValuesList LIST = new ValuesList(readFile());
    }

    /** One member of the file. {@code charge} is null if it is refused. */
    record Decision(String signature, Charge charge, int line) {}

    /** What the file says about one type. */
    static final class Entry {
        final Class<?>              type;
        /** The types that share the lines of this one. */
        final List<Entry>           group;
        final Map<String, Decision> decisions = new LinkedHashMap<>();
        final Map<String, Member>   members   = new LinkedHashMap<>();
        boolean implementable;
        boolean restRefused;

        Entry(Class<?> type, List<Entry> group) {
            this.type  = type;
            this.group = group;
        }

        /** Whether the file says yes or no to the member, by its signature or, for a refusal, by its name. */
        boolean decides(String signature) {
            return restRefused || decisions.containsKey(signature) || decisions.containsKey(nameOf(signature));
        }
    }

    private final String               text;
    private final Map<Class<?>, Entry> entries = new LinkedHashMap<>();
    private final Set<Class<?>>        closed  = new HashSet<>();
    private       Descriptions         descriptions;

    ValuesList(String text) {
        this.text = text.replace("\r\n", "\n");
        parse();
        entries.values().forEach(this::resolve);
        entries.keySet().forEach(this::addSupertypes);
    }

    static ValuesList get() {
        return Holder.LIST;
    }

    private static String readFile() {
        try (InputStream in = ValuesList.class.getResourceAsStream(FILE)) {
            if (in == null) {throw new IllegalStateException(FILE + " is missing");}
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The file, with the same line ends on each system. */
    String text() {
        return text;
    }

    Collection<Entry> entries() {
        return entries.values();
    }

    /** Whether the type is in the list or a supertype of one that is. A grant of its members would work on values, and not be charged. */
    boolean covers(Class<?> type) {
        return closed.contains(type);
    }

    // -- the file

    private void parse() {
        List<Entry> group  = List.of();
        String      word   = null;
        boolean     reason = false;
        int         number = 0;
        for (String line : text.split("\n")) {
            number++;
            if (line.isBlank() || line.startsWith("#")) {continue;}
            if (line.startsWith("type ")) {
                group = new ArrayList<>();
                for (String name : line.substring(5).trim().split(" +")) {
                    Entry entry = new Entry(typeOf(name, number), group);
                    if (entries.put(entry.type, entry) != null) {throw wrong(number, "the type is there twice");}
                    group.add(entry);
                }
                word = null;
                continue;
            }
            if (group.isEmpty() || !line.startsWith("  ")) {throw wrong(number, "expected 'type'");}
            String rest = line.trim();
            if (line.charAt(2) != ' ') {
                String[] parts = rest.split(" +", 2);
                word   = parts[0];
                rest   = parts.length == 1 ? "" : parts[1];
                reason = false;
            } else if (word == null) {
                throw wrong(number, "expected a word such as 'direct'");
            }
            if (reason) {continue;}
            int dashes = (rest + " ").indexOf("-- ");
            if (dashes >= 0) {
                rest   = rest.substring(0, dashes).trim();
                reason = true;
            }
            for (Entry entry : group) {add(entry, word, rest, number);}
        }
    }

    private static void add(Entry entry, String word, String members, int number) {
        if (word.equals("implement")) {
            if (!members.isEmpty()) {throw wrong(number, "'implement' stands alone");}
            entry.implementable = true;
            return;
        }
        Charge charge = word.equals("refused") ? null : chargeOf(word, number);
        if (charge == null && members.equals(REST)) {
            entry.restRefused = true;
            return;
        }
        if (members.isEmpty()) {return;}
        for (String member : members.split(" +")) {
            if (entry.decisions.put(member, new Decision(member, charge, number)) != null) {
                throw wrong(number, member + " is there twice");
            }
        }
    }

    private static Charge chargeOf(String word, int number) {
        for (Charge charge : Charge.values()) {
            if (charge != Charge.HOST && charge.word().equals(word)) {return charge;}
        }
        throw wrong(number, "unknown word '" + word + "'");
    }

    private static Class<?> typeOf(String name, int number) {
        try {
            return Class.forName(name, false, null);
        } catch (ClassNotFoundException e) {
            throw wrong(number, "there is no type " + name);
        }
    }

    private static IllegalStateException wrong(int line, String message) {
        return new IllegalStateException(FILE + ", line " + line + ": " + message);
    }

    static String nameOf(String signature) {
        int bracket = signature.indexOf('(');
        return bracket < 0 ? signature : signature.substring(0, bracket);
    }

    // -- the members

    private void resolve(Entry entry) {
        Map<String, Member> existing = membersOf(entry.type);
        for (Decision decision : entry.decisions.values()) {
            if (decision.charge() == null) {continue;}
            Member member = existing.get(decision.signature());
            if (member == null) {
                // Types that share their lines need not have all members, but one of them has to
                if (entry.group.stream().noneMatch(e -> membersOf(e.type).containsKey(decision.signature()))) {
                    throw wrong(decision.line(), entry.type.getName() + " has no " + decision.signature());
                }
                continue;
            }
            if (entry.decisions.containsKey(nameOf(decision.signature())) && !(member instanceof Field)) {
                throw wrong(decision.line(), decision.signature() + " is allowed, but its name is refused");
            }
            entry.members.put(decision.signature(), member);
        }
    }

    private static Map<String, Member> membersOf(Class<?> type) {
        Map<String, Member> result = new LinkedHashMap<>();
        for (Constructor<?> constructor : type.getConstructors()) {result.put(signature("new", constructor.getParameterTypes()), constructor);}
        for (Field field : type.getFields()) {result.put(field.getName(), field);}
        for (Method method : new HostMembers(type).methods()) {result.put(signature(method.getName(), method.getParameterTypes()), method);}
        return result;
    }

    static String signature(String name, Class<?>... parameterTypes) {
        return HostMembers.signature(name, List.of(parameterTypes)).replace(" ", "");
    }

    private void addSupertypes(Class<?> type) {
        closed.addAll(HostMembers.hierarchy(type));
    }

    // -- the descriptions

    /**
     * @param types   the types of the list with their members, inherited ones included, and the types that these mention
     * @param members leads from a description to its member
     */
    record Descriptions(Map<String, TypeDescription> types, Map<MemberDescription, Member> members) {}

    /** The same for all policies, so it is made once. */
    synchronized Descriptions descriptions() {
        if (descriptions == null) {descriptions = describe();}
        return descriptions;
    }

    private Descriptions describe() {
        Map<String, TypeDescription>   types     = new HashMap<>();
        Map<MemberDescription, Member> members   = new HashMap<>();
        Deque<Class<?>>                mentioned = new ArrayDeque<>();
        Describer                      describer = new Describer(false, mentioned::add);
        for (Entry entry : entries.values()) {
            Set<TypeDescription.Flag> flags = EnumSet.of(TypeDescription.Flag.VALUE, TypeDescription.Flag.NAMEABLE);
            if (entry.implementable) {flags.add(TypeDescription.Flag.IMPLEMENTABLE);}
            types.put(entry.type.getName(), describer.type(entry.type, flags, Charge.FUNCTION, membersOf(entry, describer, members)));
        }
        while (!mentioned.isEmpty()) {
            Class<?> type = mentioned.remove();
            if (!types.containsKey(type.getName())) {types.put(type.getName(), describer.mentioned(type));}
        }
        return new Descriptions(Collections.unmodifiableMap(types), Collections.unmodifiableMap(members));
    }

    private List<MemberDescription> membersOf(Entry entry, Describer describer, Map<MemberDescription, Member> link) {
        List<MemberDescription> result   = new ArrayList<>();
        Map<String, Member>     existing = membersOf(entry.type);
        List<Entry>             nearer   = new ArrayList<>();
        for (Class<?> type : HostMembers.hierarchy(entry.type)) {
            Entry source = entries.get(type);
            if (source == null) {continue;}
            source.members.forEach((signature, listed) -> {
                Member member = source == entry ? listed : inherited(listed, signature, existing);
                if (member != null && nearer.stream().noneMatch(e -> e.decides(signature))) {
                    for (MemberDescription description : describe(describer, type, member, source.decisions.get(signature).charge())) {
                        result.add(description);
                        link.put(description, member);
                    }
                }
            });
            nearer.add(source);
        }
        return result;
    }

    /** What the subtype has for a member that is listed for a supertype, or null. */
    private static Member inherited(Member listed, String signature, Map<String, Member> existing) {
        if (listed instanceof Constructor || Modifier.isStatic(listed.getModifiers())) {return null;}
        return existing.get(signature);
    }

    private static List<MemberDescription> describe(Describer describer, Class<?> owner, Member member, Charge charge) {
        if (member instanceof Field) {return List.of(describer.member(Kind.CONSTANT, member.getName(), owner, member, false, charge));}
        if (member instanceof Constructor) {return List.of(describer.member(Kind.CONSTRUCTOR, "new", owner, member, false, charge));}
        MemberDescription method   = describer.member(Kind.METHOD, member.getName(), owner, member, false, charge);
        String            property = HostMembers.propertyOf((Method) member);
        return property == null ? List.of(method) : List.of(method, describer.member(Kind.READ, property, owner, member, false, charge));
    }
}
