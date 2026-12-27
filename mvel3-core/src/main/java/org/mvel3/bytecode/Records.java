/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.bytecode;

import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** What a record has that is not in the source: a method for each component, and those that every object has (JLS 8.10.3). */
final class Records {

    static final String RECORD = "java/lang/Record";

    /** The names of methods without parameters that every object has (JLS 8.10.1). */
    static final Set<String> CANNOT_BE_COMPONENTS = Set.of("clone", "finalize", "getClass", "hashCode", "notify", "notifyAll", "toString", "wait");

    private static final Handle OBJECT_METHODS = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/runtime/ObjectMethods", "bootstrap",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/TypeDescriptor;Ljava/lang/Class;Ljava/lang/String;"
            + "[Ljava/lang/invoke/MethodHandle;)Ljava/lang/Object;", false);

    private Records() {
    }

    /** @param written the methods that are in the source */
    static void addMethods(Ir.ClassDef cls, Map<Ir.MethodDef, MethodDeclaration> written) {
        List<Ir.MethodDef> own = new ArrayList<>(cls.methods);
        for (Ir.FieldDef component : cls.components) {
            Ir.MethodDef accessor = find(own, component.name, "()");
            if (accessor == null) {
                Ir.MethodDef def = declare(cls, component.name, "()" + component.descriptor, Opcodes.ACC_PUBLIC);
                def.signature = component.signature == null ? null : "()" + component.signature;
                Type type = Type.getType(component.descriptor);
                def.body.add(new Ir.Return(new Ir.FieldLoad(cls.name, component.name, type, new Ir.LocalLoad(self(cls)))));
            } else {
                checkAccessor(accessor, component, written.get(accessor));
            }
        }
        addMethodOfAll(cls, own, "toString", "()", "Ljava/lang/String;");
        addMethodOfAll(cls, own, "hashCode", "()", "I");
        addMethodOfAll(cls, own, "equals", "(Ljava/lang/Object;)", "Z");
    }

    /** Refuses what JLS 8.10.3 does. */
    private static void checkAccessor(Ir.MethodDef accessor, Ir.FieldDef component, MethodDeclaration source) {
        ResolvedType type = source.getType().isPrimitiveType() || source.getType().isVoidType() ? null : source.getType().resolve();
        boolean isSameType = accessor.descriptor.equals("()" + component.descriptor)
                             && (type == null || !Signatures.isGeneric(type) ? component.signature == null
                                                                             : ("()" + component.signature).equals(accessor.signature));
        if (!isSameType || (accessor.access & Opcodes.ACC_PUBLIC) == 0 || (accessor.access & Opcodes.ACC_STATIC) != 0
            || !accessor.exceptions.isEmpty() || !source.getTypeParameters().isEmpty()) {
            throw new UnsupportedConstructException("record", "accessor " + component.name);
        }
    }

    /** Whether the parameters of a constructor are the components, by type and name. */
    static boolean areSame(NodeList<Parameter> parameters, NodeList<Parameter> components) {
        for (int i = 0; i < components.size(); i++) {
            Parameter p = parameters.get(i);
            Parameter c = components.get(i);
            if (!p.getName().equals(c.getName()) || p.isVarArgs() != c.isVarArgs() || !p.getType().equals(c.getType())) {
                return false;
            }
        }
        return true;
    }

    private static void addMethodOfAll(Ir.ClassDef cls, List<Ir.MethodDef> own, String name, String parameters, String result) {
        if (find(own, name, parameters) != null) {
            return;
        }
        Ir.MethodDef def = declare(cls, name, parameters + result, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL);
        List<Ir.Expr> passed = new ArrayList<>(List.of(new Ir.LocalLoad(self(cls))));
        if (!parameters.equals("()")) {
            Ir.Local other = new Ir.Local("o", Type.getArgumentTypes(def.descriptor)[0], 1, true);
            def.params.add(other);
            def.firstFreeSlot = 2;
            passed.add(new Ir.LocalLoad(other));
        }
        List<Object> arguments = new ArrayList<>();
        arguments.add(Type.getObjectType(cls.name));
        arguments.add(cls.components.stream().map(c -> c.name).collect(Collectors.joining(";")));
        cls.components.forEach(c -> arguments.add(new Handle(Opcodes.H_GETFIELD, cls.name, c.name, c.descriptor, false)));
        def.body.add(new Ir.Return(new Ir.Dynamic(name, "(L" + cls.name + ";" + def.descriptor.substring(1), OBJECT_METHODS, arguments.toArray(), passed)));
    }

    private static Ir.MethodDef declare(Ir.ClassDef cls, String name, String descriptor, int access) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = name;
        def.access = access;
        def.descriptor = descriptor;
        def.body = new Ir.Block();
        def.firstFreeSlot = 1;
        cls.methods.add(def);
        return def;
    }

    private static Ir.Local self(Ir.ClassDef cls) {
        return new Ir.Local("this", Type.getObjectType(cls.name), 0, true);
    }

    private static Ir.MethodDef find(List<Ir.MethodDef> methods, String name, String parameters) {
        return methods.stream().filter(m -> m.name.equals(name) && m.descriptor.startsWith(parameters)).findFirst().orElse(null);
    }
}
