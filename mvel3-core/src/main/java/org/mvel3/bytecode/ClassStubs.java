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
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Writes a class as it is known before its methods are compiled. Loaded, it answers the questions about a class that
 * is being compiled in the way every other class does: what it extends, which methods it has, what they throw.
 */
final class ClassStubs {

    private ClassStubs() {
    }

    static byte[] write(Ir.ClassDef c) {
        ClassWriter cw = new ClassWriter(0);
        // public, so that the class loader of the stubs is no obstacle for one that extends another
        cw.visit(Opcodes.V17, c.access | Opcodes.ACC_PUBLIC, c.name, c.signature, c.superName, c.interfaces.toArray(new String[0]));
        for (Ir.FieldDef f : c.fields) {
            cw.visitField(f.access, f.name, f.descriptor, f.signature, null).visitEnd();
        }
        for (Ir.MethodDef m : c.methods) {
            MethodVisitor mv = cw.visitMethod(m.access, m.name, m.descriptor, m.signature, m.exceptions.toArray(new String[0]));
            if ((m.access & Opcodes.ACC_ABSTRACT) == 0) {
                mv.visitCode();
                mv.visitInsn(Opcodes.ACONST_NULL);
                mv.visitInsn(Opcodes.ATHROW);
                int size = (org.objectweb.asm.Type.getArgumentsAndReturnSizes(m.descriptor) >> 2) - ((m.access & Opcodes.ACC_STATIC) != 0 ? 1 : 0);
                mv.visitMaxs(1, size);
            }
            mv.visitEnd();
        }
        cw.visitEnd();
        return cw.toByteArray();
    }
}
