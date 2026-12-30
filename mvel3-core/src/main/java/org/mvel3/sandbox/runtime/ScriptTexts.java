package org.mvel3.sandbox.runtime;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * What is called for the members of {@code String} and {@code CharSequence} that look at more than one character. What was called on a text has that as its second parameter.
 *
 * <p>Each charges a step for 64 characters, and what it makes before it is made. A text is always a {@link String}: a {@code CharSequence} of the host would run its code.
 */
public final class ScriptTexts {

    /** Text and array, without their content. */
    private static final int OBJECT = 48;

    private ScriptTexts() {}

    private static void read(Values values, long characters) {
        values.meter.steps(1 + (characters >> 6));
    }

    /** A text or an array of characters that is about to be made: at most two bytes for each, and one for the attempt of the JDK to do with less. */
    private static void write(Values values, long characters) {
        values.meter.bulk(characters);
        values.meter.memory(characters > Integer.MAX_VALUE - 8 ? Long.MAX_VALUE : OBJECT + 3 * characters);
    }

    /** A text that is about to be put together in an array. */
    private static void build(Values values, long characters) {
        write(values, characters);
        values.meter.memory(2 * characters);
    }

    private static String text(CharSequence text) {
        return (String) ScriptObjects.value(Objects.requireNonNull(text));
    }

    // Printed with a regular expression inside

    public static String floatToHexString(Values values, float number) {
        values.meter.steps(6);
        values.meter.memory(3_000);
        return Float.toHexString(number);
    }

    public static String doubleToHexString(Values values, double number) {
        values.meter.steps(6);
        values.meter.memory(3_000);
        return Double.toHexString(number);
    }

    // Made from others

    public static String newString(Values values, char[] characters) {
        return stringValueOf(values, characters);
    }

    public static String newString(Values values, char[] characters, int offset, int count) {
        return stringValueOf(values, characters, offset, count);
    }

    public static String newString(Values values, int[] codePoints, int offset, int count) {
        read(values, codePoints.length);
        write(values, 2L * Math.max(0, Math.min(codePoints.length, count)));
        return new String(codePoints, offset, count);
    }

    public static String stringValueOf(Values values, char[] characters) {
        read(values, 0);
        write(values, characters.length);
        return new String(characters);
    }

    public static String stringValueOf(Values values, char[] characters, int offset, int count) {
        read(values, characters.length);
        write(values, Math.max(0, Math.min(characters.length, count)));
        return new String(characters, offset, count);
    }

    public static String stringCopyValueOf(Values values, char[] characters) {
        return stringValueOf(values, characters);
    }

    public static String stringCopyValueOf(Values values, char[] characters, int offset, int count) {
        return stringValueOf(values, characters, offset, count);
    }

    public static String stringValueOf(Values values, Object object) {
        return values.text(object);
    }

    public static char[] toCharArray(Values values, String text) {
        read(values, 0);
        write(values, text.length());
        return text.toCharArray();
    }

    /** For {@code a + b + c}, where one of them is a text. */
    public static String join(Values values, Object... parts) {
        values.meter.step();
        values.meter.object(parts.length);
        String[] texts  = new String[parts.length];
        long     length = 0;
        for (int i = 0; i < parts.length; i++) {
            texts[i] = values.text(parts[i]);
            length += texts[i].length();
        }
        try {
            write(values, length);
        } catch (LimitReached e) {
            throw e.limit() == LimitReached.Limit.MEMORY ? e.with("Each + copies the whole text. Collect the parts in a list and use String.join") : e;
        }
        return String.join("", texts); // makes nothing but the result
    }

    public static String concat(Values values, String text, String other) {
        read(values, 0);
        write(values, (long) text.length() + other.length());
        return text.concat(other);
    }

    public static String stringJoin(Values values, CharSequence between, CharSequence... parts) {
        return joined(values, between, Objects.requireNonNull(parts));
    }

    public static String stringJoin(Values values, CharSequence between, Iterable<? extends CharSequence> parts) {
        if (!(Objects.requireNonNull(parts) instanceof Collection<?> collection)) {throw new SecurityException(parts.getClass().getName() + " is not a collection of this script");}
        return joined(values, between, ScriptCollection.known(collection).elements());
    }

