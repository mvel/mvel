package org.mvel3.sandbox;

import org.mvel3.sandbox.HostMembers.Mistake;
import org.mvel3.sandbox.MemberDescription.Kind;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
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
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * <b>Not enforced yet.</b> No script is restricted by a policy so far: this is only the data, and MVEL cannot run a script under it. Do not run
 * scripts that you do not trust.
 *
 * <p>What a script may use. Everything that is not granted here is refused.
 * <pre>
 * SandboxPolicy pricing = SandboxPolicy.named("pricing-rules")
 *         .include(SandboxPolicy.VALUES)
 *         .allow(Order.class, m -&gt; m.read("total", "customer")
 *                                   .write("discount")
 *                                   .call("addLine", String.class, int.class))
 *         .allow(Customer.class, m -&gt; m.read("name"))
 *         .build();
 * </pre>
 * A policy cannot be changed and can be shared by threads. Making one does not initialise any class of the host.
 */
public final class SandboxPolicy {

    /** Strings, numbers, dates, collections and the like, with the members that are safe if they are charged for their work. */
    public static final SandboxPolicy VALUES = new Builder("values").withValues().build();

    /** What a policy for hostile scripts should require of the environment. It grants nothing. */
    public static final SandboxPolicy HOSTILE = new Builder("hostile").require(Guarantee.values()).build();

    /** A member as it was found. */
    record Found(Kind kind, String name, Member member, boolean mutable) {
        /** Two with the same call are the same member for a script, such as save(ArrayList) and save(LinkedList), which are both save(List). */
        String call() {
            TypeNames names = new TypeNames(true, c -> {});
            return kind + " " + name + (kind == Kind.METHOD || kind == Kind.CONSTRUCTOR
                                        ? Arrays.stream(((Executable) member).getParameterTypes()).map(names::erased).toList() : "");
        }
    }

    /** What is granted for a type. */
    private record TypeGrants(Class<?> type, boolean implementable, List<Found> members) {}

    private final String                        name;
    private final boolean                       values;
    private final SortedMap<String, TypeGrants> grants;
    private final Set<Feature>                  features;
    private final Set<Guarantee>                guarantees;
    private final SortedSet<String>             writeVariables;
    private final Limits                        limits;
    private final List<String>                  warnings;

    private final HostTypes                     host;

    /** With {@link #VALUES}, which are large, so this is made when first used. */
    private volatile TypeDescriptions types;

    /** What is granted of the host, and the types that this mentions. */
    private record HostTypes(Map<String, TypeDescription> types, Map<MemberDescription, Member> members) {}

    private SandboxPolicy(Builder builder, SortedMap<String, TypeGrants> grants, HostTypes host, List<String> warnings) {
        this.name           = builder.name;
        this.values         = builder.values;
        this.grants         = Collections.unmodifiableSortedMap(grants);
        this.host           = host;
        this.features       = Sets.ordered(Feature.class, builder.features);
        this.guarantees     = Sets.ordered(Guarantee.class, builder.guarantees);
        this.writeVariables = Collections.unmodifiableSortedSet(new TreeSet<>(builder.writeVariables));
        this.limits         = builder.limits;
        this.warnings       = List.copyOf(warnings);
    }

    /** @param name for messages and logs. It is not part of the {@link #fingerprint()} */
    public static Builder named(String name) {
        return new Builder(name);
    }

    public String name() {
        return name;
    }

    /** Whether the policy includes {@link #VALUES}. */
    public boolean includesValues() {
        return values;
    }

    public Set<Feature> features() {
        return features;
    }

    /** What the environment has to give, or a script is not run. */
    public Set<Guarantee> guarantees() {
        return guarantees;
    }

    /** The variables of the context that a script may assign to. */
    public SortedSet<String> writeVariables() {
        return writeVariables;
    }

    public Limits limits() {
        return limits;
    }

    /** What the author should look at again, such as members that give a {@code Class}. */
    public List<String> warnings() {
        return warnings;
    }

    /** The types as scripts see them. */
    public TypeDescriptions types() {
        TypeDescriptions result = types;
        if (result == null) {
            // Two threads may both make it, which gives the same
            Map<String, TypeDescription> all = new HashMap<>(host.types());
            if (values) {all.putAll(ValuesList.get().descriptions().types());}
            result = new TypeDescriptions(all.values());
            types  = result;
        }
        return result;
    }

    /** What a script may write, in MVEL's syntax, for people and for the prompt of a model. */
    public String describe() {
        return PolicyText.describe(this);
    }

