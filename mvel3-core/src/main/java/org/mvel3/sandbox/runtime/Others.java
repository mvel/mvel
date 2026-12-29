package org.mvel3.sandbox.runtime;

/** Compares and prints what is no value: objects of the host whose class has methods of its own for it, and objects of the script. Whether that is allowed is a question to the policy. */
public interface Others {

    boolean equal(Object left, Object right);

    int hash(Object object);

    int compare(Object left, Object right);

    String text(Object object);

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

        private SecurityException refused(String member, Object object) {
            return new SecurityException(object.getClass().getName() + ": " + member + " is not granted");
        }
    };
}
