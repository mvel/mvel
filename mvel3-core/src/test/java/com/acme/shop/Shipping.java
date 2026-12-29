package com.acme.shop;

/** Types that have more than one supertype, or are not simple to implement. */
public final class Shipping {
    private Shipping() {}

    public interface Sender {
        String PREFIX = "S";

        String getSender();

        static String help() {
            return "";
        }
    }

    public interface Receiver {
        String PREFIX = "R";

        String getReceiver();
    }

    /** With a grant for each of its supertypes, a property could mean two things. */
    public static class Parcel implements Sender, Receiver {
        @Override
        public String getSender() {
            return "Ada";
        }

        @Override
        public String getReceiver() {
            return "Grace";
        }
    }

    public static class Tracked extends Parcel {}

    /** A template: what it leaves open is protected. */
    public abstract static class Carrier {
        public abstract String name();

        protected abstract void load(Parcel parcel);

        protected void unload() {}
    }

    public abstract static class LocalCarrier {
        abstract void load();
    }

    public interface Listener<T> {
        void on(T event);
    }

    /** One method, repeated with its type. */
    public interface ParcelListener extends Listener<Parcel> {
        @Override
        void on(Parcel event);
    }

    /** Two methods, so no lambda can implement it. */
    public interface TwoListeners extends Listener<String> {
        void on(Integer event);
    }

    public interface Extension {
        void install(ClassLoader loader);
    }

    public static class Base {
        public String label = "of the base";
    }

    public static class Hiding extends Base {
        @SuppressWarnings("unused")
        private final String label = "hides the other one";
    }
}