    /**
     * A hash of all rules of the policy, of the list of {@link #VALUES} and of the version of the rules that MVEL adds. Policies with the same
     * rules have the same one, on each JVM.
     *
     * <p>It holds the names of classes, not their class loaders. A cache that serves more than one loader has to use the loader as well.
     */
    public String fingerprint() {
        return PolicyText.fingerprint(this);
    }

    /** The method, field or constructor of a description, for the side of the host. */
    Member member(MemberDescription description) {
        Member member = host.members().get(description);
        return member == null && values ? ValuesList.get().descriptions().members().get(description) : member;
    }

    @Override
    public String toString() {
        return "SandboxPolicy[" + name + "]";
    }

    // -- building

    /** Collects the rules. {@link #build()} looks up all members, and lists all mistakes at once. */
    public static final class Builder {

        private final String                         name;
        private final Map<Class<?>, List<Grant>>     grants         = new LinkedHashMap<>();
        private final List<SandboxPolicy>            included       = new ArrayList<>();
        private final Set<Feature>                   features       = new HashSet<>();
        private final Set<Guarantee>                 guarantees     = new HashSet<>();
        private final Set<String>                    writeVariables = new HashSet<>();
        private boolean                              values;
        private Limits                               limits         = Limits.DEFAULT;

        private Builder(String name) {
            this.name = Objects.requireNonNull(name, "name");
        }

        private Builder withValues() {
            values = true;
            return this;
        }

        /** Adds the grants, features, requirements and {@code writeVariables} of another policy, but not its limits. */
        public Builder include(SandboxPolicy policy) {
            included.add(policy);
            values |= policy.values;
            features.addAll(policy.features);
            guarantees.addAll(policy.guarantees);
            writeVariables.addAll(policy.writeVariables);
            return this;
        }

        /** The script may write the name of the type: in declarations, casts, {@code instanceof} and {@code catch}. */
        public Builder allow(Class<?> type) {
            return allow(type, m -> {});
        }

        /** The script may write the name of the type and use the members that are named. */
        public Builder allow(Class<?> type, Consumer<MemberGrants> members) {
            MemberGrants named = new MemberGrants();
            members.accept(named);
            grants.computeIfAbsent(Objects.requireNonNull(type, "type"), t -> new ArrayList<>()).addAll(named.grants());
            return this;
        }

        public Builder enable(Feature... features) {
            this.features.addAll(List.of(features));
            return this;
        }

        /** The environment must give this, or the script is not run. */
        public Builder require(Guarantee... guarantees) {
            this.guarantees.addAll(List.of(guarantees));
            return this;
        }

        /** The script may assign to these variables of the context. It can read all that are declared. */
        public Builder writeVariables(String... variables) {
            for (String variable : variables) {
                if (!isIdentifier(variable)) {throw new IllegalArgumentException("'" + variable + "' cannot be the name of a variable");}
                writeVariables.add(variable);
            }
            return this;
        }

        private static boolean isIdentifier(String name) {
            return !name.isEmpty() && Character.isJavaIdentifierStart(name.codePointAt(0)) && name.codePoints().allMatch(Character::isJavaIdentifierPart);
        }

        public Builder limits(Limits limits) {
            this.limits = Objects.requireNonNull(limits, "limits");
            return this;
        }

        /** @throws IllegalArgumentException with all mistakes, such as members that do not exist or can never be granted */
        public SandboxPolicy build() {
            return new Resolver(this).build();
        }
    }

    /** Looks up what a builder names. */
    private static final class Resolver {

        private final Builder                           builder;
        private final SortedMap<String, Class<?>>       types         = new TreeMap<>();
        private final Map<String, Map<String, Found>>   members       = new HashMap<>();
        private final Set<String>                       implementable = new HashSet<>();
        private final Set<String>                       mistakes      = new LinkedHashSet<>();
        private final SortedSet<String>                 warnings      = new TreeSet<>();

        Resolver(Builder builder) {
            this.builder = builder;
        }

        SandboxPolicy build() {
            for (SandboxPolicy policy : builder.included) {
                warnings.addAll(policy.warnings);
                for (TypeGrants grant : policy.grants.values()) {
                    if (!addType(grant.type())) {continue;}
                    if (grant.implementable()) {implementable.add(grant.type().getName());}
                    grant.members().forEach(m -> addMember(grant.type(), m));
                }
            }
            builder.grants.forEach(this::resolve);
            if (!implementable.isEmpty() && !builder.features.contains(Feature.HOST_CALLBACKS)) {
                new TreeSet<>(implementable).forEach(t -> mistakes.add(t + ": implement() needs Feature.HOST_CALLBACKS"));
            }
            failOnMistakes();
            SortedMap<String, TypeGrants> grants = new TreeMap<>();
            new ArrayList<>(types.values()).forEach(type -> grants.put(type.getName(), new TypeGrants(type, implementable.contains(type.getName()),
                                                                                                      List.copyOf(membersOf(type).values()))));
            HostTypes host = describe(grants.values());
            TypeDescriptions described = new TypeDescriptions(host.types().values());
            mistakes.addAll(described.conflicts());
            for (TypeDescription type : described.all()) {
                for (MemberDescription member : described.inherited(type)) {checkNotHidden(types.get(type.name()), member, host.members().get(member));}
            }
            failOnMistakes();
            return new SandboxPolicy(builder, grants, host, List.copyOf(warnings));
        }

