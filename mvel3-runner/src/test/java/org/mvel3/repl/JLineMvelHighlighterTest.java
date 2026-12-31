package org.mvel3.repl;

import org.jline.utils.AttributedString;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JLineMvelHighlighterTest {

    private final JLineMvelHighlighter highlighter = new JLineMvelHighlighter();

    @Test
    void highlightPreservesText() {
        AttributedString result = highlighter.highlight(null, "int x = 42");
        assertThat(result.toString()).isEqualTo("int x = 42");
    }

    @Test
    void emptyInputReturnsEmpty() {
        AttributedString result = highlighter.highlight(null, "");
        assertThat(result.toString()).isEmpty();
    }

    @Test
    void highlightedStringHasCorrectLength() {
        String input = "double temp = 98.6 + offset";
        AttributedString result = highlighter.highlight(null, input);
        assertThat(result.length()).isEqualTo(input.length());
    }

    @Test
    void keywordsGetStyling() {
        AttributedString plain = new AttributedString("int x = 42");
        AttributedString highlighted = highlighter.highlight(null, "int x = 42");
        assertThat(highlighted.toAnsi()).isNotEqualTo(plain.toAnsi());
    }

    @Test
    void stringLiteralsGetStyling() {
        AttributedString highlighted = highlighter.highlight(null, "String s = \"hello\"");
        assertThat(highlighted.toAnsi()).contains("\u001b[");
    }

    @Test
    void mvelKeywordsGetStyling() {
        AttributedString highlighted = highlighter.highlight(null, "x in list");
        assertThat(highlighted.toAnsi()).contains("\u001b[");
    }
}
