package org.mvel3.compiler;

import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// Refs #797: verify that outputClassNames tracks inner/nested class names
// using $-separated conventions matching javac output file naming.
class OutputClassNamesTest {

    @BeforeAll
    static void configureParser() {
        StaticJavaParser.getParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17);
    }

    private static MvelCompilationUnit unitFor(String javaSource) {
        CompilationUnit cu = StaticJavaParser.parse(javaSource);
        String pkg = cu.getPackageDeclaration()
                .map(pd -> pd.getNameAsString())
                .orElse("");
        return new MvelCompilationUnit(
                Path.of("test.mvel"), pkg, cu, Set.of(), Set.of(), "abi-stub");
    }

    @Test
    void topLevelClassOnly() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Warehouse {}
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder("com.example.Warehouse");
    }

    @Test
    void innerClassProducesDollarSeparatedName() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Warehouse {
                    public static class Shelf {}
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder(
                        "com.example.Warehouse",
                        "com.example.Warehouse$Shelf");
    }

    @Test
    void deeplyNestedClasses() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Hospital {
                    public class Ward {
                        public class Bed {}
                    }
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder(
                        "com.example.Hospital",
                        "com.example.Hospital$Ward",
                        "com.example.Hospital$Ward$Bed");
    }

    @Test
    void nestedEnumAndInterface() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Employee {
                    public enum Department { SALES, ENGINEERING }
                    public interface Payable { double salary(); }
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder(
                        "com.example.Employee",
                        "com.example.Employee$Department",
                        "com.example.Employee$Payable");
    }

    @Test
    void nestedRecordDeclaration() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Inventory {
                    public record Item(String name, int count) {}
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder(
                        "com.example.Inventory",
                        "com.example.Inventory$Item");
    }

    @Test
    void nestedAnnotationDeclaration() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Config {
                    public @interface Setting {
                        String value();
                    }
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder(
                        "com.example.Config",
                        "com.example.Config$Setting");
    }

    @Test
    void multipleTopLevelTypesWithNestedTypes() {
        MvelCompilationUnit unit = unitFor("""
                package com.example;
                public class Order {
                    public static class LineItem {}
                }
                class OrderValidator {
                    static class Rule {}
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder(
                        "com.example.Order",
                        "com.example.Order$LineItem",
                        "com.example.OrderValidator",
                        "com.example.OrderValidator$Rule");
    }

    @Test
    void defaultPackage() {
        MvelCompilationUnit unit = unitFor("""
                public class Simple {
                    public static class Inner {}
                }
                """);
        assertThat(unit.outputClassNames())
                .containsExactlyInAnyOrder("Simple", "Simple$Inner");
    }
}
