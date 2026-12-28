package org.mvel3.parser.antlr4;

import org.junit.jupiter.api.Test;
import org.mvel3.MVELParseException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Antlr4MvelParserCompilationUnitTest {

    @Test
    void simpleClassDeclarationParsesToCompilationUnit() {
        String source = """
                package com.example;

                class Calculator {
                    int add(int a, int b) {
                        return a + b;
                    }
                }
                """;
        Mvel3Parser.MvelCompilationUnitContext tree =
                Antlr4MvelParser.parseCompilationUnitAsAntlrAST(source);

        assertThat(tree).isNotNull();
        assertThat(tree.compilationunit().typeDeclaration()).hasSize(1);
    }

    @Test
    void packageAndImportsRetainedInTree() {
        String source = """
                package com.example.service;

                import java.util.List;

                class PayrollService {
                    List<String> names() { return List.of(); }
                }
                """;
        Mvel3Parser.MvelCompilationUnitContext tree =
                Antlr4MvelParser.parseCompilationUnitAsAntlrAST(source);

        assertThat(tree.compilationunit().packageDeclaration()).isNotNull();
        assertThat(tree.compilationunit().packageDeclaration().qualifiedName().getText())
                .isEqualTo("com.example.service");
        assertThat(tree.compilationunit().importDeclaration()).hasSize(1);
    }

    @Test
    void twoClassesInOneFileReturnsBothDeclarations() {
        String source = """
                package com.example;
                class First { }
                class Second { }
                """;
        Mvel3Parser.MvelCompilationUnitContext tree =
                Antlr4MvelParser.parseCompilationUnitAsAntlrAST(source);

        assertThat(tree.compilationunit().typeDeclaration()).hasSize(2);
    }

    @Test
    void invalidSyntaxThrowsParseExceptionWithPosition() {
        String source = """
                package com.example;
                class Broken {
                    int add(int a, {
                """;
        assertThatThrownBy(() ->
                Antlr4MvelParser.parseCompilationUnitAsAntlrAST(source))
                .isInstanceOf(MVELParseException.class);
    }
}
