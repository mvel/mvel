package org.mvel3.compiler;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Antlr4ParseStart;

import static com.github.javaparser.ParserConfiguration.LanguageLevel.JAVA_17;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.parser.Providers.provider;

// Test cases for #788 ABI snapshot:
// 1. sameSourceProducesSameHash — determinism  [x]
// 2. privateMethodDoesNotAffectHash — boundary (private excluded)  [x]
// 3. addingPublicMethodChangesHash — correctness  [x]
// 4. reorderingMethodsDoesNotChangeHash — determinism (sorted)  [x]
// 5. changingFieldTypeChangesHash — correctness  [x]
// 6. addingSupertypeChangesHash — correctness  [x]
// 7. multipleTypesProduceCompositeHash — correctness  [x]
// 8. enumConstantsArePartOfAbi — correctness  [x]
// 9. recordComponentsArePartOfAbi — correctness  [x]

class AbiSnapshotTest {

    @Test
    void sameSourceProducesSameHash() {
        ClassOrInterfaceDeclaration decl1 = new ClassOrInterfaceDeclaration();
        decl1.setName("Employee");
        decl1.addField("String", "name", Modifier.Keyword.PUBLIC);
        decl1.addMethod("getName", Modifier.Keyword.PUBLIC).setType("String");

        ClassOrInterfaceDeclaration decl2 = new ClassOrInterfaceDeclaration();
        decl2.setName("Employee");
        decl2.addField("String", "name", Modifier.Keyword.PUBLIC);
        decl2.addMethod("getName", Modifier.Keyword.PUBLIC).setType("String");

        assertThat(AbiSnapshot.computeTypeAbi(decl1))
                .isEqualTo(AbiSnapshot.computeTypeAbi(decl2));
    }

    @Test
    void privateMethodDoesNotAffectHash() {
        ClassOrInterfaceDeclaration withPrivate = new ClassOrInterfaceDeclaration();
        withPrivate.setName("Service");
        withPrivate.addMethod("publicOp", Modifier.Keyword.PUBLIC).setType("void");
        withPrivate.addMethod("internalHelper", Modifier.Keyword.PRIVATE).setType("void");

        ClassOrInterfaceDeclaration withoutPrivate = new ClassOrInterfaceDeclaration();
        withoutPrivate.setName("Service");
        withoutPrivate.addMethod("publicOp", Modifier.Keyword.PUBLIC).setType("void");

        assertThat(AbiSnapshot.computeTypeAbi(withPrivate))
                .isEqualTo(AbiSnapshot.computeTypeAbi(withoutPrivate));
    }

    @Test
    void addingPublicMethodChangesHash() {
        ClassOrInterfaceDeclaration before = new ClassOrInterfaceDeclaration();
        before.setName("Calculator");
        before.addMethod("add", Modifier.Keyword.PUBLIC).setType("int");

        ClassOrInterfaceDeclaration after = new ClassOrInterfaceDeclaration();
        after.setName("Calculator");
        after.addMethod("add", Modifier.Keyword.PUBLIC).setType("int");
        after.addMethod("subtract", Modifier.Keyword.PUBLIC).setType("int");

        assertThat(AbiSnapshot.computeTypeAbi(before))
                .isNotEqualTo(AbiSnapshot.computeTypeAbi(after));
    }

    @Test
    void reorderingMethodsDoesNotChangeHash() {
        ClassOrInterfaceDeclaration order1 = new ClassOrInterfaceDeclaration();
        order1.setName("Ops");
        order1.addMethod("alpha", Modifier.Keyword.PUBLIC).setType("void");
        order1.addMethod("beta", Modifier.Keyword.PUBLIC).setType("void");

        ClassOrInterfaceDeclaration order2 = new ClassOrInterfaceDeclaration();
        order2.setName("Ops");
        order2.addMethod("beta", Modifier.Keyword.PUBLIC).setType("void");
        order2.addMethod("alpha", Modifier.Keyword.PUBLIC).setType("void");

        assertThat(AbiSnapshot.computeTypeAbi(order1))
                .isEqualTo(AbiSnapshot.computeTypeAbi(order2));
    }

    @Test
    void changingFieldTypeChangesHash() {
        ClassOrInterfaceDeclaration intField = new ClassOrInterfaceDeclaration();
        intField.setName("Sensor");
        intField.addField("int", "reading", Modifier.Keyword.PUBLIC);

        ClassOrInterfaceDeclaration doubleField = new ClassOrInterfaceDeclaration();
        doubleField.setName("Sensor");
        doubleField.addField("double", "reading", Modifier.Keyword.PUBLIC);

        assertThat(AbiSnapshot.computeTypeAbi(intField))
                .isNotEqualTo(AbiSnapshot.computeTypeAbi(doubleField));
    }

    @Test
    void addingSupertypeChangesHash() {
        ClassOrInterfaceDeclaration noSuper = new ClassOrInterfaceDeclaration();
        noSuper.setName("Dog");

        ClassOrInterfaceDeclaration withSuper = new ClassOrInterfaceDeclaration();
        withSuper.setName("Dog");
        withSuper.addExtendedType("Animal");

        assertThat(AbiSnapshot.computeTypeAbi(noSuper))
                .isNotEqualTo(AbiSnapshot.computeTypeAbi(withSuper));
    }

    @Test
    void multipleTypesProduceCompositeHash() {
        CompilationUnit cu = parse(
                "package com.example;\n" +
                "class Alpha { public int x; }\n" +
                "class Beta { public String y; }");

        String composite = AbiSnapshot.computeFileAbi(cu);
        assertThat(composite).isNotBlank();

        CompilationUnit cuSingle = parse(
                "package com.example;\n" +
                "class Alpha { public int x; }");

        assertThat(AbiSnapshot.computeFileAbi(cuSingle))
                .isNotEqualTo(composite);
    }

    @Test
    void enumConstantsArePartOfAbi() {
        EnumDeclaration twoConstants = new EnumDeclaration();
        twoConstants.setName("Priority");
        twoConstants.addEnumConstant("HIGH");
        twoConstants.addEnumConstant("LOW");

        EnumDeclaration threeConstants = new EnumDeclaration();
        threeConstants.setName("Priority");
        threeConstants.addEnumConstant("HIGH");
        threeConstants.addEnumConstant("MEDIUM");
        threeConstants.addEnumConstant("LOW");

        assertThat(AbiSnapshot.computeTypeAbi(twoConstants))
                .isNotEqualTo(AbiSnapshot.computeTypeAbi(threeConstants));
    }

    @Test
    void recordComponentsArePartOfAbi() {
        CompilationUnit cuInt = parse(
                "package com.example;\n" +
                "public record Vitals(int heartRate, double temperature) {}");
        CompilationUnit cuString = parse(
                "package com.example;\n" +
                "public record Vitals(String heartRate, double temperature) {}");

        assertThat(AbiSnapshot.computeFileAbi(cuInt))
                .isNotEqualTo(AbiSnapshot.computeFileAbi(cuString));
    }

    private CompilationUnit parse(String source) {
        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_17);
        Antlr4MvelParser parser = new Antlr4MvelParser(conf);
        ParseResult<CompilationUnit> result = parser.parse(
                Antlr4ParseStart.COMPILATION_UNIT, provider(source));
        return result.getResult().orElseThrow();
    }
}
