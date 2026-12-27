package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What can be written as a number, a character or a text, and what it stands for. All of Java's forms can be used, with
 * <code>B</code> for a BigDecimal and <code>I</code> for a BigInteger besides.
 */
class LiteralTest {

    private static Object eval(Mode mode, String expression) {
        return MVEL.<Object>map(Declaration.of("guest", String.class)).out(Object.class).expression(expression)
                   .compile(mode).eval(new HashMap<>(Map.of("guest", "Ada")));
    }

    private static void check(Mode mode, String expression, Object expected) {
        assertThat(eval(mode, expression)).as("%s: %s", mode, expression).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void underscoresSeparateDigits(Mode mode) {
        check(mode, "1_250_000", 1250000);
        check(mode, "9_460_730_472_580L", 9460730472580L);
        check(mode, "1_000.5", 1000.5);
        check(mode, "0xFF_FF", 65535);
        check(mode, "1_000.25B", new BigDecimal("1000.25"));
        check(mode, "1_000I", BigInteger.valueOf(1000));
    }

    /** In these forms the first bit is the sign. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void hexadecimalOctalAndBinary(Mode mode) {
        check(mode, "0x7F", 127);
        check(mode, "0xFFFFFFFF", -1);
        check(mode, "0xFFFFFFFFL", 4294967295L);
        check(mode, "0b1010_1010", 170);
        check(mode, "0b11111111111111111111111111111111", -1);
        check(mode, "0755", 493);
        check(mode, "037777777777", -1);
        check(mode, "0x1.8p1", 3.0);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void theLowestNumbers(Mode mode) {
        check(mode, "-2147483648", Integer.MIN_VALUE);
        check(mode, "-9223372036854775808L", Long.MIN_VALUE);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anyNumberCanBeAddedToABigOne(Mode mode) {
        check(mode, "19.99B + 1_000.5", new BigDecimal("1020.49"));
        check(mode, "1B + 0x10L", new BigDecimal("17"));
        check(mode, "1I + 0x10", BigInteger.valueOf(17));
        check(mode, "1I + 1_000", BigInteger.valueOf(1001));
        check(mode, "1I + 010 + 0b11", BigInteger.valueOf(12));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void escapedCharacters(Mode mode) {
        check(mode, "'\\n'", '\n');
        check(mode, "'\\\\'", '\\');
        check(mode, "'\\''", '\'');
        check(mode, "'\\s'", ' ');
        check(mode, "'\\u00e9'", 'é');
        check(mode, "'\\101'", 'A');
        check(mode, "\"Ada\\tLovelace\".indexOf('\\t')", 3);
        check(mode, "guest + '\\n' + guest", "Ada\nAda");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void escapesInAText(Mode mode) {
        check(mode, "\"Dear \\\"\" + guest + \"\\\",\\n\"", "Dear \"Ada\",\n");
        check(mode, "\"a\\sb\"", "a b");
        check(mode, "\"\\u0041\\101\\t\"", "AA\t");
        check(mode, "\"C:\\\\users\"", "C:\\users"); // a backslash that is escaped starts no unicode escape
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void textBlocks(Mode mode) {
        check(mode, """
                \"""
                Dear guest,
                  welcome.
                \"""
                """.strip(), "Dear guest,\n  welcome.\n");
        check(mode, "\"\"\"\n    one line, \\\n    still\\s\\s\n    \\\"\"\" quoted\"\"\" + guest", "one line, still  \n\"\"\" quotedAda");
        check(mode, "\"\"\"\r\n  windows\r\n  lines\"\"\"", "windows\nlines");
        assertThat(eval(mode, "\"\"\"\n  a\n\n    b\n  c\"\"\".split(\"\\n\")")).isEqualTo(new String[]{"a", "", "  b", "c"});
        assertThat(List.of(((String) eval(mode, "\"\"\"\n  \\u0041\\\\n\"\"\"")).split("\n"))).containsExactly("A\\n");
    }
}
