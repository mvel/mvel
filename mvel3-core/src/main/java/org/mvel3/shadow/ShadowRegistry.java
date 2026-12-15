package org.mvel3.shadow;


public class ShadowRegistry {

    private static final java.lang.ref.Cleaner CLEANER = java.lang.ref.Cleaner.create();

    private volatile java.util.Map<Class<?>, ShadowSchema>                       schemas = java.util.Map.of();
    private final    java.util.concurrent.ConcurrentHashMap<IdentityKey, Shadow> shadows = new java.util.concurrent.ConcurrentHashMap<>();

    public synchronized void register(ShadowSchema schema) {
        var copy = new java.util.HashMap<>(schemas);
        copy.put(schema.pojoClass(), schema);
        schemas = java.util.Map.copyOf(copy);
    }

    public ShadowSchema schemaFor(Class<?> clazz) {
        return schemas.get(clazz);
    }

    public void attach(Object pojo, Shadow shadow) {
        IdentityKey key = new IdentityKey(pojo);
        shadows.put(key, shadow);
        CLEANER.register(pojo, () -> shadows.remove(key));
    }

    public Shadow get(Object pojo) {
        Shadow shadow = shadows.get(new IdentityKey(pojo));
        if (shadow == null) {
            throw new ShadowNotAttachedException(
                    "No shadow attached to instance of " + pojo.getClass().getName() +
                    " — call registry.attach(pojo, shadow) before evaluation");
        }
        return shadow;
    }

    static class IdentityKey extends java.lang.ref.WeakReference<Object> {
        private final int hash;

        IdentityKey(Object referent) {
            super(referent);
            this.hash = System.identityHashCode(referent);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {return true;}
            if (!(obj instanceof IdentityKey other)) {return false;}
            Object a = this.get();
            return a != null && a == other.get();
        }
    }
}

