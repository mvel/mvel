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
import com.github.javaparser.ast.DataKey;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.TypeExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.printer.DefaultPrettyPrinter;
import com.github.javaparser.printer.configuration.DefaultPrinterConfiguration;
import org.mvel3.parser.ast.visitor.MvelCloneVisitor;
import org.mvel3.parser.printer.MVELPrintVisitor;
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
     *                                       nothing has been produced then. The unit is never changed
     */
    public static List<Ir.ClassDef> buildIr(CompilationUnit unit, ClassLoader classLoader, String sourceFile) {
        ClassHierarchy hierarchy = new ClassHierarchy(classLoader);
        try {
            return new IrBuilder(hierarchy, sourceFile).build(solvable(unit));
        } catch (UnsupportedConstructException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new UnsupportedConstructException("builder failure", e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    public static Map<String, byte[]> compile(CompilationUnit unit, ClassLoader classLoader, String sourceFile) {
        ClassHierarchy hierarchy = new ClassHierarchy(classLoader);
        List<Ir.ClassDef> classes;
        try {
            classes = new IrBuilder(hierarchy, sourceFile).build(solvable(unit));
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
                result.put(c.name.replace('/', '.'), emitter.emit(c, classes));
            } catch (RuntimeException e) {
                throw new UnsupportedConstructException("emitter failure", e.getClass().getSimpleName() + ": " + e.getMessage(), e);
            }
        }
        return result;
    }

    /**
     * A copy of the unit that the symbol solver can work on. The unit as the rewriter leaves it defeats the
     * solver in two ways, neither of which matters to javac, which only ever sees the printed text:
     * <ul>
     * <li>A node the rewriter moved or built may not know its parent, or may sit in two places and know only
     *     one of them. The solver walks upwards from a node to find what a name means. In a copy every node
     *     has the one parent it was reached from.</li>
     * <li>The solver recognises a class written with its package ({@code java.util.Arrays.asList(..)}) by
     *     printing the expression and looking the text up. Names from MVEL source are nodes of MVEL's own,
     *     which the standard printer leaves out, so the solver looks for {@code .util.Arrays}. The copy
     *     prints with MVEL's printer.</li>
     * <li>In {@code String::trim} the solver takes String for a type only if the tree says it is one, and
     *     MVEL's parser, which cannot tell a class from a variable, says it is a name. The solver then looks
     *     for a trim that takes the string as its argument. In the copy such a name is a type.</li>
     * </ul>
     */
    public static CompilationUnit solvable(CompilationUnit unit) {
        CompilationUnit copy = copy(unit);
        for (MethodReferenceExpr reference : copy.findAll(MethodReferenceExpr.class)) {
            Expression scope = reference.getScope();
            ClassOrInterfaceType type = typeNamedBy(scope);
            if (type != null) {
                TypeExpr typeExpr = new TypeExpr(type);
                scope.getRange().ifPresent(range -> {
                    type.setRange(range);
                    typeExpr.setRange(range);
                });
                reference.setScope(typeExpr);
            }
        }
        // The solver has by now looked at the tree as it was before a change, so it gets a new one.
        if (Promotions.write(copy)) {
            copy = copy(copy);
        }
        while (Diamonds.fillOne(copy)) {
            copy = copy(copy);
        }
        return copy;
    }

    /**
     * A copy without the types that the solver has worked out so far. It keeps them in the nodes, a copy of
     * a node takes them over, and they are wrong where the tree was changed since.
     */
    private static CompilationUnit copy(CompilationUnit unit) {
        CompilationUnit copy = (CompilationUnit) unit.accept(new MvelCloneVisitor(), null);
        copy.walk(node -> {
            for (DataKey<?> key : List.copyOf(node.getDataKeys())) {
                if (node.getData(key) instanceof ResolvedType) {
                    node.removeData(key);
                }
            }
        });
        copy.printer(new DefaultPrettyPrinter(MVELPrintVisitor::new, new DefaultPrinterConfiguration()));
        return copy;
    }

    /** The type an expression before {@code ::} names, or null if the expression is a value or is not understood. */
    private static ClassOrInterfaceType typeNamedBy(Expression scope) {
        Expression root = scope;
        while (root instanceof FieldAccessExpr) {
            root = ((FieldAccessExpr) root).getScope();
        }
        if (!(root instanceof NameExpr)) {
            return null;
        }
        try {
            // The rewriter writes a class with its package as one name; only a plain name can be a variable.
            if (((NameExpr) root).getNameAsString().indexOf('.') < 0) {
                try {
                    IrBuilder.variableOf((NameExpr) root);
                    return null; // a variable or a field
                } catch (RuntimeException | StackOverflowError notAValue) {
                    // then a class or a package
                }
            }
            String text = scope.toString();
            ResolvedType resolved = scope.calculateResolvedType();
            if (!resolved.isReferenceType()) {
                return null;
            }
            // the type of a static field is not the class the text names
            String qualified = resolved.asReferenceType().getQualifiedName();
            if (!qualified.equals(text) && !qualified.endsWith("." + text)) {
                return null;
            }
            ClassOrInterfaceType type = null;
            for (String part : text.split("\\.")) {
                type = new ClassOrInterfaceType(type, part);
            }
            return type;
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }
}
