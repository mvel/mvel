package org.mvel3.sandbox.runtime;

/** Ends an evaluation that went over a limit. An {@link Error}, as a script cannot catch those, and without a stack trace, as it can be thrown very often. */
public final class LimitReached extends Error {

    private static final long serialVersionUID = 1L;

    public enum Limit {STEPS, DEPTH, TIME, MEMORY}

    private final Limit limit;

    LimitReached(Limit limit) {
        this(limit, "");
    }

    private LimitReached(Limit limit, String hint) {
        super("The script went over its limit of " + limit.name().toLowerCase(java.util.Locale.ROOT) + hint, null, false, false);
        this.limit = limit;
    }

    /** The same, with what the author of the script can do about it. */
    LimitReached with(String hint) {
        return new LimitReached(limit, ". " + hint);
    }

    public Limit limit() {
        return limit;
    }
}
