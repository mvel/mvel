package org.mvel3.sandbox;

import java.util.List;
import java.util.Set;

/**
 * A member that a policy grants. It holds names only and no class, as it may go to another process.
 *
 * @param kind                  what the member is for the script
 * @param name                  the name that the script writes, such as {@code total}
 * @param javaName              the name of the method or field, such as {@code getTotal}
 * @param owner                 the type that the grant is for
 * @param declaredBy            the type that declares the member, which can be a supertype of the owner
 * @param parameterTypes        the erased types of the parameters. For {@link Kind#WRITE} the type of the value
 * @param returnType            the erased type of the result, or {@code void}
 * @param descriptor            the descriptor of the JVM. It has the real types, where {@code parameterTypes} and {@code returnType} may say
 *                              {@code List} for an {@code ArrayList}
 * @param genericParameterTypes the types of the parameters with their type arguments
 * @param genericReturnType     the type of the result with its type arguments
 * @param typeParameters        the type parameters of a generic method, with their bounds
 * @param exceptions            the declared exceptions
 * @param flags                 further properties
 * @param charge                what a call costs
 */
public record MemberDescription(Kind kind, String name, String javaName, String owner, String declaredBy,
                                List<String> parameterTypes, String returnType, String descriptor,
                                List<String> genericParameterTypes, String genericReturnType,
                                List<String> typeParameters, List<String> exceptions,
                                Set<Flag> flags, Charge charge) {

    public enum Kind {READ, WRITE, METHOD, CONSTRUCTOR, CONSTANT}

    public enum Flag {
        /** Reads or writes a field, not a method. */
        FIELD,
        STATIC, ABSTRACT, DEFAULT, VARARGS,
        /** Only among the methods to implement, as a script can call no protected member. */
        PROTECTED,
        /** The script may change the collection that it reads. */
        MUTABLE
    }

    public MemberDescription {
        parameterTypes        = List.copyOf(parameterTypes);
        genericParameterTypes = List.copyOf(genericParameterTypes);
        typeParameters        = List.copyOf(typeParameters);
        exceptions            = List.copyOf(exceptions);
        flags                 = Sets.ordered(Flag.class, flags);
    }

    public boolean has(Flag flag) {
        return flags.contains(flag);
    }

    /** Whether both are called in the same way, such as {@code addLine(String, int)}. */
    boolean sameCall(MemberDescription other) {
        return kind == other.kind && name.equals(other.name) && (kind == Kind.WRITE || parameterTypes.equals(other.parameterTypes));
    }
}
