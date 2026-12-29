package org.mvel3.sandbox.runtime;

/**
 * Compares and prints what is no value: objects of the host whose class has methods of its own for it, and objects of the script. Whether that is allowed is a question to the policy.
 *
 * <p>In {@link #equal} and {@link #compare} the right side can be anything, also a collection, lambda or object of the script. It must not reach a method of the host as it is.
 */
public interface Others {

    boolean equal(Object left, Object right);

    int hash(Object object);

    int compare(Object left, Object right);

    String text(Object object);

    /**
     * What the host gets for an object that is no value and no collection. Refuses lambdas and objects of the script, unless the policy allows them. A function can only go out in a wrapper through which its
     * arguments come in, also one that MVEL made, such as what {@code mapMulti} gives results to.
     */
    default Object leave(Object object) {
        throw refused("passing it to the application", object);
    }

    /**
     * Asked for each object, other than a value or collection, that a collection of the host is searched for. Has to refuse objects and lambdas of the script, whatever the policy allows, since code of the
     * host would run their methods or keep them. Also an object of the host with an equals, hashCode or compareTo of its own that is not granted.
     */
    default void checkKey(Object key) {
        throw refused("equals and hashCode", key);
    }

    /** Allows nothing. */
    Others REFUSE = new Others() {
        @Override
        public boolean equal(Object left, Object right) {
            throw refused("equals", left);
        }

        @Override
        public int hash(Object object) {
            throw refused("hashCode", object);
        }

        @Override
        public int compare(Object left, Object right) {
            throw refused("compareTo", left);
        }

        @Override
        public String text(Object object) {
            throw refused("toString", object);
        }
    };

    private static SecurityException refused(String member, Object object) {
        return new SecurityException(object.getClass().getName() + ": " + member + " is not granted");
    }
}
