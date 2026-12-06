package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StringTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteral(ExecutionMode mode) {
        assertEval(mode, "\"hello world\"", "hello world");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatenation(ExecutionMode mode) {
        assertEval(mode, "\"hello\" + \" \" + \"world\"", "hello world");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatWithVariable(ExecutionMode mode) {
        assertEval(mode, "\"hello \" + name", Map.of("name", "world"), "hello world");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatWithNumber(ExecutionMode mode) {
        assertEval(mode, "\"value: \" + 42", "value: 42");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithNewline(ExecutionMode mode) {
        Object result = eval(mode, "\"hello\\nworld\"", new HashMap<>());
        assertThat(result).isEqualTo("hello\nworld");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithTab(ExecutionMode mode) {
        Object result = eval(mode, "\"a\\tb\"", new HashMap<>());
        assertThat(result).isEqualTo("a\tb");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithEscapedQuote(ExecutionMode mode) {
        Object result = eval(mode, "\"say \\\"hi\\\"\"", new HashMap<>());
        assertThat(result).isEqualTo("say \"hi\"");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithBackslash(ExecutionMode mode) {
        Object result = eval(mode, "\"a\\\\b\"", new HashMap<>());
        assertThat(result).isEqualTo("a\\b");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void semicolonInStringLiteralIsNotBlock(ExecutionMode mode) {
        assertEval(mode, "\"hello; world\"", "hello; world");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void semicolonInStringConcatenation(ExecutionMode mode) {
        assertEval(mode, "\"a; b\" + \"c; d\"", "a; bc; d");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void octalEscape(ExecutionMode mode) {
        assertEval(mode, "\"\\344\"", "\344");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void octalEscapeBel(ExecutionMode mode) {
        assertEval(mode, "\"\\7\"", "\7");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void octalEscapeOverflow(ExecutionMode mode) {
        assertEval(mode, "\"\\777\"", "\777");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unicodeEscape(ExecutionMode mode) {
        assertEval(mode, "\"\\uFFFF::\"", "\uFFFF::");
    }
}
