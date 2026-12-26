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

import com.github.javaparser.ast.CompilationUnit;
import org.mvel3.bytecode.ir.Ir;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Compiles a compilation unit of plain Java, as the MVEL rewriter leaves it, to class files, without
 * printing it as source and without javac.
 *
 * <p>The unit must have a symbol resolver attached, as every unit the transpiler produces has.
 */
public final class BytecodeCompiler {

    private BytecodeCompiler() {
    }

    /**
     * @param sourceFile the name stack traces and debuggers show for the code, or null
     * @return class files by binary class name ({@code org.example.Foo})
     * @throws UnsupportedConstructException if the unit holds something this backend cannot compile yet;
     *                                       nothing has been produced then, and the unit is unchanged
     */
    public static Map<String, byte[]> compile(CompilationUnit unit, ClassLoader classLoader, String sourceFile) {
        ClassHierarchy hierarchy = new ClassHierarchy(classLoader);
        List<Ir.ClassDef> classes;
        try {
            classes = new IrBuilder(hierarchy, sourceFile).build(unit);
        } catch (UnsupportedConstructException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            // The symbol solver fails in many ways on code it does not understand. None of them is fatal
            // here: the caller has another way to compile the unit.
            throw new UnsupportedConstructException("builder failure", e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
        IrEmitter emitter = new IrEmitter(hierarchy);
        Map<String, byte[]> result = new LinkedHashMap<>();
        for (Ir.ClassDef c : classes) {
            try {
                result.put(c.name.replace('/', '.'), emitter.emit(c));
            } catch (RuntimeException e) {
                throw new UnsupportedConstructException("emitter failure", e.getClass().getSimpleName() + ": " + e.getMessage(), e);
            }
        }
        return result;
    }
}
