package org.mvel3.repl;

import org.jline.reader.Highlighter;
import org.jline.reader.LineReader;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;

import java.util.List;
import java.util.regex.Pattern;

public class JLineMvelHighlighter implements Highlighter {

    private static final AttributedStyle KEYWORD_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.BLUE).bold();
    private static final AttributedStyle MVEL_KEYWORD_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.MAGENTA).bold();
    private static final AttributedStyle STRING_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN);
    private static final AttributedStyle NUMBER_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN);
    private static final AttributedStyle COMMENT_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.WHITE).faint();
    private static final AttributedStyle LITERAL_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN).bold();
    private static final AttributedStyle OPERATOR_STYLE =
            AttributedStyle.DEFAULT.foreground(AttributedStyle.YELLOW);

    private final MvelHighlighter highlighter = new MvelHighlighter();

    @Override
    public AttributedString highlight(LineReader reader, String buffer) {
        List<HighlightToken> tokens = highlighter.highlight(buffer);
        if (tokens.isEmpty()) {
            return new AttributedString(buffer);
        }

        AttributedStringBuilder builder = new AttributedStringBuilder();
        for (HighlightToken token : tokens) {
            String text = buffer.substring(token.start(), token.end());
            builder.styled(styleFor(token.category()), text);
        }
        return builder.toAttributedString();
    }

    @Override
    public void setErrorPattern(Pattern errorPattern) {
    }

    @Override
    public void setErrorIndex(int errorIndex) {
    }

    private AttributedStyle styleFor(HighlightCategory category) {
        return switch (category) {
            case KEYWORD -> KEYWORD_STYLE;
            case MVEL_KEYWORD -> MVEL_KEYWORD_STYLE;
            case STRING -> STRING_STYLE;
            case NUMBER -> NUMBER_STYLE;
            case COMMENT -> COMMENT_STYLE;
            case LITERAL -> LITERAL_STYLE;
            case OPERATOR -> OPERATOR_STYLE;
            case IDENTIFIER, DEFAULT -> AttributedStyle.DEFAULT;
        };
    }
}
