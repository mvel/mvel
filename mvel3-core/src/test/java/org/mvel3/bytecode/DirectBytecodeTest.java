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
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mvel3.ClassManager;
import org.mvel3.CompilerParameters;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELBatchCompiler;
import org.mvel3.MVELCompilationException;
import org.mvel3.MVELCompiler;
import org.mvel3.lambdaextractor.LambdaRuntime;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    void aGuardWithANegatedPatternNamesTheValueInWhatFollows() {
        Object code = evaluate(MVEL.map().var("skus", List.class, "<String>").out(Object.class).block(
                "Object first = skus.get(0);\n" +
                "if (!(first instanceof String sku)) { return 0; }\n" +
                "return sku.length();").build(), warehouse());

        assertThat(code).isEqualTo(((List<?>) warehouse().get("skus")).get(0).toString().length());
        assertThat(direct()).isEqualTo(1);
        assertThat(fallback()).isZero();
    }

    @Test
    void anAssignmentWhoseValueIsUsedIsCompiledWithoutJavac() {
        Map<String, Object> vars = warehouse();
        vars.put("clerk", new org.mvel3.test.res.Person("Ann"));
        for (String assignment : List.of("clerk.age = 40", "clerk.age += 2", "++clerk.age", "clerk.salary = 43")) {
            evaluate(MVEL.map().var("clerk", org.mvel3.test.res.Person.class).out(Object.class).block("return " + assignment + ";").build(), vars);
        }

        org.mvel3.test.res.Person clerk = (org.mvel3.test.res.Person) vars.get("clerk");
        assertThat(clerk.getAge()).isEqualTo(43);
        assertThat(clerk.getSalary()).isEqualByComparingTo("43");
        assertThat(direct()).isEqualTo(4);
        assertThat(fallback()).isZero();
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

    /** The backend does not write annotations into a class. */
    private static final String SMALLEST_PICK = "return java.util.Collections.max(picked, new java.util.Comparator<Integer>() {"
            + " @Deprecated public int compare(Integer a, Integer b) { return b - a; } });";

    private static CompilerParameters<Map<String, Object>, Void, Object> smallestPick() {
        return MVEL.map().var("onHand", int.class).var("picked", List.class, "<Integer>").out(Object.class).block(SMALLEST_PICK).build();
    }

    @Test
    void aRuleTheBackendCannotCompileYetIsCompiledByJavacInstead() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);

        Object pick = evaluate(smallestPick(), warehouse());

        assertThat(pick).isEqualTo(3);
        assertThat(direct()).isZero();
        assertThat(fallback()).isEqualTo(1);
        assertThat(fallback("annotation")).isEqualTo(1);
    }

    @Test
    void inRequireModeSuchARuleIsAnError() {
        assertThatThrownBy(() -> evaluate(smallestPick(), warehouse()))
                .isInstanceOf(UnsupportedConstructException.class)
                .hasMessageContaining("annotation");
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

    // ------------------------------------------------------------------- calls and the types they hang on

    private static CompilerParameters<Map<String, Object>, Void, Object> labelRule(String block) {
        return MVEL.map().var("skus", List.class, "<String>").var("picked", List.class, "<Integer>").out(Object.class).block(block)
                   .imports(Set.of(ShelfLabels.class.getCanonicalName(), ShelfLabels.Bin.class.getCanonicalName())).build();
    }

    static Stream<Arguments> rulesWithCallsThatAreHardToResolve() {
        return Stream.of(
                // a class named with its package
                Arguments.of("return java.lang.Math.max(picked.get(0), picked.get(1));", 12),
                Arguments.of("return java.util.List.of(\"bay-1\", \"bay-2\").size();", 2),
                // Arrays.stream has overloads for int[], long[] and double[]
                Arguments.of("int[] pallets = [2, 4, 6]; return pallets.sum();", 12),
                Arguments.of("int[] pallets = [2, 4, 6]; return pallets.allMatch(p -> p % 2 == 0);", true),
                // a method reference to one of several overloads, whose receiver is the element itself
                Arguments.of("return skus.stream().map(String::toUpperCase).toList();",
                             List.of("BOLT-M6", "NUT-M6", "WASHER", "BRACKET-LARGE", "HINGE")),
                // the calls after it need to know that it returned a String
                Arguments.of("return skus.stream().map(String::trim).filter(sku -> sku.length() < 7).map(String::length).toList();",
                             List.of(6, 6, 5)),
                // a shift count may be a long, and only its low bits count
                Arguments.of("long rows = 33L; return 1 << rows;", 2));
    }

    @ParameterizedTest
    @MethodSource("rulesWithCallsThatAreHardToResolve")
    void callsTheSolverCannotResolveAreStillCompiledDirectly(String rule, Object expected) {
        assertThat(evaluate(labelRule(rule), warehouse())).isEqualTo(expected);
        assertThat(direct()).isEqualTo(1);
        assertThat(fallback()).isZero();
    }

    @Test
    void aMethodImportedStaticallyIsCalledWithoutItsClass() {
        Object label = evaluate(MVEL.map().var("onHand", int.class).out(Object.class).expression("blank()")
                                    .imports(Set.of("static " + ShelfLabels.class.getCanonicalName() + ".blank")).build(), warehouse());

        assertThat(label).isEqualTo("SKU ______");
        assertThat(direct()).isEqualTo(1);
    }

    @Test
    void anOverloadIsChosenByTheTypeTheRuleGivesItsArgument() {
        assertThat(evaluate(labelRule("return ShelfLabels.print(skus.get(2));"), warehouse())).isEqualTo("SKU washer");
        assertThat(evaluate(labelRule("return ShelfLabels.print(picked.get(1));"), warehouse())).isEqualTo("12 pcs");
        // The same product code, but the rule only says that it is an Object.
        assertThat(evaluate(labelRule("Object sku = skus.get(2); return ShelfLabels.print(sku);"), warehouse())).isEqualTo("[washer]");
        assertThat(direct()).isEqualTo(3);
    }

    @Test
    void anOverloadIsChosenByTheTypeThatALambdaParameterHas() {
        assertThat(evaluate(labelRule("return skus.stream().map(sku -> { return sku; }).map(sku -> ShelfLabels.print(sku)).findFirst().get();"), warehouse()))
                .isEqualTo("SKU bolt-m6");
        assertThat(direct()).isEqualTo(1);
    }

    @Test
    void theNameOfAPatternIsKnownWhereTheValueFits() {
        assertThat(evaluate(labelRule("Object sku = skus.get(2); if (sku instanceof String s && s.length() > 3) { return s.toUpperCase(); } return \"?\";"), warehouse()))
                .isEqualTo("WASHER");
        assertThat(evaluate(labelRule("Object sku = skus.get(2); return sku instanceof Integer || sku instanceof String s && s.isEmpty();"), warehouse()))
                .isEqualTo(false);
        assertThat(evaluate(labelRule("Object sku = picked.get(1); return sku instanceof String s ? s : \"none\";"), warehouse())).isEqualTo("none");
        assertThat(direct()).isEqualTo(3);
    }

    static Stream<Arguments> rulesThatHangOnAnInferredType() {
        return Stream.of(
                // a Bin<String>, and with it which label is printed
                Arguments.of("var bin = new Bin<>(\"washer\"); return ShelfLabels.print(bin.content());", "SKU washer"),
                // a Bin<Character>, which is unboxed before it becomes an int
                Arguments.of("var bin = new Bin<>('A'); int code = bin.content(); return code;", 65),
                // a Bin<Integer>, and a choice between two numbers makes both a double
                Arguments.of("var bin = new Bin<>(1); return true ? bin.content() : 2.5;", 1.0));
    }

    /** What {@code new Bin<>(..)} is a bin of is nowhere in the rule, but it decides what the rule means. */
    @ParameterizedTest
    @MethodSource("rulesThatHangOnAnInferredType")
    void theTypeOfWhatIsInABinIsInferred(String rule, Object expected) {
        assertThat(evaluate(labelRule(rule), warehouse())).isEqualTo(expected);
        assertThat(direct()).isEqualTo(1);
    }

    /** What comes out of the first lambda is an object, whatever it is when the rule runs. The backend must not guess that it is a String; whether it can tell depends on the solver. */
    private static final String LABEL_OF_ANYTHING =
            "return skus.stream().map(sku -> { Object label = sku; return label; }).map(label -> ShelfLabels.print(label)).findFirst().get();";

    @Test
    void aRuleWhoseMeaningHangsOnATypeThatIsHardToTellIsNotGuessed() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);

        assertThat(evaluate(labelRule(LABEL_OF_ANYTHING), warehouse())).isEqualTo("[bolt-m6]");
        assertThat(direct() + fallback()).isEqualTo(1);
    }

    @Test
    void theStatisticsTellAGapInTheBackendFromARuleNobodyCanCompile() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);

        evaluate(smallestPick(), warehouse());
        assertThatThrownBy(() -> evaluate(labelRule("return skus.weigh();"), warehouse())).isInstanceOf(MVELCompilationException.class);

        DirectBytecode.Statistics now = DirectBytecode.statistics();
        assertThat(now.fallbackCompiled() - before.fallbackCompiled()).isEqualTo(1);
        assertThat(now.fallbackRejected() - before.fallbackRejected()).isEqualTo(1);
    }

    @Test
    void aRuleCompiledWithTheBackendOffIsNotCountedAsHandedToJavac() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);
        assertThatThrownBy(() -> evaluate(labelRule("return skus.weigh();"), warehouse())).isInstanceOf(MVELCompilationException.class);
        DirectBytecode.setMode(DirectBytecode.Mode.OFF);
        assertThat(evaluate(labelRule("return skus.size();"), warehouse())).isEqualTo(5);

        // javac rejected the first rule, and the second was never offered to the backend
        assertThat(DirectBytecode.statistics().fallbackCompiled()).isEqualTo(before.fallbackCompiled());
        assertThat(fallback()).isEqualTo(1);
    }

    // ------------------------------------------------------------------------ statements beyond the basics

    @Test
    void aSwitchOnAProductCodeFallsThroughLikeJava() {
        // "Aa" and "BB" have the same hash code, so a switch that looked only at that would mix up the two shelves
        String rule = "int shelf = 0;\n" +
                      "switch (skus.get(0)) {\n" +
                      "    case \"Aa\": shelf = 1; break;\n" +
                      "    case \"BB\": shelf = 2; break;\n" +
                      "    case \"bolt-m6\": shelf = 3;\n" +
                      "    case \"nut-m6\": shelf += 10; break;\n" +
                      "    default: shelf = 99;\n" +
                      "}\n" +
                      "return shelf;";
        Map<String, Object> vars = warehouse();

        assertThat(evaluate(labelRule(rule), vars)).isEqualTo(13);
        vars.put("skus", List.of("BB"));
        assertThat(evaluate(labelRule(rule), vars)).isEqualTo(2);
        vars.put("skus", List.of("Aa"));
        assertThat(evaluate(labelRule(rule), vars)).isEqualTo(1);
        vars.put("skus", List.of("rivet"));
        assertThat(evaluate(labelRule(rule), vars)).isEqualTo(99);
        assertThat(fallback()).isZero();
    }

    @Test
    void anAssertionIsCheckedOnlyWhereAssertionsAreEnabled() {
        CompilerParameters<Map<String, Object>, Void, Object> rule = MVEL.map().var("onHand", int.class).out(Object.class)
                .block("assert onHand >= 0 : \"negative stock\"; return onHand * 2;").build();
        Map<String, Object> vars = warehouse();

        assertThat(evaluate(rule, vars)).isEqualTo(80);
        vars.put("onHand", -1);
        // surefire runs tests with assertions enabled
        assertThatThrownBy(() -> evaluate(rule, vars)).isInstanceOf(AssertionError.class).hasMessage("negative stock");
        assertThat(fallback()).isZero();
    }

    /** javac says that the variable might not have been set; the backend must not compile it to a wrong value or a broken class. */
    @Test
    void aRuleThatReadsAVariableItMayNotHaveSetIsRefusedByJavac() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);

        assertThatThrownBy(() -> evaluate(labelRule("int shelf; if (skus.size() > 9) { shelf = 1; } return shelf;"), warehouse()))
                .isInstanceOf(MVELCompilationException.class)
                .hasMessageContaining("might not have been initialized");
        assertThat(direct()).isZero();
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

    // ------------------------------------------------------------------------------------ batches

    private static CompilerParameters<Map<String, Object>, Void, Object> batchRule(String block) {
        return MVEL.map().var("onHand", int.class).out(Object.class).block(block).imports(Set.of("java.util.*")).build();
    }

    private static final String REORDER = "return onHand < 10 ? \"reorder\" : \"enough\";";
    private static final String PALLETS = "return switch (onHand) { case 0 -> 0; default -> (onHand + 11) / 12; };";
    /** An annotation, which the backend leaves to javac. */
    private static final String LARGEST = "return Collections.max(List.of(onHand, 9), new Comparator<Integer>() { @Deprecated public int compare(Integer a, Integer b) { return a - b; } });";

    @Test
    void aBatchSendsOnlyWhatTheBackendCannotCompileToJavac() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);
        MVELBatchCompiler batch = new MVELBatchCompiler(new ClassManager());
        MVELBatchCompiler.LambdaHandle reorder = batch.add(batchRule(REORDER));
        MVELBatchCompiler.LambdaHandle largest = batch.add(batchRule(LARGEST));
        MVELBatchCompiler.LambdaHandle pallets = batch.add(batchRule(PALLETS));

        batch.compile(getClass().getClassLoader());

        assertThat(batch.<Map<String, Object>, Void, Object>resolve(reorder).eval(new HashMap<>(Map.of("onHand", 4)))).isEqualTo("reorder");
        assertThat(batch.<Map<String, Object>, Void, Object>resolve(largest).eval(new HashMap<>(Map.of("onHand", 4)))).isEqualTo(9);
        assertThat(batch.<Map<String, Object>, Void, Object>resolve(pallets).eval(new HashMap<>(Map.of("onHand", 25)))).isEqualTo(3);
        assertThat(direct()).isEqualTo(2);
        assertThat(fallback()).isEqualTo(1);
        assertThat(DirectBytecode.statistics().fallbackCompiled()).isEqualTo(before.fallbackCompiled() + 1);
    }

    @Test
    void aBatchCanBeAddedToAfterItWasCompiled() {
        MVELBatchCompiler batch = new MVELBatchCompiler(new ClassManager());
        MVELBatchCompiler.LambdaHandle reorder = batch.add(batchRule(REORDER));
        batch.compile(getClass().getClassLoader());
        MVELBatchCompiler.LambdaHandle pallets = batch.add(batchRule(PALLETS));
        batch.compile(getClass().getClassLoader());

        assertThat(direct()).as("each is compiled once").isEqualTo(2);
        assertThat(batch.<Map<String, Object>, Void, Object>resolve(reorder).eval(new HashMap<>(Map.of("onHand", 40)))).isEqualTo("enough");
        assertThat(batch.<Map<String, Object>, Void, Object>resolve(pallets).eval(new HashMap<>(Map.of("onHand", 0)))).isEqualTo(0);
    }

    @Test
    void aBatchWithARuleThatIsNotValidDefinesNone() {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);
        ClassManager classManager = new ClassManager();
        MVELBatchCompiler batch = new MVELBatchCompiler(classManager);
        batch.add(batchRule(REORDER));
        batch.add(batchRule("int crates = 1; int crates = 2; return crates + onHand;"));

        assertThatThrownBy(() -> batch.compile(getClass().getClassLoader())).hasMessageContaining("crates");
        assertThat(classManager.getClasses()).isEmpty();
    }

    @Test
    void aBatchThatIsPersistedWritesTheClassesOfBothCompilers(@TempDir Path directory) {
        DirectBytecode.setMode(DirectBytecode.Mode.PREFER);
        MVELBatchCompiler batch = new MVELBatchCompiler(new ClassManager(), directory);
        MVELBatchCompiler.LambdaHandle pallets = batch.add(batchRule(PALLETS));
        MVELBatchCompiler.LambdaHandle largest = batch.add(batchRule(LARGEST));

        batch.compile(getClass().getClassLoader());

        assertThat(batch.getArtifactRef(pallets).classFile()).startsWith(directory).exists();
        assertThat(batch.getArtifactRef(largest).classFile()).startsWith(directory).exists();
        assertThat(batch.<Map<String, Object>, Void, Object>resolve(pallets).eval(new HashMap<>(Map.of("onHand", 12)))).isEqualTo(1);
        assertThat(batch.<Map<String, Object>, Void, Object>resolve(largest).eval(new HashMap<>(Map.of("onHand", 12)))).isEqualTo(12);
        LambdaRuntime.getInstance().resetAndRemoveAllPersistedFiles();
    }
}
