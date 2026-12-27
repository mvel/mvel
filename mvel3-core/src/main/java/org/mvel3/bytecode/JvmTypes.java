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

import com.github.javaparser.ast.DataKey;
import com.github.javaparser.ast.Node;
import com.github.javaparser.resolution.declarations.ResolvedMethodLikeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.types.ResolvedIntersectionType;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Type;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * From the types of the symbol solver to the types of the JVM, and the conversions of the Java language
 * between JVM types: boxing, unboxing, and the widening of numbers.
 */
final class JvmTypes {

    static final Type OBJECT = Type.getObjectType("java/lang/Object");
    static final Type STRING = Type.getObjectType("java/lang/String");
    static final Type THROWABLE = Type.getObjectType("java/lang/Throwable");

    private static final Map<String, Type> PRIMITIVE_OF_WRAPPER = Map.of(
            "java/lang/Boolean", Type.BOOLEAN_TYPE,
            "java/lang/Byte", Type.BYTE_TYPE,
            "java/lang/Character", Type.CHAR_TYPE,
            "java/lang/Short", Type.SHORT_TYPE,
            "java/lang/Integer", Type.INT_TYPE,
            "java/lang/Long", Type.LONG_TYPE,
            "java/lang/Float", Type.FLOAT_TYPE,
            "java/lang/Double", Type.DOUBLE_TYPE);

    private JvmTypes() {
    }

    // -------------------------------------------------------------------------------------- erasure

    /** The JVM type that a resolved type erases to. */
    static Type erase(ResolvedType t) {
        return erase(t, new HashSet<>());
    }

    private static Type erase(ResolvedType t, Set<String> seenVariables) {
        if (t.isPrimitive()) {
            switch (t.asPrimitive()) {
                case BOOLEAN: return Type.BOOLEAN_TYPE;
                case BYTE: return Type.BYTE_TYPE;
                case CHAR: return Type.CHAR_TYPE;
                case SHORT: return Type.SHORT_TYPE;
                case INT: return Type.INT_TYPE;
                case LONG: return Type.LONG_TYPE;
                case FLOAT: return Type.FLOAT_TYPE;
                default: return Type.DOUBLE_TYPE;
            }
        }
        if (t.isVoid()) {
            return Type.VOID_TYPE;
        }
        if (t.isNull()) {
            return OBJECT;
        }
        if (t.isArray()) {
            return Type.getType("[" + erase(t.asArrayType().getComponentType(), seenVariables).getDescriptor());
        }
        if (t.isReferenceType()) {
            ResolvedReferenceType r = t.asReferenceType();
            Optional<ResolvedReferenceTypeDeclaration> d = r.getTypeDeclaration();
            if (d.isPresent()) {
                return Type.getObjectType(internalName(d.get()));
            }
            return Type.getObjectType(r.getQualifiedName().replace('.', '/'));
        }
        if (t.isTypeVariable()) {
            ResolvedTypeParameterDeclaration p = t.asTypeParameter();
            // A bound may name the variable itself, as in T extends Comparable<T>.
            if (seenVariables.add(p.getContainerId() + "#" + p.getName())) {
                for (ResolvedTypeParameterDeclaration.Bound b : p.getBounds()) {
                    if (b.isExtends()) {
                        return erase(b.getType(), seenVariables);
                    }
                }
            }
            return OBJECT;
        }
        if (t.isWildcard()) {
            if (t.asWildcard().isExtends()) {
                return erase(t.asWildcard().getBoundedType(), seenVariables);
            }
            return OBJECT;
        }
        if (t.isConstraint()) {
            return erase(t.asConstraintType().getBound(), seenVariables);
        }
        if (t instanceof ResolvedIntersectionType) {
            List<ResolvedType> elements = ((ResolvedIntersectionType) t).getElements();
            return elements.isEmpty() ? OBJECT : erase(elements.get(0), seenVariables);
        }
        if (t.isUnionType()) {
            return t.asUnionType().getCommonAncestor().map(a -> erase(a, seenVariables)).orElse(THROWABLE);
        }
        throw new UnsupportedConstructException("type", t.describe());
    }

    /** On the node that declares a local or anonymous class: its internal name, which nothing in the source says. */
    static final DataKey<String> NAME_OF_CLASS = new DataKey<>() { };

