package org.mvel3.sandbox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What a script may do with a type of the host. Everything that is not named here is refused.
 * <pre>
 * .allow(Order.class, m -&gt; m.read("total", "customer")
 *                           .write("discount")
 *                           .call("addLine", String.class, int.class))
 * </pre>
 */
public final class MemberGrants {

    private final List<Grant> grants = new ArrayList<>();

    MemberGrants() {}

    List<Grant> grants() {
        return grants;
    }

    /**
     * Properties that may be read: a record component, a getter, an {@code is} method or a public field. If a type has more than
     * one of these for a name, the policy cannot be built, and {@link #readFrom} says which one is meant.
     */
    public MemberGrants read(String... properties) {
        for (String property : properties) {add(Grant.Op.READ, property, null);}
        return this;
    }

    /**
     * A property that is read from the given method or public field.
     *
     * @param member the name of the method or field, such as {@code isActive}. If both exist, {@code active()} means the method
     */
    public MemberGrants readFrom(String property, String member) {
        return add(Grant.Op.READ, property, Objects.requireNonNull(member, "member"));
    }

    /** Collections and maps that the script may read and change. With {@link #read} it can only read them. */
    public MemberGrants readMutable(String... properties) {
        for (String property : properties) {add(Grant.Op.READ_MUTABLE, property, null);}
        return this;
    }

    /** Properties that may be assigned to, by a setter or as a public field. */
    public MemberGrants write(String... properties) {
        for (String property : properties) {add(Grant.Op.WRITE, property, null);}
        return this;
    }

    /** A property that is written by the given setter or public field. */
    public MemberGrants writeTo(String property, String member) {
        return add(Grant.Op.WRITE, property, Objects.requireNonNull(member, "member"));
    }

    /** A method with exactly these types of parameters. */
    public MemberGrants call(String method, Class<?>... parameterTypes) {
        return add(Grant.Op.CALL, method, null, parameterTypes);
    }

    /** The constructor with exactly these types of parameters. */
    public MemberGrants construct(Class<?>... parameterTypes) {
        return add(Grant.Op.CONSTRUCT, "new", null, parameterTypes);
    }

    /** Constants of an enum, or static final fields. */
    public MemberGrants constant(String... names) {
        for (String name : names) {add(Grant.Op.CONSTANT, name, null);}
        return this;
    }

    /** The script may implement or extend the type, also with a lambda. This needs {@link Feature#HOST_CALLBACKS}. */
    public MemberGrants implement() {
        return add(Grant.Op.IMPLEMENT, "implement", null);
    }

    private MemberGrants add(Grant.Op op, String name, String javaName, Class<?>... parameterTypes) {
        grants.add(new Grant(op, Objects.requireNonNull(name, "name"), javaName, List.of(parameterTypes)));
        return this;
    }
}
