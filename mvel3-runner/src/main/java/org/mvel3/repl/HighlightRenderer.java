package org.mvel3.repl;

import dev.tamboui.style.Color;
import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;

import java.util.ArrayList;
import java.util.List;

public class HighlightRenderer {

    private static final Style KEYWORD_STYLE = Style.create().fg(Color.BLUE).bold();
    private static final Style MVEL_KEYWORD_STYLE = Style.create().fg(Color.MAGENTA).bold();
    private static final Style STRING_STYLE = Style.create().fg(Color.GREEN);
    private static final Style NUMBER_STYLE = Style.create().fg(Color.CYAN);
    private static final Style COMMENT_STYLE = Style.create().fg(Color.WHITE).dim();
    private static final Style LITERAL_STYLE = Style.create().fg(Color.CYAN).bold();
    private static final Style OPERATOR_STYLE = Style.create().fg(Color.YELLOW);

    private final MvelHighlighter highlighter = new MvelHighlighter();

    public Line highlightLine(String input) {
        List<HighlightToken> tokens = highlighter.highlight(input);
        if (tokens.isEmpty()) {
            return Line.from(input);
        }
        List<Span> spans = new ArrayList<>();
        for (HighlightToken token : tokens) {
            String text = input.substring(token.start(), token.end());
            Style style = styleFor(token.category());
            if (style == null) {
                spans.add(Span.raw(text));
            } else {
                spans.add(Span.styled(text, style));
            }
        }
        return Line.from(spans);
    }

    private Style styleFor(HighlightCategory category) {
        return switch (category) {
            case KEYWORD -> KEYWORD_STYLE;
            case MVEL_KEYWORD -> MVEL_KEYWORD_STYLE;
            case STRING -> STRING_STYLE;
            case NUMBER -> NUMBER_STYLE;
            case COMMENT -> COMMENT_STYLE;
            case LITERAL -> LITERAL_STYLE;
            case OPERATOR -> OPERATOR_STYLE;
            case IDENTIFIER, DEFAULT -> null;
        };
    }
}
