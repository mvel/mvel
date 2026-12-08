package org.mvel3.units;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.mvel3.parser.antlr4.Mvel3Lexer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LexerTokenTest {

    private Mvel3Lexer lexer(String input) {
        return new Mvel3Lexer(CharStreams.fromString(input));
    }

    @Test
    void fiveS_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5s");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("s");
    }

    @Test
    void fiveMS_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5ms");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("ms");
    }

    @Test
    void fiveD_lexesAsDecimalThenIdentifier_notDoubleLiteral() {
        Mvel3Lexer l = lexer("5d");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("d");
    }

    @Test
    void fiveF_lexesAsDecimalThenIdentifier_notFloatLiteral() {
        Mvel3Lexer l = lexer("5f");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("f");
    }

    @Test
    void fiveL_lexesAsDecimalThenIdentifier_notLongLiteral() {
        Mvel3Lexer l = lexer("5L");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("L");
    }

    @Test
    void fivePointZero_remainsFloatLiteral() {
        Mvel3Lexer l = lexer("5.0");
        Token t1 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.FLOAT_LITERAL);
        assertThat(t1.getText()).isEqualTo("5.0");
    }

    @Test
    void fiveMin_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5min");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("min");
    }

    @Test
    void fiveH_lexesAsDecimalThenIdentifier() {
        Mvel3Lexer l = lexer("5h");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t1.getText()).isEqualTo("5");
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t2.getText()).isEqualTo("h");
    }

    @Test
    void hashToken_preserved() {
        Mvel3Lexer l = lexer("5#s");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        Token t3 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.DECIMAL_LITERAL);
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.HASH);
        assertThat(t3.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
    }

    @Test
    void stringHashIdentifier_tokens() {
        Mvel3Lexer l = lexer("\"5\"#s");
        Token t1 = l.nextToken();
        Token t2 = l.nextToken();
        Token t3 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.STRING_LITERAL);
        assertThat(t2.getType()).isEqualTo(Mvel3Lexer.HASH);
        assertThat(t3.getType()).isEqualTo(Mvel3Lexer.IDENTIFIER);
        assertThat(t3.getText()).isEqualTo("s");
    }

    @Test
    void bigDecimalLiteral_notAffected() {
        Mvel3Lexer l = lexer("5B");
        Token t1 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.BigDecimalLiteral);
        assertThat(t1.getText()).isEqualTo("5B");
    }

    @Test
    void scientificNotation_preserved() {
        Mvel3Lexer l = lexer("1e10");
        Token t1 = l.nextToken();
        assertThat(t1.getType()).isEqualTo(Mvel3Lexer.FLOAT_LITERAL);
        assertThat(t1.getText()).isEqualTo("1e10");
    }
}
