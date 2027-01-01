package org.mvel3.runner;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MvelRunnerTest {

    @Nested
    class ClassNameDerivation {

        @Test
        void simpleFilename() {
            assertThat(MvelRunner.deriveClassName("hello.mvel")).isEqualTo("Hello");
        }

        @Test
        void alreadyCapitalized() {
            assertThat(MvelRunner.deriveClassName("Calculator.mvel")).isEqualTo("Calculator");
        }

        @Test
        void noExtension() {
            assertThat(MvelRunner.deriveClassName("script")).isEqualTo("Script");
        }

        @Test
        void emptyBaseName() {
            assertThat(MvelRunner.deriveClassName(".mvel")).isEqualTo("MvelScript");
        }
    }

    @Nested
    class ClassDeclarationDetection {

        @Test
        void detectsClassKeyword() {
            assertThat(MvelRunner.containsClassDeclaration("class Foo {}")).isTrue();
        }

        @Test
        void detectsEnumKeyword() {
            assertThat(MvelRunner.containsClassDeclaration("enum Color { RED, GREEN }")).isTrue();
        }

        @Test
        void detectsRecordKeyword() {
            assertThat(MvelRunner.containsClassDeclaration("record Point(int x, int y) {}")).isTrue();
        }

        @Test
        void detectsInterfaceKeyword() {
            assertThat(MvelRunner.containsClassDeclaration("interface Greeter { void greet(); }")).isTrue();
        }

        @Test
        void bareStatementsNotDetected() {
            assertThat(MvelRunner.containsClassDeclaration("var x = 1; System.out.println(x);")).isFalse();
        }
    }

    @Nested
    class ClassWrapping {

        @Test
        void wrapsStatementsInMainMethod() {
            String wrapped = MvelRunner.wrapInClass("Hello", "System.out.println(\"hi\");");
            assertThat(wrapped).contains("class Hello");
            assertThat(wrapped).contains("public static void main(String[] args)");
            assertThat(wrapped).contains("System.out.println(\"hi\");");
        }
    }

    @Nested
    class ScriptExecution {

        @Test
        void runScriptWithClassDeclaration(@TempDir Path tempDir) throws Exception {
            Path script = tempDir.resolve("Greeter.mvel");
            Files.writeString(script, """
                    class Greeter {
                        public static void main(String[] args) {
                            System.out.println("Hello from MVEL3!");
                        }
                    }
                    """);

            String output = captureStdout(() -> MvelRunner.run(script, new String[0]));
            assertThat(output.trim()).isEqualTo("Hello from MVEL3!");
        }

        @Test
        void runScriptWithArgs(@TempDir Path tempDir) throws Exception {
            Path script = tempDir.resolve("Echo.mvel");
            Files.writeString(script, """
                    class Echo {
                        public static void main(String[] args) {
                            for (String arg : args) {
                                System.out.println(arg);
                            }
                        }
                    }
                    """);

            String output = captureStdout(() -> MvelRunner.run(script, new String[]{"one", "two"}));
            assertThat(output.trim()).isEqualTo("one\ntwo");
        }

        @Test
        void compilationErrorReturnsNonZero(@TempDir Path tempDir) throws Exception {
            Path script = tempDir.resolve("Bad.mvel");
            Files.writeString(script, "class Bad { public static void main(String[] args) { nonexistent.call(); } }");

            int exitCode = MvelRunner.run(script, new String[0]);
            assertThat(exitCode).isNotEqualTo(0);
        }

        @Test
        void runScriptWithMatchExpression(@TempDir Path tempDir) throws Exception {
            Path script = tempDir.resolve("Matcher.mvel");
            Files.writeString(script, """
                                      import java.util.Map;
                                      
                                      class Matcher {
                                          public static void main(String[] args) {
                                              var event = Map.of("source", "aws.ec2", "region", "us-east-1");
                                              if (match(event) { { source: "aws.ec2" } }) {
                                                  System.out.println("matched");
                                              } else {
                                                  System.out.println("no match");
                                              }
                                          }
                                      }
                                      """);

            String output = captureStdout(() -> MvelRunner.run(script, new String[0]));
            assertThat(output.trim()).isEqualTo("matched");
        }

    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static String captureStdout(ThrowingRunnable action) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        System.setOut(new PrintStream(baos));
        try {
            action.run();
        } finally {
            System.setOut(original);
        }
        return baos.toString();
    }
}
