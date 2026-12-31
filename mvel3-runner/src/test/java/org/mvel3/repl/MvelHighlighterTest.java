package org.mvel3.repl;

import org.junit.jupiter.api.Test;
import org.mvel3.parser.antlr4.Mvel3Lexer;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.repl.HighlightCategory.*;

class MvelHighlighterTest {

    private final MvelHighlighter highlighter = new MvelHighlighter();

    @Test
    void keywordHighlighting() {
        List<HighlightToken> tokens = highlighter.highlight("int x = 42");
        assertThat(tokens).anyMatch(t -> t.category() == KEYWORD
                && "int".equals("int x = 42".substring(t.start(), t.end())));
    }

    @Test
    void variableDeclarationWithTypes() {
        List<HighlightToken> tokens = highlighter.highlight("double temperature = 98.6");
        assertThat(tokens).anyMatch(t -> t.category() == KEYWORD
                && "double".equals("double temperature = 98.6".substring(t.start(), t.end())));
        assertThat(tokens).anyMatch(t -> t.category() == NUMBER
                && "98.6".equals("double temperature = 98.6".substring(t.start(), t.end())));
    }

    @Test
    void stringLiteralHighlighting() {
        List<HighlightToken> tokens = highlighter.highlight("String name = \"Alice\"");
        assertThat(tokens).anyMatch(t -> t.category() == STRING
                && "\"Alice\"".equals("String name = \"Alice\"".substring(t.start(), t.end())));
    }

    @Test
    void numericLiterals() {
        List<HighlightToken> tokens = highlighter.highlight("100 + 3.14 + 0xFF");
        assertThat(tokens).filteredOn(t -> t.category() == NUMBER).hasSize(3);
    }

    @Test
    void mvelKeywords() {
        List<HighlightToken> tokens = highlighter.highlight("x in [1, 2, 3]");
        assertThat(tokens).anyMatch(t -> t.category() == MVEL_KEYWORD
                && "in".equals("x in [1, 2, 3]".substring(t.start(), t.end())));
    }

    @Test
    void containsOperator() {
        List<HighlightToken> tokens = highlighter.highlight("list contains 42");
        assertThat(tokens).anyMatch(t -> t.category() == MVEL_KEYWORD
                && "contains".equals("list contains 42".substring(t.start(), t.end())));
    }

