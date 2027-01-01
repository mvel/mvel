package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;

import java.util.HashMap;
import java.util.Map;

public final class IrInstance {

    private final Ir.ClassDef classDef;
    private final Map<String, Object> fields = new HashMap<>();

    public IrInstance(Ir.ClassDef classDef, Map<String, Ir.ClassDef> allClasses) {
        this.classDef = classDef;
        initDefaults(classDef, allClasses);
    }

    private void initDefaults(Ir.ClassDef def, Map<String, Ir.ClassDef> allClasses) {
        if (def.superName != null && !"java/lang/Object".equals(def.superName)) {
            Ir.ClassDef superDef = allClasses.get(def.superName);
            if (superDef != null) {
                initDefaults(superDef, allClasses);
            }
        }
        for (Ir.FieldDef f : def.fields) {
            if ((f.access & 0x0008) == 0) {
                fields.put(def.name + "." + f.name, defaultValue(f.descriptor));
            }
        }
    }

    private static Object defaultValue(String descriptor) {
        return switch (descriptor) {
            case "I", "B", "S" -> 0;
            case "J" -> 0L;
            case "F" -> 0.0f;
            case "D" -> 0.0;
            case "Z" -> false;
            case "C" -> '\0';
            default -> null;
        };
    }

    public Ir.ClassDef classDef() { return classDef; }

    public Object getField(String owner, String name) {
        return fields.get(owner + "." + name);
    }

    public void setField(String owner, String name, Object value) {
        fields.put(owner + "." + name, value);
    }

    public Ir.MethodDef findMethod(String name, String descriptor) {
        for (Ir.MethodDef m : classDef.methods) {
            if (m.name.equals(name) && m.descriptor.equals(descriptor)) return m;
        }
        return null;
    }

    @Override
    public String toString() {
        return classDef.name + "@" + Integer.toHexString(System.identityHashCode(this));
    }
}
