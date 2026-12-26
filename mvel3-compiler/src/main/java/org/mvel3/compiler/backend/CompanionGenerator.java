package org.mvel3.compiler.backend;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import org.mvel3.trait.Cardinality;
import org.mvel3.trait.PropertyDescriptor;
import org.mvel3.trait.TypeDescriptor;

public class CompanionGenerator {

    public CompilationUnit generate(TypeDescriptor td) {
        CompilationUnit cu = new CompilationUnit();

        String fqn = td.name();
        int lastDot = fqn.lastIndexOf('.');
        String simpleName;
        if (lastDot >= 0) {
            cu.setPackageDeclaration(fqn.substring(0, lastDot));
            simpleName = fqn.substring(lastDot + 1);
        } else {
            simpleName = fqn;
        }

        ClassOrInterfaceDeclaration iface = cu.addInterface(simpleName, Modifier.Keyword.PUBLIC);

        for (String supertype : td.supertypes()) {
            String superSimpleName = supertype.contains(".")
                    ? supertype.substring(supertype.lastIndexOf('.') + 1) : supertype;
            iface.addExtendedType(new ClassOrInterfaceType(null, superSimpleName));
        }

        for (PropertyDescriptor prop : td.properties().values()) {
            String returnType = javaType(prop);
            String getterName = "get" + capitalize(prop.name());
            iface.addMethod(getterName, Modifier.Keyword.PUBLIC)
                    .setType(returnType)
                    .removeBody();

            if (prop.writable()) {
                String setterName = "set" + capitalize(prop.name());
                iface.addMethod(setterName, Modifier.Keyword.PUBLIC)
                        .setType("void")
                        .addParameter(returnType, prop.name())
                        .removeBody();
            }
        }

        return cu;
    }

    private static String javaType(PropertyDescriptor prop) {
        String baseType = simpleType(prop.typeName());
        return switch (prop.cardinality()) {
            case SINGLE -> baseType;
            case LIST -> "java.util.List<" + baseType + ">";
            case SET -> "java.util.Set<" + baseType + ">";
            case MAP -> "java.util.Map<String, " + baseType + ">";
        };
    }

    private static String simpleType(String fqn) {
        if (fqn.startsWith("java.lang.")) {
            return fqn.substring("java.lang.".length());
        }
        return fqn;
    }

    private static String capitalize(String s) {
        if (s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
