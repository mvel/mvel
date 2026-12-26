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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mvel3.CompilerParameters;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELCompilationException;
import org.mvel3.MVELCompiler;
import org.mvel3.lambdaextractor.LambdaRuntime;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A warehouse keeps stock of a few products and takes orders for them. Its rules are written in MVEL and
 * compiled here straight to bytecode: no Java source is printed, and javac is not called.
 *
 * <p>Each test says which way its rules were compiled, from the difference in
 * {@link DirectBytecode#statistics()} since it began, so a rule that quietly went to javac fails its test.
 */
class DirectBytecodeTest {

    private DirectBytecode.Mode modeBefore;
    private DirectBytecode.Statistics before;

    @BeforeEach
    void compileEveryRuleAfresh() {
        modeBefore = DirectBytecode.mode();
        DirectBytecode.setMode(DirectBytecode.Mode.REQUIRE);
        before = DirectBytecode.statistics();
        // A rule seen before is otherwise loaded from the class files of an earlier compilation.
        LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
    }

    @AfterEach
    void restoreMode() {
        DirectBytecode.setMode(modeBefore);
    }

    /** How many rules this test has compiled straight to bytecode. */
    private int direct() {
        return DirectBytecode.statistics().direct() - before.direct();
    }

    /** How many rules of this test javac compiled instead. */
    private int fallback() {
        return DirectBytecode.statistics().fallback() - before.fallback();
    }

    /** How many rules of this test javac compiled instead for the given reason. */
    private int fallback(String reason) {
        return DirectBytecode.statistics().fallbackReasons().getOrDefault(reason, 0) - before.fallbackReasons().getOrDefault(reason, 0);
    }

    private static Map<String, Object> warehouse() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("unitPrice", 12.50);
        vars.put("quantity", 8);
        vars.put("shipping", 4.25);
        vars.put("onHand", 40);
        vars.put("reorderPoint", 25);
        vars.put("palletSize", 0);
        vars.put("skus", List.of("bolt-m6", "nut-m6", "washer", "bracket-large", "hinge"));
        vars.put("picked", new ArrayList<>(List.of(3, 12, 7, 20)));
        return vars;
    }

    private static Object evaluate(CompilerParameters<Map<String, Object>, Void, Object> rule, Map<String, Object> vars) {
        Evaluator<Map<String, Object>, Void, Object> evaluator = new MVELCompiler().compile(rule);
        return evaluator.eval(vars);
    }

    // ------------------------------------------------------------------------------- what is compiled

    @Test
    void anOrderTotalIsCompiledWithoutJavac() {
        Object total = evaluate(MVEL.map().var("unitPrice", Double.class).var("quantity", int.class).var("shipping", Double.class)
                                    .out(Object.class).expression("unitPrice * quantity + shipping").build(), warehouse());

        assertThat(total).isEqualTo(104.25);
        assertThat(direct()).isEqualTo(1);
        assertThat(fallback()).isZero();
    }

    @Test
    void aLoopOverTheCatalogueCollectsTheLongProductCodes() {
        Object codes = evaluate(MVEL.map().var("skus", List.class, "<String>").out(Object.class).block(
                "var found = \"\";\n" +
                "for (String sku : skus) {\n" +
                "    if (sku.length() > 6) {\n" +
                "        found += sku + \";\";\n" +
                "    }\n" +
                "}\n" +
                "return found;").build(), warehouse());

        assertThat(codes).isEqualTo("bolt-m6;bracket-large;");
        assertThat(direct()).isEqualTo(1);
    }

    @Test
    void aCountedLoopSkipsAndStopsLikeJava() {
        // units picked on four shifts: 3, 12, 7, 20. Small picks are skipped, and counting stops at the first big one.
        Object units = evaluate(MVEL.map().var("picked", List.class, "<Integer>").out(Object.class).block(
                "int units = 0;\n" +
                "for (int shift = 0; shift < picked.size(); shift++) {\n" +
                "    int n = picked.get(shift);\n" +
                "    if (n < 5) { continue; }\n" +
                "    if (n >= 20) { break; }\n" +
                "    units += n;\n" +
                "}\n" +
                "return units;").build(), warehouse());

        assertThat(units).isEqualTo(19);
        assertThat(direct()).isEqualTo(1);
    }

    @Test
    void aReorderDecisionChoosesBetweenBranches() {
        CompilerParameters<Map<String, Object>, Void, Object> rule =
                MVEL.map().var("onHand", int.class).var("reorderPoint", int.class).out(Object.class).block(
                        "if (onHand == 0) {\n" +
                        "    return \"out of stock\";\n" +
                        "} else if (onHand < reorderPoint) {\n" +
                        "    return \"reorder \" + (reorderPoint - onHand);\n" +
                        "}\n" +
                        "return onHand > reorderPoint * 2 ? \"overstocked\" : \"ok\";").build();

        Map<String, Object> vars = warehouse();
        assertThat(evaluate(rule, vars)).isEqualTo("ok");
        vars.put("onHand", 10);
        assertThat(evaluate(rule, vars)).isEqualTo("reorder 15");
        vars.put("onHand", 0);
        assertThat(evaluate(rule, vars)).isEqualTo("out of stock");
        vars.put("onHand", 90);
        assertThat(evaluate(rule, vars)).isEqualTo("overstocked");
        assertThat(fallback()).isZero();
    }

    @Test
    void aFailedDivisionIsCaughtAndTheFinallyBlockStillRuns() {
        // palletSize is 0: the division fails, the catch answers -1, and finally adds its mark on the way out.
        Object pallets = evaluate(MVEL.map().var("onHand", int.class).var("palletSize", int.class).out(Object.class).block(
                "int pallets = 0;\n" +
                "try {\n" +
                "    pallets = onHand / palletSize;\n" +
                "} catch (ArithmeticException e) {\n" +
                "    pallets = -1;\n" +
                "} finally {\n" +
                "    pallets += 1000;\n" +
                "}\n" +
                "return pallets;").build(), warehouse());

        assertThat(pallets).isEqualTo(999);
        assertThat(direct()).isEqualTo(1);
    }

    @Test
    void aReturnInsideTryStillRunsFinally() {
        Map<String, Object> vars = warehouse();
        Object answer = evaluate(MVEL.map().var("picked", List.class, "<Integer>").out(Object.class).block(
                "try {\n" +
                "    return picked.size();\n" +
                "} finally {\n" +
                "    picked.add(99);\n" +
                "}").build(), vars);

        assertThat(answer).isEqualTo(4);
        assertThat(vars.get("picked")).isEqualTo(List.of(3, 12, 7, 20, 99));
        assertThat(direct()).isEqualTo(1);
    }

    @Test
    void aLambdaCapturesAVariableOfTheRule() {
        Object big = evaluate(MVEL.map().var("picked", List.class, "<Integer>").var("reorderPoint", int.class).out(Object.class)
                                  .expression("picked.stream().filter(n -> n * 2 > reorderPoint).count()").build(), warehouse());

        // 3, 12, 7, 20 doubled against 25: only 20 passes
        assertThat(big).isEqualTo(1L);
        assertThat(direct()).isEqualTo(1);
    }

    // --------------------------------------------------------------------- what a debugger is given

    @Test
    void lineNumbersAndVariableNamesAreThoseOfTheMvelSource() {
        CompilerParameters<Map<String, Object>, Void, Object> rule =
                MVEL.map().var("onHand", int.class).var("palletSize", int.class).out(Object.class).block(
                        "int spare = onHand - 40;\n" +
                        "int layers = 3;\n" +
                        "\n" +
                        "return layers / spare;").build();
        CompilationUnit unit = new MVELCompiler().transpileToCompilationUnit(rule);
        byte[] classFile = BytecodeCompiler.compile(unit, getClass().getClassLoader(), "Pallets.mvel").values().iterator().next();

        DebugTables tables = DebugTables.of(classFile, "eval");

        assertThat(tables.sourceFile).isEqualTo("Pallets.mvel");
        // the source has four lines, and the third is blank
        assertThat(tables.lines).containsExactly(1, 2, 4);
        assertThat(tables.lineOf.get(Opcodes.IDIV)).isEqualTo(4);
        // palletSize is declared for the rule but not used by it, so the rule never reads it
        assertThat(tables.variables).containsExactly("__context", "onHand", "spare", "layers");
    }

    // ----------------------------------------------------------------- what is left to javac, and how

    private static final String STOCK_CHECK = "assert onHand >= 0 : \"negative stock\"; return onHand * 2;";

    @Test
    void aRuleTheBackendCannotCompileYetIsCompiledByJavacInstead() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);

        Object doubled = evaluate(MVEL.map().var("onHand", int.class).out(Object.class).block(STOCK_CHECK).build(), warehouse());

        assertThat(doubled).isEqualTo(80);
        assertThat(direct()).isZero();
        assertThat(fallback()).isEqualTo(1);
        assertThat(fallback("AssertStmt")).isEqualTo(1);
    }

    @Test
    void inRequireModeSuchARuleIsAnError() {
        assertThatThrownBy(() -> evaluate(MVEL.map().var("onHand", int.class).out(Object.class).block(STOCK_CHECK).build(), warehouse()))
                .isInstanceOf(UnsupportedConstructException.class)
                .hasMessageContaining("AssertStmt");
    }

    @Test
    void aRuleThatIsNotValidIsStillRefusedWithTheCompilersMessage() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);

        // The same variable twice. The backend does not report errors, so it must hand this one on.
        assertThatThrownBy(() -> evaluate(MVEL.map().var("onHand", int.class).out(Object.class)
                                              .block("int crates = 1; int crates = 2; return crates + onHand;").build(), warehouse()))
                .isInstanceOf(MVELCompilationException.class)
                .hasMessageContaining("crates");
        assertThat(fallback("duplicate variable")).isEqualTo(1);
    }

    // ------------------------------------------------------------- the same answers as javac's classes

    static Stream<String> stockRules() {
        return Stream.of(
                "unitPrice * quantity + shipping",
                "quantity / 3 + quantity % 3",
                "(long) quantity << 33",
                "onHand > reorderPoint && quantity < 10 || palletSize == 0",
                "onHand > reorderPoint ? \"enough\" : \"low\"",
                "\"order of \" + quantity + \" at \" + unitPrice + ' ' + (quantity > 5)",
                "skus.size() + skus.get(2).length()",
                "skus.contains(\"hinge\") ? skus.indexOf(\"hinge\") : -1",
                "-quantity + ~onHand",
                "unitPrice > 12.49 && unitPrice <= 12.5",
                "(int) (unitPrice * 100) / 7",
                "Math.max(onHand, reorderPoint) - Math.min(quantity, 3)",
                "String.valueOf(onHand).length() + Integer.parseInt(\"12\")",
                "new StringBuilder(\"sku\").append(quantity).reverse().toString()",
                "new int[] {onHand, reorderPoint, quantity}[1] + new String[2].length");
    }

    @ParameterizedTest
    @MethodSource("stockRules")
    void theClassesOfBothCompilersGiveTheSameAnswer(String expression) {
        DirectBytecode.setMode(DirectBytecode.Mode.OFF);
        Object byJavac = evaluate(stockRule(expression), warehouse());

        LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
        DirectBytecode.setMode(DirectBytecode.Mode.REQUIRE);
        Object direct = evaluate(stockRule(expression), warehouse());

        assertThat(direct).isEqualTo(byJavac);
        assertThat(direct).hasSameClassAs(byJavac);
        assertThat(direct()).isEqualTo(1);
        assertThat(fallback()).isZero();
    }

    private static CompilerParameters<Map<String, Object>, Void, Object> stockRule(String expression) {
        return MVEL.map().var("unitPrice", Double.class).var("quantity", int.class).var("shipping", Double.class)
                   .var("onHand", int.class).var("reorderPoint", int.class).var("palletSize", int.class)
                   .var("skus", List.class, "<String>")
                   .out(Object.class).expression(expression).build();
    }

    /** The parts of a class file that a debugger and a stack trace read, for one method. */
    private static final class DebugTables {
        String sourceFile;
        final TreeSet<Integer> lines = new TreeSet<>();
        /** For each instruction without operands, the source line it was last seen on. */
        final Map<Integer, Integer> lineOf = new LinkedHashMap<>();
        final List<String> variables = new ArrayList<>();

        static DebugTables of(byte[] classFile, String method) {
            DebugTables tables = new DebugTables();
            new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visitSource(String source, String debug) {
                    tables.sourceFile = source;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals(method) || (access & Opcodes.ACC_BRIDGE) != 0) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        int line;

                        @Override
                        public void visitLineNumber(int number, Label start) {
                            line = number;
                            tables.lines.add(number);
                        }

                        @Override
                        public void visitInsn(int opcode) {
                            tables.lineOf.put(opcode, line);
                        }

                        @Override
                        public void visitLocalVariable(String variable, String descriptor, String signature, Label start, Label end, int index) {
                            tables.variables.add(variable);
                        }
                    };
                }
            }, 0);
            return tables;
        }
    }
}
