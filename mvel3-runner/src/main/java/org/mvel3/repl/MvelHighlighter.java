package org.mvel3.repl;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.mvel3.parser.antlr4.Mvel3Lexer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.mvel3.parser.antlr4.Mvel3Lexer.*;

public class MvelHighlighter {

    private static final Set<Integer> JAVA_KEYWORDS = Set.of(
            ABSTRACT, ASSERT, BOOLEAN, BREAK, BYTE, CASE, CATCH, CHAR, CLASS,
            CONST, CONTINUE, DEFAULT, DO, DOUBLE, ELSE, ENUM, EXPORTS, EXTENDS,
            FINAL, FINALLY, FLOAT, FOR, GOTO, IF, IMPLEMENTS, IMPORT, INSTANCEOF,
            INT, INTERFACE, LONG, MODULE, NATIVE, NEW, NON_SEALED, OPEN, OPENS,
            PACKAGE, PERMITS, PRIVATE, PROTECTED, PROVIDES, PUBLIC, RECORD,
            REQUIRES, RETURN, SEALED, SHORT, STATIC, STRICTFP, SUPER, SWITCH,
            SYNCHRONIZED, THIS, THROW, THROWS, TO, TRANSIENT, TRANSITIVE, TRY,
            USES, VAR, VOID, VOLATILE, WHEN, WHILE, YIELD);

    private static final Set<Integer> MVEL_KEYWORDS = Set.of(
            IN, CONTAINS, MATCHES, SOUNDSLIKE, STRSIM, FOREACH, MODIFY, WITH, STEP,
            MATCH_KW, WHERE, PREFIX_KW);

    private static final Set<Integer> NUMBER_TOKENS = Set.of(
            DECIMAL_LITERAL, HEX_LITERAL, OCT_LITERAL, BINARY_LITERAL,
            FLOAT_LITERAL, HEX_FLOAT_LITERAL, BigDecimalLiteral, BigIntegerLiteral);

    private static final Set<Integer> STRING_TOKENS = Set.of(
            STRING_LITERAL, CHAR_LITERAL, TEXT_BLOCK);

    private static final Set<Integer> LITERAL_TOKENS = Set.of(
            BOOL_LITERAL, NULL_LITERAL);

    private static final Set<Integer> COMMENT_TOKENS = Set.of(
            COMMENT, LINE_COMMENT, MARKDOWN_COMMENT);

    private static final Set<Integer> OPERATOR_TOKENS = Set.of(
            POWER, HASH, QUESTION_DOT, ELVIS, EXCL_DOT, PATH_NAV, PLUS_MINUS,
            RANGE_EXCL, RANGE, DOLLAR, ASSIGN, GT, LT, BANG, TILDE, QUESTION,
            COLON, EQUAL, LE, GE, NOTEQUAL, AND, OR, INC, DEC, ADD, SUB, MUL,
            DIV, BITAND, BITOR, CARET, MOD, ADD_ASSIGN, SUB_ASSIGN, MUL_ASSIGN,
            DIV_ASSIGN, AND_ASSIGN, OR_ASSIGN, XOR_ASSIGN, MOD_ASSIGN,
            LSHIFT_ASSIGN, RSHIFT_ASSIGN, URSHIFT_ASSIGN, ARROW, COLONCOLON, AT);

    static final Set<Integer> PUNCTUATION_TOKENS = Set.of(
            LPAREN, RPAREN, LBRACE, RBRACE, LBRACK, RBRACK,
            SEMI, COMMA, DOT, ELLIPSIS);

    static final Set<Integer> WHITESPACE_TOKENS = Set.of(WS);

    public List<HighlightToken> highlight(String input) {
        if (input.isEmpty()) {
            return List.of();
        }

        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString(input));
        lexer.removeErrorListeners();

        List<HighlightToken> result = new ArrayList<>();
        int pos = 0;

        for (Token token = lexer.nextToken(); token.getType() != Token.EOF; token = lexer.nextToken()) {
            int start = token.getStartIndex();
            int stop = token.getStopIndex() + 1;

            if (start > pos) {
                result.add(new HighlightToken(pos, start, HighlightCategory.DEFAULT));
            }

            result.add(new HighlightToken(start, stop, categorize(token.getType())));
            pos = stop;
        }

        if (pos < input.length()) {
            result.add(new HighlightToken(pos, input.length(), HighlightCategory.DEFAULT));
        }

        return result;
    }

    private HighlightCategory categorize(int tokenType) {
        if (JAVA_KEYWORDS.contains(tokenType)) return HighlightCategory.KEYWORD;
        if (MVEL_KEYWORDS.contains(tokenType)) return HighlightCategory.MVEL_KEYWORD;
        if (NUMBER_TOKENS.contains(tokenType)) return HighlightCategory.NUMBER;
        if (STRING_TOKENS.contains(tokenType)) return HighlightCategory.STRING;
        if (LITERAL_TOKENS.contains(tokenType)) return HighlightCategory.LITERAL;
        if (COMMENT_TOKENS.contains(tokenType)) return HighlightCategory.COMMENT;
        if (OPERATOR_TOKENS.contains(tokenType)) return HighlightCategory.OPERATOR;
        if (tokenType == IDENTIFIER) return HighlightCategory.IDENTIFIER;
        return HighlightCategory.DEFAULT;
    }
}
