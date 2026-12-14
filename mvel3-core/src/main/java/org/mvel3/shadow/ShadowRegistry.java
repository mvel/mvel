package org.mvel3.shadow;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

public class ShadowRegistry {
    private final Map<Class<?>, ShadowSchema> schemas = new HashMap<>();
    private final IdentityHashMap<Object, Shadow> shadows = new IdentityHashMap<>();

    public void register(ShadowSchema schema) {
        schemas.put(schema.pojoClass(), schema);
    }

    public ShadowSchema schemaFor(Class<?> clazz) {
        return schemas.get(clazz);
    }

    public void attach(Object pojo, Shadow shadow) {
        shadows.put(pojo, shadow);
    }

    public Shadow get(Object pojo) {
        Shadow shadow = shadows.get(pojo);
        if (shadow == null) {
            throw new ShadowNotAttachedException(
                    "No shadow attached to instance of " + pojo.getClass().getName() +
                    " — call registry.attach(pojo, shadow) before evaluation");
        }
        return shadow;
    }
}
