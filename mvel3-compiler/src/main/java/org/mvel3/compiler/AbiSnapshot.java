package org.mvel3.compiler;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.type.ClassOrInterfaceType;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class AbiSnapshot {

    public static String computeFileAbi(CompilationUnit cu) {
        List<String> typeAbis = new ArrayList<>();
        for (TypeDeclaration<?> td : cu.getTypes()) {
            typeAbis.add(computeTypeAbi(td));
        }
        typeAbis.sort(String::compareTo);
        return sha256(String.join("\n", typeAbis));
    }

    public static String computeTypeAbi(TypeDeclaration<?> td) {
        StringBuilder sb = new StringBuilder();

        if (td instanceof ClassOrInterfaceDeclaration cid) {
            appendClassAbi(sb, cid);
        } else if (td instanceof EnumDeclaration ed) {
            appendEnumAbi(sb, ed);
        } else if (td instanceof RecordDeclaration rd) {
            appendRecordAbi(sb, rd);
        }

        return sha256(sb.toString());
    }

    private static void appendClassAbi(StringBuilder sb, ClassOrInterfaceDeclaration cid) {
        sb.append(cid.isInterface() ? "INTERFACE " : "CLASS ");
        sb.append(cid.getNameAsString());
        appendModifiers(sb, cid.getModifiers());
        sb.append('\n');

        if (!cid.getExtendedTypes().isEmpty()) {
            sb.append("EXTENDS ");
            sb.append(cid.getExtendedTypes().stream()
                    .map(ClassOrInterfaceType::asString)
                    .sorted()
                    .collect(Collectors.joining(",")));
            sb.append('\n');
        }

        if (!cid.getImplementedTypes().isEmpty()) {
            sb.append("IMPLEMENTS ");
            sb.append(cid.getImplementedTypes().stream()
                    .map(ClassOrInterfaceType::asString)
                    .sorted()
                    .collect(Collectors.joining(",")));
            sb.append('\n');
        }

        if (!cid.getPermittedTypes().isEmpty()) {
            sb.append("PERMITS ");
            sb.append(cid.getPermittedTypes().stream()
                    .map(ClassOrInterfaceType::asString)
                    .sorted()
                    .collect(Collectors.joining(",")));
            sb.append('\n');
        }

        appendMembers(sb, cid);
    }

    private static void appendEnumAbi(StringBuilder sb, EnumDeclaration ed) {
        sb.append("ENUM ").append(ed.getNameAsString());
        appendModifiers(sb, ed.getModifiers());
        sb.append('\n');

        List<String> constants = ed.getEntries().stream()
                .map(EnumConstantDeclaration::getNameAsString)
                .sorted()
                .toList();
        for (String c : constants) {
            sb.append("CONST ").append(c).append('\n');
        }

        if (!ed.getImplementedTypes().isEmpty()) {
            sb.append("IMPLEMENTS ");
            sb.append(ed.getImplementedTypes().stream()
                    .map(ClassOrInterfaceType::asString)
                    .sorted()
                    .collect(Collectors.joining(",")));
            sb.append('\n');
        }

        appendMembers(sb, ed);
    }

    private static void appendRecordAbi(StringBuilder sb, RecordDeclaration rd) {
        sb.append("RECORD ").append(rd.getNameAsString());
        appendModifiers(sb, rd.getModifiers());
        sb.append('\n');

        sb.append("COMPONENTS ");
        sb.append(rd.getParameters().stream()
                .map(p -> p.getTypeAsString() + " " + p.getNameAsString())
                .collect(Collectors.joining(",")));
        sb.append('\n');

        if (!rd.getImplementedTypes().isEmpty()) {
            sb.append("IMPLEMENTS ");
            sb.append(rd.getImplementedTypes().stream()
                    .map(ClassOrInterfaceType::asString)
                    .sorted()
                    .collect(Collectors.joining(",")));
            sb.append('\n');
        }

        appendMembers(sb, rd);
    }

    private static void appendMembers(StringBuilder sb, TypeDeclaration<?> td) {
        List<String> memberLines = new ArrayList<>();

        for (BodyDeclaration<?> member : td.getMembers()) {
            if (member instanceof FieldDeclaration fd) {
                if (isPrivate(fd.getModifiers())) continue;
                for (VariableDeclarator vd : fd.getVariables()) {
                    String mods = modifierString(fd.getModifiers());
                    memberLines.add("FIELD " + mods + vd.getTypeAsString() + " " + vd.getNameAsString());
                }
            } else if (member instanceof MethodDeclaration md) {
                if (isPrivate(md.getModifiers())) continue;
                String mods = modifierString(md.getModifiers());
                String params = md.getParameters().stream()
                        .map(p -> p.getTypeAsString())
                        .collect(Collectors.joining(","));
                memberLines.add("METHOD " + mods + md.getTypeAsString() + " " + md.getNameAsString() + "(" + params + ")");
            } else if (member instanceof ConstructorDeclaration cd) {
                if (isPrivate(cd.getModifiers())) continue;
                String mods = modifierString(cd.getModifiers());
                String params = cd.getParameters().stream()
                        .map(p -> p.getTypeAsString())
                        .collect(Collectors.joining(","));
                memberLines.add("CONSTRUCTOR " + mods + "(" + params + ")");
            }
        }

        memberLines.sort(String::compareTo);
        for (String line : memberLines) {
            sb.append(line).append('\n');
        }
    }

    private static void appendModifiers(StringBuilder sb, com.github.javaparser.ast.NodeList<Modifier> modifiers) {
        List<String> mods = modifiers.stream()
                .map(m -> m.getKeyword().asString())
                .filter(m -> !m.equals("private"))
                .sorted()
                .toList();
        if (!mods.isEmpty()) {
            sb.append(' ').append(String.join(" ", mods));
        }
    }

    private static String modifierString(com.github.javaparser.ast.NodeList<Modifier> modifiers) {
        List<String> mods = modifiers.stream()
                .map(m -> m.getKeyword().asString())
                .filter(m -> !m.equals("private"))
                .sorted()
                .toList();
        return mods.isEmpty() ? "" : String.join(" ", mods) + " ";
    }

    private static boolean isPrivate(com.github.javaparser.ast.NodeList<Modifier> modifiers) {
        return modifiers.stream()
                .anyMatch(m -> m.getKeyword() == Modifier.Keyword.PRIVATE);
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
