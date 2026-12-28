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

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.List;

/**
 * What an enum has that is not in the source: the $VALUES array, values(), valueOf(), and the
 * static initialiser that creates the constants (JLS 8.9).
 */
final class Enums {

    static final String ENUM = "java/lang/Enum";

    private Enums() {
    }

    static void addSynthetics(Ir.ClassDef cls, List<String> constantNames) {
        Type enumType = Type.getObjectType(cls.name);
        Type arrayType = Type.getType("[L" + cls.name + ";");

        addValuesField(cls, arrayType);
        addValuesMethod(cls, enumType, arrayType);
        addValueOfMethod(cls, enumType);
        addClinit(cls, enumType, arrayType, constantNames);
    }

    private static void addValuesField(Ir.ClassDef cls, Type arrayType) {
        Ir.FieldDef field = new Ir.FieldDef();
        field.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC;
        field.name = "$VALUES";
        field.descriptor = arrayType.getDescriptor();
        cls.fields.add(field);
    }

    private static void addValuesMethod(Ir.ClassDef cls, Type enumType, Type arrayType) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "values";
        def.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        def.descriptor = "()" + arrayType.getDescriptor();
        def.body = new Ir.Block();
        def.firstFreeSlot = 0;
        Ir.FieldLoad valuesField = new Ir.FieldLoad(cls.name, "$VALUES", arrayType, null);
        Ir.Call clone = new Ir.Call(Ir.CallKind.VIRTUAL, arrayType.getInternalName(), "clone",
                "()Ljava/lang/Object;", false, valuesField, List.of());
        def.body.add(new Ir.Return(new Ir.Cast(clone, arrayType)));
        cls.methods.add(def);
    }

    private static void addValueOfMethod(Ir.ClassDef cls, Type enumType) {
        Ir.MethodDef def = new Ir.MethodDef();
        def.name = "valueOf";
        def.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        def.descriptor = "(Ljava/lang/String;)L" + cls.name + ";";
        def.body = new Ir.Block();
        Ir.Local nameParam = new Ir.Local("name", Type.getObjectType("java/lang/String"), 0, false);
        def.params.add(nameParam);
        def.firstFreeSlot = 1;
        Ir.Call call = new Ir.Call(Ir.CallKind.STATIC, ENUM, "valueOf",
                "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Enum;", false, null,
                List.of(new Ir.Const(enumType, Type.getType(Class.class)), new Ir.LocalLoad(nameParam)));
        def.body.add(new Ir.Return(new Ir.Cast(call, enumType)));
        cls.methods.add(def);
    }

    private static void addClinit(Ir.ClassDef cls, Type enumType, Type arrayType, List<String> constantNames) {
        Ir.MethodDef clinit = findOrCreateClinit(cls);
        Ir.Block block = clinit.body;

        List<Ir.Expr> arrayElements = new ArrayList<>();
        for (int i = 0; i < constantNames.size(); i++) {
            String name = constantNames.get(i);
            Ir.New newConst = new Ir.New(cls.name,
                    "(Ljava/lang/String;I)V",
                    List.of(new Ir.Const(name, Type.getObjectType("java/lang/String")),
                            new Ir.Const(i, Type.INT_TYPE)));
            Ir.FieldStore store = new Ir.FieldStore(cls.name, name, enumType, null, newConst);
            block.statements.add(0, new Ir.ExprStmt(store));
            arrayElements.add(new Ir.FieldLoad(cls.name, name, enumType, null));
        }

        Ir.ArrayInit init = new Ir.ArrayInit(arrayType, arrayElements);
        Ir.FieldStore storeValues = new Ir.FieldStore(cls.name, "$VALUES", arrayType, null, init);
        block.statements.add(constantNames.size(), new Ir.ExprStmt(storeValues));
    }

    private static Ir.MethodDef findOrCreateClinit(Ir.ClassDef cls) {
        for (Ir.MethodDef m : cls.methods) {
            if ("<clinit>".equals(m.name)) {
                return m;
            }
        }
        Ir.MethodDef clinit = new Ir.MethodDef();
        clinit.name = "<clinit>";
        clinit.access = Opcodes.ACC_STATIC;
        clinit.descriptor = "()V";
        clinit.body = new Ir.Block();
        clinit.body.add(new Ir.Return(null));
        clinit.firstFreeSlot = 0;
        cls.methods.add(clinit);
        return clinit;
    }
}
