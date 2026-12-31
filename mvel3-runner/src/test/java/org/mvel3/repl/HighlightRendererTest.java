package org.mvel3.repl;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HighlightRendererTest {

    private final HighlightRenderer renderer = new HighlightRenderer();

    @Test
    void highlightedLinePreservesContent() {
        Line line = renderer.highlightLine("int x = 42");
        assertThat(line.rawContent()).isEqualTo("int x = 42");
    }

    @Test
    void keywordsGetStyledSpans() {
        Line line = renderer.highlightLine("if (true) return 0");
        List<Span> spans = line.spans();
        assertThat(spans).isNotEmpty();
        assertThat(spans.get(0).content()).isEqualTo("if");
        assertThat(spans.get(0).style()).isNotNull();
    }

    @Test
    void identifiersGetRawSpans() {
        Line line = renderer.highlightLine("salary");
        List<Span> spans = line.spans();
        assertThat(spans).hasSize(1);
        assertThat(spans.get(0).content()).isEqualTo("salary");
    }

    @Test
    void emptyInputProducesEmptyLine() {
        Line line = renderer.highlightLine("");
        assertThat(line.rawContent()).isEmpty();
    }

    @Test
    void mixedExpressionHasMultipleSpans() {
        Line line = renderer.highlightLine("int count = 10 + 20");
        assertThat(line.spans().size()).isGreaterThan(1);
        assertThat(line.rawContent()).isEqualTo("int count = 10 + 20");
    }

    @Test
    void stringLiteralHighlighted() {
        Line line = renderer.highlightLine("String s = \"hello\"");
        assertThat(line.rawContent()).isEqualTo("String s = \"hello\"");
        boolean hasStyledString = line.spans().stream()
                .anyMatch(s -> s.content().equals("\"hello\"") && s.style() != null);
        assertThat(hasStyledString).isTrue();
    }

    @Test
    void mvelKeywordHighlighted() {
        Line line = renderer.highlightLine("x in list");
        boolean hasStyledIn = line.spans().stream()
                .anyMatch(s -> s.content().equals("in") && s.style() != null);
        assertThat(hasStyledIn).isTrue();
    }
}
