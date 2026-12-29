package org.mvel3.sandbox;

import java.util.List;
import java.util.Set;

/**
 * A type as scripts under a policy see it. It holds names only and no class, as it may go to another process.
 *
 * @param name             the binary name, such as {@code java.util.Map$Entry}
 * @param kind             what is declared
 * @param flags            further properties
 * @param typeParameters   the type parameters with their bounds, such as {@code T extends java.lang.Number}
 * @param supertypes       the superclass, if there is one, and the interfaces, by their erased names
 * @param genericSupertypes the same with their type arguments
 * @param functionalMethod the one abstract method of a functional interface that the script may implement, or null
 * @param enumConstants    the names of the constants of an enum that the script may name
 * @param recordComponents the names of the components of a record that the script may name
 * @param abstractMethods  what a script has to implement, if it may implement the type. This does not allow it to call them
 * @param members          the granted members. Those of supertypes are only there for a {@link Flag#VALUE}; for others
 *                         {@link TypeDescriptions} finds them
 */
public record TypeDescription(String name, Kind kind, Set<Flag> flags,
                              List<String> typeParameters, List<String> supertypes, List<String> genericSupertypes,
                              MemberDescription functionalMethod, List<String> enumConstants, List<String> recordComponents,
                              List<MemberDescription> abstractMethods, List<MemberDescription> members) {

    public enum Kind {CLASS, INTERFACE, ENUM, RECORD}

    public enum Flag {
        ABSTRACT, FINAL, SEALED,
        /** The script may write the name of the type. If not, the type is only mentioned by a granted member. */
        NAMEABLE,
        /** The script may implement or extend the type. */
        IMPLEMENTABLE,
        /** The type is one of {@link SandboxPolicy#VALUES}. */
        VALUE
    }

    public TypeDescription {
        flags             = Sets.ordered(Flag.class, flags);
        typeParameters    = List.copyOf(typeParameters);
        supertypes        = List.copyOf(supertypes);
        genericSupertypes = List.copyOf(genericSupertypes);
        enumConstants     = List.copyOf(enumConstants);
        recordComponents  = List.copyOf(recordComponents);
        abstractMethods   = List.copyOf(abstractMethods);
        members           = List.copyOf(members);
    }

    public boolean has(Flag flag) {
        return flags.contains(flag);
    }
}