        /** A static method or field is not overridden but hidden: a subtype that declares the same one has another, which nobody granted. */
        private void checkNotHidden(Class<?> type, MemberDescription inherited, Member member) {
            if (!(member instanceof Field) && !Modifier.isStatic(member.getModifiers())) {return;}
            Class<?> owner = types.get(inherited.owner());
            for (Class<?> c : HostMembers.hierarchy(type)) {
                if (c == owner || !owner.isAssignableFrom(c)) {continue;}
                boolean hidden = member instanceof Method method
                                 ? Arrays.stream(c.getDeclaredMethods()).anyMatch(m -> m.getName().equals(method.getName())
                                                                                      && Arrays.equals(m.getParameterTypes(), method.getParameterTypes()))
                                 : Arrays.stream(c.getDeclaredFields()).anyMatch(f -> f.getName().equals(member.getName()));
                if (hidden) {
                    mistakes.add(type.getName() + ": '" + inherited.name() + "' is granted for " + owner.getName() + ", but " + c.getName()
                                 + " has one of its own that hides it. Grant it for " + type.getName() + " as well");
                    return;
                }
            }
        }

        private void failOnMistakes() {
            if (!mistakes.isEmpty()) {
                throw new IllegalArgumentException("Policy '" + builder.name + "' cannot be built:\n- " + String.join("\n- ", mistakes));
            }
        }

        private HostTypes describe(Collection<TypeGrants> grants) {
            Map<String, TypeDescription>   described = new HashMap<>();
            Map<MemberDescription, Member> members   = new HashMap<>();
            Deque<Class<?>>                mentioned = new ArrayDeque<>();
            Describer                      describer = new Describer(true, mentioned::add);
            for (TypeGrants grant : grants) {
                unlessClassesAreMissing(grant.type(), () -> described.put(grant.type().getName(), describe(describer, grant, members)));
            }
            while (!mentioned.isEmpty()) {
                Class<?> type = mentioned.remove();
                if (addType(type) && !described.containsKey(type.getName())) {
                    unlessClassesAreMissing(type, () -> described.put(type.getName(), describer.mentioned(type)));
                }
            }
            return new HostTypes(Collections.unmodifiableMap(described), Collections.unmodifiableMap(members));
        }

        private static TypeDescription describe(Describer describer, TypeGrants grant, Map<MemberDescription, Member> members) {
            List<MemberDescription> described = new ArrayList<>();
            for (Found found : grant.members()) {
                MemberDescription member = describer.member(found.kind(), found.name(), grant.type(), found.member(), found.mutable(), Charge.HOST);
                described.add(member);
                members.put(member, found.member());
            }
            described.sort(PolicyText.MEMBER_ORDER);
            Set<TypeDescription.Flag> flags = EnumSet.of(TypeDescription.Flag.NAMEABLE);
            if (grant.implementable()) {flags.add(TypeDescription.Flag.IMPLEMENTABLE);}
            return describer.type(grant.type(), flags, Charge.FUNCTION, described);
        }

        private void unlessClassesAreMissing(Class<?> type, Runnable action) {
            try {
                action.run();
            } catch (LinkageError | TypeNotPresentException e) {
                mistakes.add(type.getName() + ": it cannot be read, as a class is missing: " + e.getMessage());
            }
        }

        private Map<String, Found> membersOf(Class<?> type) {
            return members.computeIfAbsent(type.getName(), t -> new LinkedHashMap<>());
        }

        private void resolve(Class<?> type, List<Grant> grants) {
            String problem = problemOf(type);
            if (problem == null && !grants.isEmpty() && type.getName().startsWith("java.") && ValuesList.get().covers(type)) {
                problem = "its members cannot be granted, as they would work on values without being charged. "
                          + "Include SandboxPolicy.VALUES, or grant a method of your own that does it";
            }
            if (problem != null) {
                mistakes.add(type.getName() + ": " + problem);
                return;
            }
            if (!addType(type) || grants.isEmpty()) {return;}
            unlessClassesAreMissing(type, () -> {
                HostMembers all = new HostMembers(type);
                for (Grant grant : grants) {
                    try {
                        resolve(type, all, grant);
                    } catch (Mistake e) {
                        mistakes.add(type.getName() + ": " + e.getMessage());
                    }
                }
            });
        }