    private static String joined(Values values, CharSequence between, Object[] parts) {
        String separator = text(between);
        values.meter.steps(1 + (parts.length >> 2));
        values.meter.object(2L * parts.length);
        String[] texts  = new String[parts.length];
        long     length = parts.length == 0 ? 0 : (parts.length - 1L) * separator.length();
        for (int i = 0; i < parts.length; i++) {
            texts[i] = parts[i] == null ? "null" : text((CharSequence) parts[i]);
            length += texts[i].length();
        }
        write(values, length);
        return String.join(separator, texts);
    }

    public static String repeat(Values values, String text, int count) {
        read(values, 0);
        if (count > 0) {write(values, (long) text.length() * count);}
        return text.repeat(count);
    }

    // Parts of a text

    public static CharSequence subSequence(Values values, CharSequence text, int from, int to) {
        return substring(values, text(text), from, to);
    }

    public static String substring(Values values, String text, int from) {
        return substring(values, text, from, text.length());
    }

    public static String substring(Values values, String text, int from, int to) {
        read(values, 0);
        write(values, Math.max(0, Math.min(text.length(), (long) to - from)));
        return text.substring(from, to);
    }

    public static String trim(Values values, String text) {
        return part(values, text).trim();
    }

    public static String strip(Values values, String text) {
        return part(values, text).strip();
    }

    public static String stripLeading(Values values, String text) {
        return part(values, text).stripLeading();
    }

    public static String stripTrailing(Values values, String text) {
        return part(values, text).stripTrailing();
    }

    private static String part(Values values, String text) {
        read(values, text.length());
        write(values, text.length());
        return text;
    }

    /** Where {@code part} is a pattern, not a plain text, it is refused: some would take longer than anyone can wait. */
    public static String[] split(Values values, String text, String part) {
        return split(values, text, part, 0);
    }

    public static String[] split(Values values, String text, String part, int limit) {
        String         plain  = plain(values, part);
        Search         search = new Search(values, plain, false);
        List<String>   pieces = new ArrayList<>();
        int            done   = 0;
        values.meter.memory(120); // the search and the list
        if (plain.isEmpty()) {
            // each character on its own
            while (done < text.length() && (limit <= 0 || pieces.size() < limit - 1)) {add(values, pieces, text.substring(done, ++done));}
        } else {
            read(values, text.length());
            for (int next = search.next(text, 0); next >= 0 && (limit <= 0 || pieces.size() < limit - 1); next = search.next(text, done)) {
                add(values, pieces, text.substring(done, next));
                done = next + plain.length();
            }
        }
        if (pieces.isEmpty()) {return new String[] {text};}
        add(values, pieces, text.substring(done));
        int size = pieces.size();
        while (limit == 0 && size > 0 && pieces.get(size - 1).isEmpty()) {size--;}
        return pieces.subList(0, size).toArray(new String[0]);
    }

    /** The piece has been made already, but is not longer than the text. */
    private static void add(Values values, List<String> pieces, String piece) {
        values.meter.memory(2 * OBJECT + 3L * piece.length());
        values.meter.bulk(piece.length());
        if ((pieces.size() & 15) == 0) {values.meter.step();}
        pieces.add(piece);
    }