    @Test
    void operators() {
        List<HighlightToken> tokens = highlighter.highlight("a + b * c");
        assertThat(tokens).filteredOn(t -> t.category() == OPERATOR).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void booleanAndNullLiterals() {
        List<HighlightToken> tokens = highlighter.highlight("true && false || null");
        assertThat(tokens).filteredOn(t -> t.category() == LITERAL).hasSize(3);
    }

    @Test
    void lineComment() {
        List<HighlightToken> tokens = highlighter.highlight("x = 1 // set x");
        assertThat(tokens).anyMatch(t -> t.category() == COMMENT
                && "// set x".equals("x = 1 // set x".substring(t.start(), t.end())));
    }

    @Test
    void blockComment() {
        List<HighlightToken> tokens = highlighter.highlight("x /* middle */ + y");
        assertThat(tokens).anyMatch(t -> t.category() == COMMENT
                && "/* middle */".equals("x /* middle */ + y".substring(t.start(), t.end())));
    }

    @Test
    void identifiers() {
        List<HighlightToken> tokens = highlighter.highlight("salary * 0.1");
        assertThat(tokens).anyMatch(t -> t.category() == IDENTIFIER
                && "salary".equals("salary * 0.1".substring(t.start(), t.end())));
    }

    @Test
    void controlFlowKeywords() {
        List<HighlightToken> tokens = highlighter.highlight("if (x > 0) return x; else return -x;");
        assertThat(tokens).filteredOn(t -> t.category() == KEYWORD
                && List.of("if", "return", "else").contains(
                        "if (x > 0) return x; else return -x;".substring(t.start(), t.end())))
                .hasSize(4);
    }

    @Test
    void emptyInput() {
        List<HighlightToken> tokens = highlighter.highlight("");
        assertThat(tokens).isEmpty();
    }

    @Test
    void tokensSpanEntireInput() {
        String input = "int x = 42";
        List<HighlightToken> tokens = highlighter.highlight(input);
        assertThat(tokens).isNotEmpty();
        assertThat(tokens.get(0).start()).isEqualTo(0);
        assertThat(tokens.get(tokens.size() - 1).end()).isEqualTo(input.length());
    }

    @Test
    void tokensAreContiguous() {
        String input = "var name = \"hello\"";
        List<HighlightToken> tokens = highlighter.highlight(input);
        for (int i = 1; i < tokens.size(); i++) {
            assertThat(tokens.get(i).start())
                    .as("token %d end should meet token %d start", i - 1, i)
                    .isEqualTo(tokens.get(i - 1).end());
        }
    }

    @Test
    void charLiteral() {
        List<HighlightToken> tokens = highlighter.highlight("char c = 'A'");
        assertThat(tokens).anyMatch(t -> t.category() == STRING
                && "'A'".equals("char c = 'A'".substring(t.start(), t.end())));
    }

    @Test
    void foreachMvelKeyword() {
        List<HighlightToken> tokens = highlighter.highlight("foreach (item : list) { }");
        assertThat(tokens).anyMatch(t -> t.category() == MVEL_KEYWORD
                && "foreach".equals("foreach (item : list) { }".substring(t.start(), t.end())));
    }

    @Test
    void modifyMvelKeyword() {
        List<HighlightToken> tokens = highlighter.highlight("modify (person) { name = \"Bob\" }");
        assertThat(tokens).anyMatch(t -> t.category() == MVEL_KEYWORD
                && "modify".equals("modify (person) { name = \"Bob\" }".substring(t.start(), t.end())));
    }

    @Test
    void powerOperator() {
        List<HighlightToken> tokens = highlighter.highlight("x ** 2");
        assertThat(tokens).anyMatch(t -> t.category() == OPERATOR
                && "**".equals("x ** 2".substring(t.start(), t.end())));
    }

    @Test
    void elvisOperator() {
        List<HighlightToken> tokens = highlighter.highlight("name ?: \"default\"");
        assertThat(tokens).anyMatch(t -> t.category() == OPERATOR
                && "?:".equals("name ?: \"default\"".substring(t.start(), t.end())));
    }

    @Test
    void newKeyword() {
        List<HighlightToken> tokens = highlighter.highlight("new ArrayList()");
        assertThat(tokens).anyMatch(t -> t.category() == KEYWORD
                && "new".equals("new ArrayList()".substring(t.start(), t.end())));
    }

    @Test
    void malformedInputProducesTokens() {
        List<HighlightToken> tokens = highlighter.highlight("int x = @#$");
        assertThat(tokens).isNotEmpty();
    }

    @Test
    void allLexerTokenTypesCategorized() throws Exception {
        Set<Integer> allCategorized = new HashSet<>();
        for (Field f : MvelHighlighter.class.getDeclaredFields()) {
            if (f.getType() == Set.class) {
                f.setAccessible(true);
                @SuppressWarnings("unchecked")
                Set<Integer> set = (Set<Integer>) f.get(null);
                allCategorized.addAll(set);
            }
        }
        allCategorized.add(Mvel3Lexer.IDENTIFIER);

        Set<Integer> uncategorized = new HashSet<>();
        for (Field f : Mvel3Lexer.class.getDeclaredFields()) {
            if (f.getType() == int.class && !f.getName().startsWith("_")
                    && !f.getName().equals("EOF")) {
                int tokenType = f.getInt(null);
                if (tokenType > 0 && !allCategorized.contains(tokenType)) {
                    uncategorized.add(tokenType);
                }
            }
        }

        assertThat(uncategorized)
                .as("Token types in Mvel3Lexer not mapped in MvelHighlighter — "
                        + "add them to the appropriate category set")
                .isEmpty();
    }
}