        private static String problemOf(Class<?> type) {
            if (type.isPrimitive() || type.isArray()) {return "only classes and interfaces can be allowed";}
            Class<?> forbidden = Forbidden.in(type);
            if (forbidden != null) {
                return "can never be granted" + (forbidden == type ? "" : ", as it is a " + forbidden.getName());
            }
            if (type.isHidden() || type.isAnonymousClass() || type.isLocalClass()) {return "a script cannot write its name";}
            return HostMembers.isAccessible(type) ? null : "it is not public, or its module does not export it";
        }

        private boolean addType(Class<?> type) {
            Class<?> other = types.putIfAbsent(type.getName(), type);
            if (other == null || other == type) {return true;}
            mistakes.add(type.getName() + ": there are two classes with this name, from different class loaders");
            return false;
        }

        private void resolve(Class<?> type, HostMembers all, Grant grant) throws Mistake {
            if (grant.op() == Grant.Op.IMPLEMENT) {
                checkImplementable(type, all);
                for (Method method : all.methodsToImplement()) {warn(type, "implementing '" + method.getName() + "'", method);}
                implementable.add(type.getName());
                return;
            }
            Member  member  = all.find(grant);
            boolean mutable = grant.op() == Grant.Op.READ_MUTABLE;
            if (mutable && !isCollection(HostMembers.valueType(member))) {
                throw new Mistake("readMutable(\"" + grant.name() + "\") is for collections and maps");
            }
            Kind kind = switch (grant.op()) {
                case READ, READ_MUTABLE -> Kind.READ;
                case WRITE              -> Kind.WRITE;
                case CALL               -> Kind.METHOD;
                case CONSTRUCT          -> Kind.CONSTRUCTOR;
                default                 -> Kind.CONSTANT;
            };
            Found found = new Found(kind, grant.name(), member, mutable);
            addMember(type, found);
            warn(type, "'" + found.name() + "'", member);
        }

        private static boolean isCollection(Class<?> type) {
            return Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type);
        }

        private static void checkImplementable(Class<?> type, HostMembers all) throws Mistake {
            if (Modifier.isFinal(type.getModifiers()) || type.isSealed() || type.isEnum() || type.isAnnotation()) {
                throw new Mistake("it cannot be implemented, as it is final, sealed, an enum or an annotation");
            }
            for (Method method : all.hiddenAbstractMethods()) {
                if (!Modifier.isProtected(method.getModifiers())) {
                    throw new Mistake("it cannot be extended, as its abstract method '" + method.getName() + "' is neither public nor protected");
                }
            }
            if (!type.isInterface()) {
                for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                    if ((constructor.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0) {return;}
                }
                throw new Mistake("it cannot be extended, as it has no public or protected constructor");
            }
        }

        private void addMember(Class<?> type, Found found) {
            Found other = membersOf(type).putIfAbsent(found.call(), found);
            if (other == null || other.equals(found)) {return;}
            if (!other.member().equals(found.member())) {
                mistakes.add(type.getName() + ": " + found.name() + " is granted twice, as " + HostMembers.shown(other.member()) + " and " + HostMembers.shown(found.member()));
                return;
            }
            membersOf(type).put(found.call(), new Found(found.kind(), found.name(), found.member(), true));
            warnings.add(type.getName() + ": '" + found.name() + "' is granted with read and with readMutable, so it can be changed");
        }

        private void warn(Class<?> type, String what, Member member) {
            Set<Class<?>> mentioned = new LinkedHashSet<>();
            TypeNames     names     = new TypeNames(false, mentioned::add);
            if (member instanceof Field field) {
                names.generic(field.getGenericType());
            } else {
                Executable executable = (Executable) member;
                for (var parameter : executable.getGenericParameterTypes()) {names.generic(parameter);}
                for (var parameter : executable.getParameterTypes()) {names.erased(parameter);}
                names.typeParameters(executable.getTypeParameters());
                if (executable instanceof Method method) {
                    names.generic(method.getGenericReturnType());
                    names.erased(method.getReturnType());
                }
            }
            for (Class<?> c : mentioned) {
                if (Forbidden.in(c) != null) {
                    warnings.add(type.getName() + ": " + what + " takes or gives a " + c.getName() + ", which leads out of the sandbox");
                }
            }
        }
    }
}
