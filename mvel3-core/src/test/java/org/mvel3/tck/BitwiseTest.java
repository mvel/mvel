package org.mvel3.tck;

import java.math.BigInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.TestFixtures;
import org.mvel3.transpiler.context.Declaration;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bitwise operators through the lens of file permission flags — read, write, execute masks
 * combined, tested, and shifted as an OS permission system would.
 */
public class BitwiseTest implements DualModeTest {


    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndInt(ExecutionMode mode) {
        Object result = eval(mode, "permissions & mask", new HashMap<>(Map.of("permissions", 0xFF, "mask", 0x0F)));
        assertThat(result).isEqualTo(0x0F);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrInt(ExecutionMode mode) {
        Object result = eval(mode, "permissions | mask", new HashMap<>(Map.of("permissions", 0xF0, "mask", 0x0F)));
        assertThat(result).isEqualTo(0xFF);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseXorInt(ExecutionMode mode) {
        Object result = eval(mode, "permissions ^ mask", new HashMap<>(Map.of("permissions", 0xFF, "mask", 0x0F)));
        assertThat(result).isEqualTo(0xF0);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndLongWidens(ExecutionMode mode) {
        Object result = eval(mode, "permissions & mask", new HashMap<>(Map.of("permissions", 0xFFL, "mask", 0x0F)));
        assertThat(result).isEqualTo(0x0FL);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }


    // --- shared test map for adapted tests ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }



    // --- bitwise from ArithmeticAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr1(ExecutionMode mode) {
        assertEval(mode, "2|4", 6);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr2(ExecutionMode mode) {
        assertEval(mode, "(2 | 1) > 0", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr3(ExecutionMode mode) {
        assertEval(mode, "(2|1) == 3", true);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrWithVar(ExecutionMode mode) {
        assertEval(mode, "2|five", createTestMap(), 2 | 5);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAnd1(ExecutionMode mode) {
        assertEval(mode, "2 & 3", 2);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndWithVar(ExecutionMode mode) {
        assertEval(mode, "five & 3", createTestMap(), 5 & 3);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftLeft(ExecutionMode mode) {

        assertEval(mode, "2 << 1", 4);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftLeftWithVar(ExecutionMode mode) {

        assertEval(mode, "five << 1", createTestMap(), 5 << 1);
    }



    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftRight(ExecutionMode mode) {

        assertEval(mode, "256 >> 1", 128);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftRightWithVar(ExecutionMode mode) {

        assertEval(mode, "five >> 1", createTestMap(), 5 >> 1);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftRight(ExecutionMode mode) {

        assertEval(mode, "-5 >>> 1", -5 >>> 1);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftRightWithVar(ExecutionMode mode) {

        assertEval(mode, "(five - 10) >>> 1", createTestMap(), -5 >>> 1);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void xor(ExecutionMode mode) {
        assertEval(mode, "1 ^ 2", 3);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void xorWithVar(ExecutionMode mode) {
        assertEval(mode, "five ^ 2", createTestMap(), 5 ^ 2);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvert(ExecutionMode mode) {
        assertEval(mode, "~10", ~10);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvertParens(ExecutionMode mode) {
        assertEval(mode, "~(10 + 1)", ~(10 + 1));
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvertComplex(ExecutionMode mode) {
        assertEval(mode, "~10 + (1 + ~50)", ~10 + (1 + ~50));
    }


    @Test
    void shiftOperator() {
        Evaluator<Map<String, Object>, Void, Long> eval1 = new MVEL().compileMapExpression(
                "1 << 65536L", Long.class, Set.of(), Map.of());
        assertThat(eval1.eval(Map.of())).isEqualTo(1L << 65536L);

        Evaluator<Map<String, Object>, Void, Long> eval2 = new MVEL().compileMapExpression(
                "bit << position", Long.class, Set.of(),
                Map.of("bit", Type.type(Integer.class), "position", Type.type(Long.class)));
        assertThat(eval2.eval(Map.of("bit", 1, "position", 65536L))).isEqualTo(1L << 65536L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitsOfABigInteger(ExecutionMode mode) {
        assertThat(eval(mode, "{ var flags = 5I; ~flags; }")).isEqualTo(BigInteger.valueOf(-6));
        assertThat(eval(mode, "{ var flags = 5I; flags & 3I; }")).isEqualTo(BigInteger.valueOf(1));
        assertThat(eval(mode, "{ var flags = 5I; flags | 3I; }")).isEqualTo(BigInteger.valueOf(7));
        assertThat(eval(mode, "{ var flags = 5I; flags ^ 3I; }")).isEqualTo(BigInteger.valueOf(6));
        assertThat(eval(mode, "{ var flags = 1I; flags << 70; }")).isEqualTo(BigInteger.ONE.shiftLeft(70));
        assertThat(eval(mode, "{ var flags = 5I; flags >> 1L; }")).isEqualTo(BigInteger.TWO);
    }
}
