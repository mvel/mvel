package org.mvel3.compiler;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Antlr4ParseStart;

import static com.github.javaparser.ParserConfiguration.LanguageLevel.JAVA_17;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.parser.Providers.provider;

class PositionTrackingPrinterTest {

    private CompilationUnit parse(String source) {
        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_17);
        Antlr4MvelParser parser = new Antlr4MvelParser(conf);
        ParseResult<CompilationUnit> result = parser.parse(
                Antlr4ParseStart.COMPILATION_UNIT, provider(source));
        assertThat(result.isSuccessful()).isTrue();
        return result.getResult().orElseThrow();
    }

    @Test
    void tracksClassDeclarationLine() {
        String mvelSource = """
                package com.example;

                class Foo {
                    int add(int a, int b) {
                        return a + b;
                    }
                }
                """;
        CompilationUnit cu = parse(mvelSource);
        PositionTrackingPrinter printer = new PositionTrackingPrinter();
        PositionTrackingPrinter.Result result = printer.print(cu, "com/example/Foo.mvel");

        assertThat(result.javaSource()).contains("class Foo");
        SourcePositionMap map = result.sourceMap();
        assertThat(map.mvelFile()).isEqualTo("com/example/Foo.mvel");

        // Find the Java line containing "class Foo"
        int classLine = findLine(result.javaSource(), "class Foo");
        assertThat(classLine).isGreaterThan(0);

        // That Java line should map back to MVEL line 3 (where "class Foo" is)
        int mvelLine = map.mapJavaLineToMvel(classLine);
        assertThat(mvelLine).isEqualTo(3);
    }

    @Test
    void tracksMethodBodyStatements() {
        String mvelSource = """
                package com.example;

                class Calculator {
                    int add(int a, int b) {
                        return a + b;
                    }
                }
                """;
        CompilationUnit cu = parse(mvelSource);
        PositionTrackingPrinter printer = new PositionTrackingPrinter();
        PositionTrackingPrinter.Result result = printer.print(cu, "Calculator.mvel");

        // Find the Java line containing "return a + b"
        int returnLine = findLine(result.javaSource(), "return a + b");
        assertThat(returnLine).isGreaterThan(0);

        // Should map back to MVEL line 5
        int mvelLine = result.sourceMap().mapJavaLineToMvel(returnLine);
        assertThat(mvelLine).isEqualTo(5);
    }

    @Test
    void tracksMultipleMethods() {
        String mvelSource = """
                package com.example;

                class Calculator {
                    int add(int a, int b) {
                        return a + b;
                    }

                    int multiply(int a, int b) {
                        return a * b;
                    }
                }
                """;
        CompilationUnit cu = parse(mvelSource);
        PositionTrackingPrinter printer = new PositionTrackingPrinter();
        PositionTrackingPrinter.Result result = printer.print(cu, "Calculator.mvel");

        int addLine = findLine(result.javaSource(), "return a + b");
        int mulLine = findLine(result.javaSource(), "return a * b");

        assertThat(result.sourceMap().mapJavaLineToMvel(addLine)).isEqualTo(5);
        assertThat(result.sourceMap().mapJavaLineToMvel(mulLine)).isEqualTo(9);
    }

    @Test
    void outOfRangeReturnsNegativeOne() {
        String mvelSource = """
                package com.example;
                class Foo {}
                """;
        CompilationUnit cu = parse(mvelSource);
        PositionTrackingPrinter printer = new PositionTrackingPrinter();
        PositionTrackingPrinter.Result result = printer.print(cu, "Foo.mvel");

        assertThat(result.sourceMap().mapJavaLineToMvel(9999)).isEqualTo(-1);
        assertThat(result.sourceMap().mapJavaLineToMvel(-1)).isEqualTo(-1);
    }

    @Test
    void javaLineCountMatchesOutput() {
        String mvelSource = """
                package com.example;
                class Foo {
                    void doIt() {}
                }
                """;
        CompilationUnit cu = parse(mvelSource);
        PositionTrackingPrinter printer = new PositionTrackingPrinter();
        PositionTrackingPrinter.Result result = printer.print(cu, "Foo.mvel");

        int outputLines = result.javaSource().split("\n", -1).length;
        assertThat(result.sourceMap().javaLineCount()).isEqualTo(outputLines);
    }

    private int findLine(String source, String needle) {
        String[] lines = source.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].contains(needle)) {
                return i + 1; // 1-indexed
            }
        }
        return -1;
    }
}