    /** {@code java/util/Map$Entry} for the declaration of {@code java.util.Map.Entry}. */
    static String internalName(ResolvedReferenceTypeDeclaration d) {
        Node node = d.toAst().orElse(null);
        if (node != null && node.containsData(NAME_OF_CLASS)) {
            return node.getData(NAME_OF_CLASS);
        }
        String pkg = d.getPackageName();
        String cls = d.getClassName().replace('.', '$');
        return pkg == null || pkg.isEmpty() ? cls : pkg.replace('.', '/') + "/" + cls;
    }

    /** The descriptor of a method or constructor as it is declared, erased. */
    static String descriptor(ResolvedMethodLikeDeclaration m, Type returnType) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < m.getNumberOfParams(); i++) {
            Type p = erase(m.getParam(i).getType());
            if (m.getParam(i).isVariadic() && p.getSort() != Type.ARRAY) {
                p = Type.getType("[" + p.getDescriptor());
            }
            sb.append(p.getDescriptor());
        }
        return sb.append(')').append(returnType.getDescriptor()).toString();
    }

    // ------------------------------------------------------------------------------------- kinds of type

    static boolean isReference(Type t) {
        return t.getSort() == Type.OBJECT || t.getSort() == Type.ARRAY;
    }

    static boolean isPrimitive(Type t) {
        return t.getSort() != Type.OBJECT && t.getSort() != Type.ARRAY && t.getSort() != Type.VOID && t.getSort() != Type.METHOD;
    }

    static boolean isNumeric(Type t) {
        return isPrimitive(t) && t.getSort() != Type.BOOLEAN;
    }

    static boolean isIntegral(Type t) {
        return isNumeric(t) && t.getSort() != Type.FLOAT && t.getSort() != Type.DOUBLE;
    }

    static boolean isString(Type t) {
        return t.getSort() == Type.OBJECT && "java/lang/String".equals(t.getInternalName());
    }

    static boolean isNull(Ir.Expr e) {
        return e instanceof Ir.Const && ((Ir.Const) e).value == null;
    }

    /** The primitive type that a wrapper class boxes, or null if the type is not a wrapper class. */
    static Type unboxed(Type t) {
        return t.getSort() == Type.OBJECT ? PRIMITIVE_OF_WRAPPER.get(t.getInternalName()) : null;
    }

    static Type wrapper(Type primitive) {
        switch (primitive.getSort()) {
            case Type.BOOLEAN: return Type.getObjectType("java/lang/Boolean");
            case Type.BYTE: return Type.getObjectType("java/lang/Byte");
            case Type.CHAR: return Type.getObjectType("java/lang/Character");
            case Type.SHORT: return Type.getObjectType("java/lang/Short");
            case Type.INT: return Type.getObjectType("java/lang/Integer");
            case Type.LONG: return Type.getObjectType("java/lang/Long");
            case Type.FLOAT: return Type.getObjectType("java/lang/Float");
            case Type.DOUBLE: return Type.getObjectType("java/lang/Double");
            default: throw new IllegalArgumentException("Not a primitive type: " + primitive);
        }
    }

    static Ir.Expr box(Ir.Expr e) {
        Type w = wrapper(e.type);
        return new Ir.Call(Ir.CallKind.STATIC, w.getInternalName(), "valueOf",
                           "(" + e.type.getDescriptor() + ")" + w.getDescriptor(), false, null, List.of(e)).at(e.line);
    }

    /** Unboxes a value whose type is a wrapper class. */
    static Ir.Expr unbox(Ir.Expr e) {
        Type p = unboxed(e.type);
        return new Ir.Call(Ir.CallKind.VIRTUAL, e.type.getInternalName(), p.getClassName() + "Value",
                           "()" + p.getDescriptor(), false, e, List.of()).at(e.line);
    }

    /** The type of an arithmetic operation on two numbers (JLS 5.6.2). */
    static Type binaryPromotion(Type a, Type b) {
        if (a.getSort() == Type.DOUBLE || b.getSort() == Type.DOUBLE) {
            return Type.DOUBLE_TYPE;
        }
        if (a.getSort() == Type.FLOAT || b.getSort() == Type.FLOAT) {
            return Type.FLOAT_TYPE;
        }
        if (a.getSort() == Type.LONG || b.getSort() == Type.LONG) {
            return Type.LONG_TYPE;
        }
        return Type.INT_TYPE;
    }

    /** The type of an arithmetic operation on one number (JLS 5.6.1). */
    static Type unaryPromotion(Type a) {
        return binaryPromotion(a, Type.INT_TYPE);
    }
}
