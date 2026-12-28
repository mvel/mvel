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

import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;

import java.util.List;
import java.util.Set;

/**
 * Writes types with their type arguments as a class file has them (JVMS 4.7.9.1). The JVM does not need them, but
 * reflection reads them: {@code new TypeReference<List<String>>() {}} exists for nothing else.
 */
final class Signatures {

    /** The type variables that may be named: those of the class and the method being compiled. */
    private final Set<String> variables;

    Signatures(Set<String> variables) {
        this.variables = variables;
    }

    /** {@code <T:Ljava/lang/Object;U:Ljava/lang/Object;>}, or nothing if there are none. All are without bounds. */
    static String parameters(List<String> names) {
        if (names.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<");
        names.forEach(name -> sb.append(name).append(":Ljava/lang/Object;"));
        return sb.append('>').toString();
    }

    /**
     * Type parameters with their bounds, as the JVM spec requires. {@code <T:Ljava/lang/Comparable<TT;>;>}
     * for {@code <T extends Comparable<T>>}. Interface bounds use {@code :} as separator between the class
     * bound (which may be empty) and each interface bound.
     */
    static String parametersWithBounds(List<com.github.javaparser.ast.type.TypeParameter> params, Signatures sig) {
        if (params.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<");
        for (com.github.javaparser.ast.type.TypeParameter p : params) {
            sb.append(p.getNameAsString()).append(':');
            if (p.getTypeBound().isEmpty()) {
                sb.append("Ljava/lang/Object;");
            } else {
                for (int i = 0; i < p.getTypeBound().size(); i++) {
                    if (i > 0) {
                        sb.append(':');
                    }
                    try {
                        sb.append(sig.of(p.getTypeBound().get(i).resolve()));
                    } catch (RuntimeException e) {
                        sb.append("Ljava/lang/Object;");
                    }
                }
            }
        }
        return sb.append('>').toString();
    }

    /** Whether the type says more than its erasure. */
    static boolean isGeneric(ResolvedType t) {
        if (t.isArray()) {
            return isGeneric(t.asArrayType().getComponentType());
        }
        return t.isTypeVariable() || (t.isReferenceType() && hasArguments(t.asReferenceType()));
    }

    private static boolean hasArguments(ResolvedReferenceType t) {
        return !t.typeParametersValues().isEmpty() && !t.isRawType();
    }

    String of(ResolvedType t) {
        if (t.isArray()) {
            return "[" + of(t.asArrayType().getComponentType());
        }
        if (t.isTypeVariable()) {
            String name = t.asTypeParameter().getName();
            if (!variables.contains(name)) {
                throw new UnsupportedConstructException("signature", "the type variable " + name);
            }
            return "T" + name + ";";
        }
        if (t.isWildcard()) {
            return !t.asWildcard().isBounded() ? "*" : (t.asWildcard().isExtends() ? "+" : "-") + of(t.asWildcard().getBoundedType());
        }
        if (!t.isReferenceType() || !hasArguments(t.asReferenceType())) {
            return JvmTypes.erase(t).getDescriptor();
        }
        ResolvedReferenceTypeDeclaration d = t.asReferenceType().getTypeDeclaration()
                .orElseThrow(() -> new UnsupportedConstructException("signature", t.describe()));
        StringBuilder sb = new StringBuilder("L").append(JvmTypes.internalName(d)).append('<');
        t.asReferenceType().typeParametersValues().forEach(argument -> sb.append(of(argument)));
        return sb.append(">;").toString();
    }
}
