package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptTextsTest {

    /** Few letters, so that parts are often found, and those that are special somewhere. */
    private static final String[] LETTERS = {"a", "b", "A", "a", "b", " ", "\n", "\r", "\t", ",", "|", "\\", "n", "\u03a3", "\u03c3", "\u0130", "\u00df", "\ufb01", "\u0345", "\u02b1", "'", ".", "1", "\ud83d\ude00", "\ud801\udc00",
                                              "\ud83d", "\ude00", "\u1f52", "\u00e9", "-"};

    private Values values = ValuesTest.values(Limits.DEFAULT);

    private static String text(Random random, int most, int letters) {
        StringBuilder result = new StringBuilder();
        for (int i = random.nextInt(most + 1); i > 0; i--) {result.append(LETTERS[random.nextInt(letters)]);}
        return result.toString();
    }

    private static Object outcome(Supplier<Object> code) {
        try {
            Object result = code.get();
            return result instanceof char[] characters ? new String(characters) + " as array" : result instanceof Object[] array ? Arrays.asList(array) : result;
        } catch (RuntimeException e) {
            // which of these it is differs between versions of Java
            return e instanceof IndexOutOfBoundsException ? IndexOutOfBoundsException.class : e.getClass();
        }
    }

    private static void same(String what, Supplier<Object> ours, Supplier<Object> java) {
        assertThat(outcome(ours)).as(what).isEqualTo(outcome(java));
    }

    @Test
    void textsBehaveAsInJava() {
        for (int seed = 0; seed < 20_000; seed++) {
            if (seed % 100 == 0) {values = ValuesTest.values(Limits.DEFAULT);}
            Random random  = new Random(seed);
            int    letters = random.nextBoolean() ? 3 : LETTERS.length;
            String t       = text(random, 40, letters);
            String other   = random.nextInt(4) == 0 ? t : random.nextInt(4) == 0 && t.length() > 9 ? t.substring(t.length() / 3, t.length() - 2) : text(random, random.nextInt(20), letters);
            int    i       = random.nextInt(50) - 5;
            int    j       = random.nextInt(50) - 5;
            char   c       = LETTERS[random.nextInt(letters)].charAt(0);
            String as      = t + " / " + other + " " + i + " " + j;
            same(as, () -> ScriptTexts.indexOf(values, t, other), () -> t.indexOf(other));
            same(as, () -> ScriptTexts.indexOf(values, t, other, i), () -> t.indexOf(other, i));
            same(as, () -> ScriptTexts.lastIndexOf(values, t, other), () -> t.lastIndexOf(other));
            same(as, () -> ScriptTexts.lastIndexOf(values, t, other, i), () -> t.lastIndexOf(other, i));
            same(as, () -> ScriptTexts.contains(values, t, other), () -> t.contains(other));
            same(as, () -> ScriptTexts.replace(values, t, other, "xy"), () -> t.replace(other, "xy"));
            same(as, () -> ScriptTexts.replace(values, t, other, ""), () -> t.replace(other, ""));
            same(as, () -> ScriptTexts.replace(values, t, c, 'z'), () -> t.replace(c, 'z'));
            // the JDK does not see a letter of two characters that stands before a sigma, see the test below
            if (!t.contains("\ud801") || !t.contains("\u03a3")) {same(as, () -> ScriptTexts.toLowerCase(values, t), () -> t.toLowerCase(Locale.ROOT));}
            same(as, () -> ScriptTexts.toUpperCase(values, t), () -> t.toUpperCase(Locale.ROOT));
            same(as, () -> ScriptTexts.indexOf(values, t, c), () -> t.indexOf(c));
            same(as, () -> ScriptTexts.indexOf(values, t, c, i), () -> t.indexOf(c, i));
            same(as, () -> ScriptTexts.lastIndexOf(values, t, c), () -> t.lastIndexOf(c));
            same(as, () -> ScriptTexts.lastIndexOf(values, t, c, i), () -> t.lastIndexOf(c, i));
            same(as, () -> ScriptTexts.substring(values, t, i), () -> t.substring(i));
            same(as, () -> ScriptTexts.substring(values, t, i, j), () -> t.substring(i, j));
            same(as, () -> ScriptTexts.subSequence(values, t, i, j), () -> t.subSequence(i, j));
            same(as, () -> ScriptTexts.trim(values, t), t::trim);
            same(as, () -> ScriptTexts.strip(values, t), t::strip);
            same(as, () -> ScriptTexts.stripLeading(values, t), t::stripLeading);
            same(as, () -> ScriptTexts.stripTrailing(values, t), t::stripTrailing);
            same(as, () -> ScriptTexts.isBlank(values, t), t::isBlank);
            same(as, () -> ScriptTexts.concat(values, t, other), () -> t.concat(other));
            same(as, () -> ScriptTexts.repeat(values, t, i), () -> t.repeat(i));
            same(as, () -> ScriptTexts.indent(values, t, i), () -> t.indent(i));
            same(as, () -> ScriptTexts.stripIndent(values, t), t::stripIndent);
            same(as, () -> ScriptTexts.translateEscapes(values, t), t::translateEscapes);
            same(as, () -> ScriptTexts.codePointCount(values, t, i, j), () -> t.codePointCount(i, j));
            same(as, () -> ScriptTexts.offsetByCodePoints(values, t, i, j), () -> t.offsetByCodePoints(i, j));
            same(as, () -> ScriptTexts.equalsIgnoreCase(values, t, other), () -> t.equalsIgnoreCase(other));
            same(as, () -> ScriptTexts.equalsIgnoreCase(values, t, null), () -> t.equalsIgnoreCase(null));
            same(as, () -> ScriptTexts.compareToIgnoreCase(values, t, other), () -> t.compareToIgnoreCase(other));
            same(as, () -> ScriptTexts.stringCaseInsensitiveOrder(values).compare(t, other), () -> String.CASE_INSENSITIVE_ORDER.compare(t, other));
            same(as, () -> ScriptTexts.charSequenceCompare(values, t, other), () -> CharSequence.compare(t, other));
            same(as, () -> ScriptTexts.regionMatches(values, t, i, other, j, 3), () -> t.regionMatches(i, other, j, 3));
            same(as, () -> ScriptTexts.regionMatches(values, t, true, i, other, j, i), () -> t.regionMatches(true, i, other, j, i));
            same(as, () -> ScriptTexts.startsWith(values, t, other), () -> t.startsWith(other));
            same(as, () -> ScriptTexts.startsWith(values, t, other, i), () -> t.startsWith(other, i));
            same(as, () -> ScriptTexts.endsWith(values, t, other), () -> t.endsWith(other));
            same(as, () -> ScriptTexts.toCharArray(values, t), t::toCharArray);
            same(as, () -> ScriptTexts.newString(values, t.toCharArray()), () -> t);
            same(as, () -> ScriptTexts.newString(values, t.toCharArray(), i, j), () -> new String(t.toCharArray(), i, j));
            same(as, () -> ScriptTexts.newString(values, t.codePoints().toArray(), i, j), () -> new String(t.codePoints().toArray(), i, j));
            same(as, () -> ScriptTexts.join(values, t, i, null, other, c), () -> t + i + null + other + c);
            same(as, () -> ScriptTexts.stringJoin(values, other, t, null, "x"), () -> String.join(other, t, null, "x"));
            List<String> parts = ScriptCollections.listOf(values, t, "y", other);
            same(as, () -> ScriptTexts.stringJoin(values, other, parts), () -> String.join(other, t, "y", other));
        }
    }

    @Test
    void longPartsAreFoundAsInJava() {
        for (int seed = 0; seed < 2000; seed++) {
            if (seed % 20 == 0) {values = ValuesTest.values(Limits.DEFAULT);}
            Random random = new Random(seed);
            String part   = text(random, 30, 2) + "ab";
            StringBuilder all = new StringBuilder();
            for (int i = 0; i < 40; i++) {all.append(random.nextInt(3) == 0 ? part : part.substring(0, random.nextInt(part.length())));}
            String t = all.toString();
            same(part, () -> ScriptTexts.indexOf(values, t, part, 50), () -> t.indexOf(part, 50));
            same(part, () -> ScriptTexts.lastIndexOf(values, t, part, 300), () -> t.lastIndexOf(part, 300));
            same(part, () -> ScriptTexts.replace(values, t, part, "-"), () -> t.replace(part, "-"));
            same(part, () -> ScriptTexts.split(values, t, part), () -> t.split(part));
        }
    }

    @Test
    void plainTextsAreSplitAsInJava() {
        String[] patterns = {"", ",", "a", "ab", "\\|", "\\.", "\\\\", "]", "}", "\\n", "\\t", "\\r", "-", "\\-", "\\ ", ", ", "\ud83d\ude00", "\u03a3", "\\\u03a3"};
        for (int seed = 0; seed < 10_000; seed++) {
            if (seed % 100 == 0) {values = ValuesTest.values(Limits.DEFAULT);}
            Random random  = new Random(seed);
            String t       = text(random, 20, random.nextBoolean() ? 3 : LETTERS.length);
            String pattern = patterns[random.nextInt(patterns.length)];
            int    limit   = random.nextInt(6) - 1;
            same(t + " / " + pattern, () -> ScriptTexts.split(values, t, pattern), () -> t.split(pattern));
            same(t + " / " + pattern + " " + limit, () -> ScriptTexts.split(values, t, pattern, limit), () -> t.split(pattern, limit));
        }
        assertThat(ScriptTexts.split(values, "a,b", ",")).isExactlyInstanceOf(String[].class);
        for (String pattern : new String[] {"|", ".", "a+", "[ab]", "(a)", "a{2}", "^a", "a$", "\\s", "\\d", "\\", "\\Qa\\E", "\\1", "a*", "a?", "\ud83d"}) {
            assertThatThrownBy(() -> ScriptTexts.split(values, "a", pattern)).as(pattern).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("plain text");
        }
    }

    @Test
    void eachLetterChangesItsCaseAsInJava() {
        for (int c = 1; c < 0x20000; c++) {
            if ((c & 0xfff) == 1) {values = ValuesTest.values(Limits.DEFAULT);}
            if (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE || c == '\u03a3') {continue;}
            // the letters behind it make sure that ours does it, not the JDK
            String letter = new String(Character.toChars(c));
            assertThat(ScriptTexts.toUpperCase(values, letter + "\u00df")).isEqualTo(letter.toUpperCase(Locale.ROOT) + "SS");
            assertThat(ScriptTexts.toLowerCase(values, letter + "\u0130")).isEqualTo(letter.toLowerCase(Locale.ROOT) + "i\u0307");
        }
    }

    @Test
    void aSigmaAtTheEndOfAWord() {
        assertThat(ScriptTexts.toLowerCase(values, "\u039f\u03a3 \u03a3\u039f \u03a3 \u039f\u03a3.")).isEqualTo("\u03bf\u03c2 \u03c3\u03bf \u03c3 \u03bf\u03c2.");
        assertThat(ScriptTexts.toLowerCase(values, "\ud801\udc00\u03a3")).as("\u03c3 in Java").isEqualTo("\ud801\udc28\u03c2");
    }

    /** With the JDK the first takes 12 s, the second 300 MB. */
    @Test
    void lettersThatGetLongerAreFast() {
        for (String letter : new String[] {"\u03a3", "a\u03a3", "\u03a3 ", "\u0130", "\u00df", "\u1f52"}) {
            for (BiFunction<Values, String, String> code : List.<BiFunction<Values, String, String>>of(ScriptTexts::toLowerCase, ScriptTexts::toUpperCase)) {
                String text  = letter.repeat(100_000);
                long   start = System.nanoTime();
                assertThat(code.apply(ValuesTest.values(Limits.DEFAULT), text)).hasSizeGreaterThanOrEqualTo(text.length());
                assertThat(System.nanoTime() - start).isLessThan(1_000_000_000L);
            }
        }
    }

    /** With the JDK this takes 10 s. */
    @Test
    void searchingIsNotCharacterTimesCharacter() {
        String text  = "a".repeat(1_000_000);
        String part  = "a".repeat(100_000) + "b";
        long   steps = ValuesTest.steps(v -> {
            assertThat(ScriptTexts.indexOf(v, text, part)).isEqualTo(-1);
            assertThat(ScriptTexts.lastIndexOf(v, text, "b" + "a".repeat(100_000))).isEqualTo(-1);
            assertThat(ScriptTexts.replace(v, text, part, "")).isSameAs(text);
        });
        assertThat(steps).isBetween(3L * (1_000_000 >> 6), 5L * (1_000_000 >> 6)); // backwards counts twice
    }

    @Test
    void theSizeIsChargedBeforeTheWork() {
        String text = "a".repeat(100_000);
        for (Runnable code : List.<Runnable>of(() -> ScriptTexts.repeat(own(), text, Integer.MAX_VALUE), () -> ScriptTexts.replace(own(), text, "", text), () -> ScriptTexts.replace(own(), text, "a", text),
                                               () -> ScriptTexts.indent(own(), "a\n".repeat(1000), Integer.MAX_VALUE), () -> ScriptTexts.stringJoin(own(), text, ScriptCollections.nCopies(own(), 1000, "a")))) {
            assertThatThrownBy(code::run).isInstanceOf(LimitReached.class);
        }
        String[] result = {""};
        Values   own    = own();
        assertThatThrownBy(() -> {while (true) {result[0] = ScriptTexts.join(own, result[0], "0123456789");}}).isInstanceOf(LimitReached.class).hasMessageContaining("String.join");
        assertThat(own.meter.over()).isEqualTo(Limit.MEMORY);
        assertThat(result[0].length()).isBetween(18_000, 40_000);
    }

    private static Values own() {
        return ValuesTest.values(Limits.DEFAULT);
    }

    @Test
    void codeOfTheHostIsNotCalled() {
        CharSequence host = new CharSequence() {
            @Override
            public int length() {
                throw new AssertionError("code of the host was called");
            }

            @Override
            public char charAt(int index) {
                throw new AssertionError("code of the host was called");
            }

            @Override
            public CharSequence subSequence(int start, int end) {
                throw new AssertionError("code of the host was called");
            }

            @Override
            public String toString() {
                throw new AssertionError("code of the host was called");
            }
        };
        for (Runnable code : List.<Runnable>of(() -> ScriptTexts.contains(values, "a", host), () -> ScriptTexts.replace(values, "a", host, "b"), () -> ScriptTexts.replace(values, "a", "a", host), () -> ScriptTexts.stringJoin(values, host, "a"),
                                               () -> ScriptTexts.stringJoin(values, ",", host), () -> ScriptTexts.stringJoin(values, ",", List.of("a")), () -> ScriptTexts.subSequence(values, host, 0, 1),
                                               () -> ScriptTexts.stringJoin(values, ",", ScriptCollections.<CharSequence>listOf(values, host)), () -> ScriptTexts.charSequenceCompare(values, "a", host),
                                               () -> ScriptTexts.join(values, "a", new ValuesTest.Host("a")), () -> ScriptTexts.transform(values, "a", x -> x))) {
            assertThatThrownBy(code::run).isInstanceOf(SecurityException.class);
        }
        assertThat(ScriptTexts.<Object>transform(values, "a", Made.function(x -> x + "b"))).isEqualTo("ab");
        assertThatThrownBy(() -> ScriptTexts.contains(values, "a", null)).isInstanceOf(NullPointerException.class);
    }
}
