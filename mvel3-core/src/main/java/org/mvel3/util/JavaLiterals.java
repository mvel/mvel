package org.mvel3.util;

/** What the text of a literal in Java code stands for. */
public final class JavaLiterals {

    private JavaLiterals() {
    }

    /**
     * Replaces the escapes in a string, character or text block literal. As in Java, unicode escapes are replaced first,
     * wherever they are, so that <code>&#92;u005cn</code> is a line break.
     *
     * @param text the literal without its quotes
     * @throws IllegalArgumentException if there is an escape that Java does not have
     */
    public static String unescape(String text) {
        return text.indexOf('\\') < 0 ? text : replaceUnicode(text).translateEscapes();
    }

    /**
     * The text that a text block stands for.
     *
     * @param content what is between the line with the opening quotes and the closing quotes
     */
    public static String textBlock(String content) {
        return replaceUnicode(content).stripIndent().translateEscapes(); // which also makes \n of each line break
    }

    private static String replaceUnicode(String text) {
        StringBuilder result = new StringBuilder(text.length());
        int           i      = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c != '\\' || i + 1 == text.length()) {
                result.append(c);
                i++;
            } else if (text.charAt(i + 1) != 'u') { // an escaped backslash does not start a unicode escape
                result.append(c).append(text.charAt(i + 1));
                i += 2;
            } else {
                int digits = i + 1;
                while (digits < text.length() && text.charAt(digits) == 'u') {digits++;}
                if (digits + 4 > text.length()) {
                    throw new IllegalArgumentException("Invalid unicode escape in " + text);
                }
                result.append((char) Integer.parseInt(text.substring(digits, digits + 4), 16));
                i = digits + 4;
            }
        }
        return result.toString();
    }
}