    /** The text that a pattern stands for. */
    private static String plain(Values values, String pattern) {
        read(values, 4L * pattern.length());
        write(values, pattern.length());
        values.meter.memory(3L * pattern.length()); // the builder, twice if a wide character comes late
        StringBuilder result = new StringBuilder(pattern.length());
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\\') {
                if (++i == pattern.length()) {throw noPattern();}
                c = pattern.charAt(i);
                switch (c) {
                    case 'n': c = '\n'; break;
                    case 't': c = '\t'; break;
                    case 'r': c = '\r'; break;
                    default:
                        if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9') {throw noPattern();}
                }
            } else if (".$|()[{^?*+".indexOf(c) >= 0) {
                throw noPattern();
            }
            if (Character.isSurrogate(c)) {
                // half of a character is never found in Java
                boolean isWhole = Character.isHighSurrogate(c) && i + 1 < pattern.length() && Character.isLowSurrogate(pattern.charAt(i + 1));
                if (!isWhole) {throw noPattern();}
                result.append(c);
                c = pattern.charAt(++i);
            }
            result.append(c);
        }
        return result.toString();
    }

    private static IllegalArgumentException noPattern() {
        return ScriptErrors.illegalArgument("Here split takes a plain text, not a pattern. Put \\\\ in front of a special character, as in \"\\\\|\"");
    }

    // Changed

    public static String replace(Values values, String text, char old, char by) {
        return part(values, text).replace(old, by);
    }

    public static String replace(Values values, String text, CharSequence old, CharSequence by) {
        String from = text(old);
        String to   = text(by);
        if (from.isEmpty()) {
            read(values, text.length());
            long length = text.length() + (text.length() + 1L) * to.length();
            build(values, length);
            values.meter.steps(text.length() >> 4);
            char[] result = new char[(int) length];
            to.getChars(0, to.length(), result, 0);
            for (int i = 0, at = to.length(); i < text.length(); i++) {
                result[at++] = text.charAt(i);
                to.getChars(0, to.length(), result, at);
                at += to.length();
            }
            return new String(result);
        }
        read(values, text.length());
        Search search  = new Search(values, from, false);
        long   matches = 0;
        for (int next = search.next(text, 0); next >= 0; next = search.next(text, next + from.length())) {matches++;}
        if (matches == 0) {return text;}
        long length = text.length() + matches * (to.length() - (long) from.length());
        read(values, text.length());
        values.meter.steps(matches >> 4);
        build(values, length);
        char[] result = new char[(int) length];
        int    done   = 0;
        int    at     = 0;
        for (int next = search.next(text, 0); next >= 0; next = search.next(text, done)) {
            text.getChars(done, next, result, at);
            at += next - done;
            to.getChars(0, to.length(), result, at);
            at += to.length();
            done = next + from.length();
        }
        text.getChars(done, text.length(), result, at);
        return new String(result);
    }

    /** Always in the same way, whatever the language of the machine is. */
    public static String toLowerCase(Values values, String text) {
        return inCase(values, text, false);
    }

    /** Always in the same way, whatever the language of the machine is. */
    public static String toUpperCase(Values values, String text) {
        return inCase(values, text, true);
    }

    /** The letters that become more than one in upper case. The JDK copies the whole text for each of them. */
    private static final class Longer {
        /** By the upper and the lower half of the letter. Most of the former have none. */
        private static final String[][] UPPER = new String[256][];

        static {
            for (int c = 0x80; c <= Character.MAX_VALUE; c++) {
                String upper = String.valueOf((char) c).toUpperCase(Locale.ROOT);
                if (upper.length() == 1) {continue;}
                if (UPPER[c >> 8] == null) {UPPER[c >> 8] = new String[256];}
                UPPER[c >> 8][c & 0xff] = upper;
            }
        }

        /** Null for all other letters. */
        static String upper(char c) {
            String[] page = UPPER[c >> 8];
            return page == null ? null : page[c & 0xff];
        }
    }

    private static final char SIGMA       = '\u03a3';
    private static final char FINAL_SIGMA = '\u03c2';
    private static final char LOWER_SIGMA = '\u03c3';
    /** The only letter that becomes more than one in lower case: an i, and a dot to put on it. */
    private static final char I_WITH_DOT  = '\u0130';
    private static final char DOT         = '\u0307';

    private static String inCase(Values values, String text, boolean isUpper) {
        read(values, text.length());
        long    length    = text.length();
        boolean isSpecial = false;
        boolean hasSigma  = false;
        boolean isWider   = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '\u0080') {continue;}
            if (isUpper) {
                String upper = Longer.upper(c);
                isSpecial |= c == I_WITH_DOT; // stays as it is, but the JDK makes an array for each
                isWider |= c == '\u00b5' || c == '\u00ff'; // one byte in lower case, two in upper case
                if (upper != null) {
                    isSpecial = true;
                    length += upper.length() - 1;
                }
            } else if (c == SIGMA) {
                isSpecial = true;
                hasSigma  = true;
            } else if (c == I_WITH_DOT) {
                isSpecial = true;
                length++;
            }
            isSpecial |= Character.isSurrogate(c); // for these the JDK makes an array each
        }
        if (!isSpecial) {
            write(values, length);
            if (isWider) {values.meter.memory(3 * length);}
            return isUpper ? text.toUpperCase(Locale.ROOT) : text.toLowerCase(Locale.ROOT);
        }
        values.meter.bulk(length);
        build(values, length);
        char[] result = new char[(int) length];
        int    at     = 0;
        Sigmas sigmas = null;
        if (hasSigma) {
            values.meter.bulk(2L * text.length());
            values.meter.memory(8L * text.length() + 1000);
            sigmas = new Sigmas(text);
        }
        for (int i = 0; i < text.length(); i++) {
            char   c     = text.charAt(i);
            String upper = isUpper ? Longer.upper(c) : null;
            if (upper != null) {
                upper.getChars(0, upper.length(), result, at);
                at += upper.length();
            } else if (!isUpper && c == I_WITH_DOT) {
                result[at++] = 'i';
                result[at++] = DOT;
            } else if (!isUpper && c == SIGMA) {
                result[at++] = sigmas.isFinal(i) ? FINAL_SIGMA : LOWER_SIGMA;
            } else if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                int whole = text.codePointAt(i++);
                at += Character.toChars(isUpper ? Character.toUpperCase(whole) : Character.toLowerCase(whole), result, at);
            } else {
                result[at++] = isUpper ? Character.toUpperCase(c) : Character.toLowerCase(c);
            }
        }
        return new String(result);
    }

    /** Which sigma is the last letter of a word that has others before it. The JDK looks for the words anew for each of them. */
    private static final class Sigmas {
        private final String        text;
        private final BreakIterator words = BreakIterator.getWordInstance(Locale.ROOT);
        private       int           end;
        /** The first and the last letter with a case in the current word, or -1. */
        private       int           first;
        private       int           last;

        Sigmas(String text) {
            this.text = text;
            words.setText(text);
        }

        /** To be asked from left to right. */
        boolean isFinal(int index) {
            while (end <= index) {
                int start = end;
                end   = words.next();
                first = -1;
                last  = -1;
                for (int i = start; i < end; ) {
                    int c = text.codePointAt(i);
                    if (hasCase(c)) {
                        if (first < 0) {first = i;}
                        last = i;
                    }
                    i += Character.charCount(c);
                }
            }
            return first < index && last == index;
        }

        /** Also some that Unicode counts as such, though they are no letters: the same as the JDK takes. */
        private static boolean hasCase(int c) {
            int type = Character.getType(c);
            return type == Character.UPPERCASE_LETTER || type == Character.LOWERCASE_LETTER || type == Character.TITLECASE_LETTER || c >= 0x2b0 && c <= 0x2b8 || c == 0x2c0 || c == 0x2c1
                   || c >= 0x2e0 && c <= 0x2e4 || c == 0x345 || c == 0x37a || c >= 0x1d2c && c <= 0x1d61 || c >= 0x2160 && c <= 0x217f;
        }
    }

    public static String indent(Values values, String text, int n) {
        lines(values, text, Math.max(0, n));
        return text.indent(n);
    }

    public static String stripIndent(Values values, String text) {
        lines(values, text, 0);
        return text.stripIndent();
    }

    private static void lines(Values values, String text, int more) {
        read(values, 4L * text.length());
        long lines = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {lines++;}
        }
        values.meter.steps(lines);
        values.meter.memory(600 + 120 * lines + 8L * text.length()); // each line on its own, and a builder
        values.meter.memory(4 * lines * more);
        write(values, 2 * lines * more + text.length() + 1);
    }

    public static String translateEscapes(Values values, String text) {
        read(values, 4L * text.length());
        write(values, 2L * text.length());
        return text.translateEscapes();
    }

    public static <R> R transform(Values values, String text, Function<? super String, ? extends R> function) {
        ScriptObjects.function(function);
        values.meter.step();
        return text.transform(function);
    }

    // Asked

    public static int codePointCount(Values values, String text, int from, int to) {
        read(values, text.length());
        return text.codePointCount(from, to);
    }

    public static int offsetByCodePoints(Values values, String text, int index, int offset) {
        read(values, text.length());
        return text.offsetByCodePoints(index, offset);
    }

    public static boolean isBlank(Values values, String text) {
        read(values, text.length());
        return text.isBlank();
    }

    public static boolean equalsIgnoreCase(Values values, String text, String other) {
        read(values, other == null || other.length() != text.length() ? 0 : 4L * text.length());
        return text.equalsIgnoreCase(other);
    }

    public static int compareToIgnoreCase(Values values, String text, String other) {
        read(values, 4L * Math.min(text.length(), other.length()));
        return text.compareToIgnoreCase(other);
    }

    public static Comparator<String> stringCaseInsensitiveOrder(Values values) {
        return ScriptComparators.ignoringCase(values);
    }

    public static int charSequenceCompare(Values values, CharSequence left, CharSequence right) {
        return values.compare(text(left), text(right));
    }

    public static boolean regionMatches(Values values, String text, int from, String other, int otherFrom, int length) {
        read(values, Math.min(text.length(), Math.max(0, length)));
        return text.regionMatches(from, other, otherFrom, length);
    }

    public static boolean regionMatches(Values values, String text, boolean isCaseIgnored, int from, String other, int otherFrom, int length) {
        read(values, 4L * Math.min(text.length(), Math.max(0, length)));
        return text.regionMatches(isCaseIgnored, from, other, otherFrom, length);
    }

    public static boolean startsWith(Values values, String text, String start) {
        return startsWith(values, text, start, 0);
    }

    public static boolean startsWith(Values values, String text, String start, int from) {
        read(values, Math.min(text.length(), start.length()));
        return text.startsWith(start, from);
    }

    public static boolean endsWith(Values values, String text, String end) {
        read(values, Math.min(text.length(), end.length()));
        return text.endsWith(end);
    }

    public static int indexOf(Values values, String text, int character) {
        return indexOf(values, text, character, 0);
    }

    public static int indexOf(Values values, String text, int character, int from) {
        read(values, text.length());
        return text.indexOf(character, from);
    }

    public static int lastIndexOf(Values values, String text, int character) {
        return lastIndexOf(values, text, character, text.length() - 1);
    }

    public static int lastIndexOf(Values values, String text, int character, int from) {
        read(values, text.length());
        return text.lastIndexOf(character, from);
    }

    public static boolean contains(Values values, String text, CharSequence part) {
        return indexOf(values, text, text(part), 0) >= 0;
    }

    public static int indexOf(Values values, String text, String part) {
        return indexOf(values, text, part, 0);
    }

    public static int indexOf(Values values, String text, String part, int from) {
        int start = Math.min(text.length(), Math.max(0, from));
        read(values, text.length() - start);
        return part.length() > text.length() - start ? -1 : new Search(values, part, false).next(text, start);
    }

    public static int lastIndexOf(Values values, String text, String part) {
        return lastIndexOf(values, text, part, text.length());
    }

    public static int lastIndexOf(Values values, String text, String part, int from) {
        int start = Math.min(text.length() - part.length(), from);
        read(values, start < 0 ? 0 : part.length() <= Search.SHORT ? start : 2L * (start + part.length())); // slower than forwards
        return start < 0 ? -1 : new Search(values, part, true).next(text, start);
    }

    /**
     * Looks at each character of a text about once, whatever is searched for. The JDK can compare each character of one text with each of the other.
     *
     * <p>The way of Knuth, Morris and Pratt. Backwards it is the same with both texts read from their ends.
     */
    private static final class Search {
        /** Up to here the JDK is as fast, and mostly faster. */
        private static final int SHORT = 8;

        private final String  part;
        private final boolean isBackwards;
        /** For each number of characters that fit: how many still fit if the next one does not. Null for a short text. */
        private final int[]   fits;

        /** What goes through a text has to be charged by the caller. */
        Search(Values values, String part, boolean isBackwards) {
            this.part        = part;
            this.isBackwards = isBackwards;
            int length = part.length();
            if (length <= SHORT) {
                fits = null;
                return;
            }
            values.meter.steps(1 + (length >> 6));
            values.meter.memory(48 + 4L * length);
            fits = new int[length];
            for (int i = 1, n = 0; i < length; i++) {
                while (n > 0 && at(i) != at(n)) {n = fits[n - 1];}
                if (at(i) == at(n)) {n++;}
                fits[i] = n;
            }
        }

        private char at(int i) {
            return part.charAt(isBackwards ? part.length() - 1 - i : i);
        }

        /** @param from where a match can begin at the earliest, or at the latest if it goes backwards */
        int next(String text, int from) {
            if (fits == null) {return isBackwards ? text.lastIndexOf(part, from) : text.indexOf(part, from);}
            int n = 0;
            if (isBackwards) {
                for (int i = from + part.length() - 1; i >= 0; i--) {
                    char c = text.charAt(i);
                    while (n > 0 && at(n) != c) {n = fits[n - 1];}
                    if (at(n) == c && ++n == part.length()) {return i;}
                }
                return -1;
            }
            for (int i = from; i < text.length(); i++) {
                char c = text.charAt(i);
                while (n > 0 && part.charAt(n) != c) {n = fits[n - 1];}
                if (part.charAt(n) == c && ++n == part.length()) {return i - n + 1;}
            }
            return -1;
        }
    }
}
