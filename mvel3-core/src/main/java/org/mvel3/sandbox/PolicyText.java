package org.mvel3.sandbox;

import org.mvel3.sandbox.MemberDescription.Flag;
import org.mvel3.sandbox.MemberDescription.Kind;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Writes a policy as text, always in the same order. */
final class PolicyText {

    /** The version of the rules that MVEL adds to each policy. It goes up when they change, and so does the fingerprint. */
    static final int RULES_VERSION = 1;

    static final Comparator<MemberDescription> MEMBER_ORDER = Comparator.comparing(MemberDescription::kind)
                                                                        .thenComparing(MemberDescription::name)
                                                                        .thenComparing(m -> m.parameterTypes().size())
                                                                        .thenComparing(m -> m.parameterTypes().toString())
                                                                        .thenComparing(MemberDescription::descriptor);

    private static final Pattern QUALIFIED = Pattern.compile("(?:[\\p{javaJavaIdentifierPart}&&[^$]]+\\.)+(?=\\p{javaJavaIdentifierStart})");

    private PolicyText() {}

    // -- the fingerprint

    static String fingerprint(SandboxPolicy policy) {
        return sha256(canonical(policy, policy.includesValues() ? ValuesList.get().text() : null));
    }

    /** All that a script can notice. The name is not in it, nor are supertypes from the JDK, which differ between its versions. */
    static String canonical(SandboxPolicy policy, String values) {
        Canonical out = new Canonical();
        out.line("rules", String.valueOf(RULES_VERSION));
        out.line("values", values == null ? "none" : sha256(values));
        out.line("features", policy.features());
        out.line("guarantees", policy.guarantees());
        out.line("writeVariables", policy.writeVariables());
        out.line("limits", policy.limits().toString());
        for (TypeDescription type : policy.types().all()) {
            // Types that are only mentioned count as well, as grants for their supertypes hold for them
            if (type.has(TypeDescription.Flag.VALUE) || !type.has(TypeDescription.Flag.NAMEABLE) && isJdk(type.name())) {continue;}
            out.line("type", type.name(), type.kind(), type.flags(), type.typeParameters());
            out.line("supertypes", type.genericSupertypes().stream().filter(t -> !isJdk(t)).toList());
            out.line("enumConstants", type.enumConstants());
            out.line("recordComponents", type.recordComponents());
            type.abstractMethods().stream().sorted(MEMBER_ORDER).forEach(m -> member(out, "abstract", m));
            type.members().forEach(m -> member(out, "member", m));
        }
        return out.text.toString();
    }

    private static void member(Canonical out, String word, MemberDescription m) {
        out.line(word, m.kind(), m.name(), m.javaName(), m.declaredBy(), m.parameterTypes(), m.returnType(), m.descriptor(), m.genericParameterTypes(),
                 m.genericReturnType(), m.typeParameters(), m.exceptions(), m.flags(), m.charge());
    }

    private static boolean isJdk(String type) {
        return type.startsWith("java.") || type.startsWith("javax.") || type.startsWith("jdk.");
    }

    /** Writes the length before each text, so that two texts cannot run into each other. */
    private static final class Canonical {
        final StringBuilder text = new StringBuilder();

        void line(Object... parts) {
            for (Object part : parts) {write(part);}
            text.append('\n');
        }

        private void write(Object part) {
            if (part instanceof Collection<?> all) {
                text.append('[').append(all.size()).append(' ');
                all.forEach(this::write);
                text.append(']');
            } else {
                String s = part instanceof Enum<?> e ? e.name() : part.toString();
                text.append(s.length()).append(':').append(s).append(' ');
            }
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // -- for people and models

    static String describe(SandboxPolicy policy) {
        StringBuilder         out    = new StringBuilder();
        List<TypeDescription> named  = policy.types().all().stream().filter(t -> t.has(TypeDescription.Flag.NAMEABLE)).toList();
        List<TypeDescription> host   = named.stream().filter(t -> !t.has(TypeDescription.Flag.VALUE)).toList();
        List<TypeDescription> values = named.stream().filter(t -> t.has(TypeDescription.Flag.VALUE)).toList();
        out.append("The script may use only what is listed here.\n");
        for (TypeDescription type : host) {
            out.append('\n').append(type.name().replace('$', '.')).append('\n');
            type.members().forEach(m -> out.append("  ").append(line(type, m)).append('\n'));
            if (type.has(TypeDescription.Flag.IMPLEMENTABLE)) {
                out.append("  can be implemented").append(type.functionalMethod() == null ? "" : ", also with a lambda").append('\n');
            }
        }
        if (!values.isEmpty()) {
            out.append("\nTypes of the JDK, with the names of their members. Subtypes have those of their supertypes as well.\n");
            for (TypeDescription type : values) {
                SortedSet<String> names = new TreeSet<>();
                type.members().stream().filter(m -> m.owner().equals(type.name()) && m.kind() != Kind.READ).forEach(m -> names.add(m.name()));
                out.append("  ").append(simple(type.name())).append(names.isEmpty() ? "" : ": ").append(String.join(", ", names)).append('\n');
            }
        }
        out.append('\n');
        if (!policy.writeVariables().isEmpty()) {
            out.append("The script may assign to the variables ").append(String.join(", ", policy.writeVariables())).append(".\n");
        }
        for (Feature feature : Feature.values()) {
            out.append(sentence(feature, policy.features().contains(feature))).append('\n');
        }
        Limits limits = policy.limits();
        out.append("It may take ").append(limits.steps()).append(" steps and ").append(limits.time().toMillis()).append(" ms.\n");
        return out.toString();
    }

    private static String sentence(Feature feature, boolean on) {
        return switch (feature) {
            case DYNAMIC         -> on ? "Variables need not have a known type." : "Each variable and member must have a known type.";
            case DECLARE_CLASSES -> on ? "It may declare classes, records, enums and interfaces." : "It cannot declare classes, records, enums or interfaces.";
            case HOST_CALLBACKS  -> on ? "It may pass lambdas and its own objects to the types above that can be implemented."
                                       : "It cannot pass lambdas or its own objects to the types above that are not of the JDK.";
        };
    }

    /** One member as a script writes it, with a variable named after the type. */
    private static String line(TypeDescription type, MemberDescription m) {
        String simple = simple(type.name());
        String target = m.has(Flag.STATIC) ? simple : variable(simple);
        String result = " : " + simple(m.genericReturnType());
        return switch (m.kind()) {
            case READ        -> target + "." + m.name() + result + (m.has(Flag.MUTABLE) ? ", can be changed" : "");
            case WRITE       -> target + "." + m.name() + " = " + simple(m.genericParameterTypes().get(0));
            case METHOD      -> target + "." + m.name() + parameters(m) + (m.returnType().equals("void") ? "" : result);
            case CONSTRUCTOR -> "new " + simple + parameters(m);
            case CONSTANT    -> target + "." + m.name() + result;
        };
    }

    private static String parameters(MemberDescription m) {
        List<String> types = m.genericParameterTypes().stream().map(PolicyText::simple).toList();
        String       all   = String.join(", ", types);
        return "(" + (m.has(Flag.VARARGS) ? all.substring(0, all.length() - 2) + "..." : all) + ")";
    }

    /** {@code java.util.Map$Entry<java.lang.String, T>} becomes {@code Map.Entry<String, T>}. */
    private static String simple(String type) {
        return QUALIFIED.matcher(type).replaceAll("").replace('$', '.');
    }

    private static String variable(String simple) {
        String last = simple.substring(simple.lastIndexOf('.') + 1);
        return Character.toLowerCase(last.charAt(0)) + last.substring(1);
    }
}
