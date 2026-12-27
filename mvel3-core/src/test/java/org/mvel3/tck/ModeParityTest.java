package org.mvel3.tck;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.ClassFilter;
import org.mvel3.ClassFilterException;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Scripts that once worked, or gave the same answer, in only one of the two modes. The variables have declared types,
 * as in rules.
 */
public class ModeParityTest {

    public static class Person {
        private int    age  = 5;
        private String name = "Ann";

        public Person() {}

        public Person(String name, String... nicknames) {
            this.name = name + String.join("", nicknames);
        }

        public int getAge() {return age;}

        public void setAge(int age) {this.age = age;}

        public String getName() {return name;}

        public void setName(String name) {this.name = name;}

        public String join(String... parts) {return String.join("+", parts);}
    }

    private final Map<String, Object>      values = new HashMap<>();
    private final Map<String, Declaration<?>> types = new HashMap<>();

    @AfterEach
    void clear() {
        values.clear();
        types.clear();
    }

    private void variable(String name, Class<?> type, Object value) {
        types.put(name, Declaration.of(name, type));
        values.put(name, value);
    }

    private void variable(String name, Class<?> type, String generics, Object value) {
        types.put(name, Declaration.of(name, Type.type(type, generics)));
        values.put(name, value);
    }

    private Object eval(Mode mode, String script) {
        return eval(mode, script, Object.class);
    }

    private <T> T eval(Mode mode, String script, Class<T> out) {
        var target = MVEL.<Object>map(types.values().toArray(new Declaration[0])).out(out);
        var content = script.endsWith(";") || script.endsWith("}") ? target.block(script) : target.expression(script);
        return content.imports(Set.of(Person.class.getCanonicalName(), "java.math.BigDecimal", "java.math.BigInteger"))
                      .compile(mode).eval(values);
    }

    private void check(Mode mode, String script, Object expected) {
        assertThat(eval(mode, script)).as("%s: %s", mode, script).isEqualTo(expected);
    }

    // --- numbers ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void mixedNumbersKeepTheWiderType(Mode mode) {
        variable("amount", BigDecimal.class, new BigDecimal("5.50"));
        variable("count", long.class, 7L);
        variable("rate", double.class, 2.5);
        variable("part", float.class, 2.5f);
        variable("big", BigInteger.class, BigInteger.valueOf(9));
        variable("i", int.class, 7);

        check(mode, "amount + count", new BigDecimal("12.50"));
        check(mode, "count - amount", new BigDecimal("1.50"));
        check(mode, "amount * count", new BigDecimal("38.50"));
        check(mode, "amount + rate", new BigDecimal("8.00"));
        check(mode, "big + count", BigInteger.valueOf(16));
        check(mode, "part + i", 9.5f);
        check(mode, "part * part", 6.25f);
        check(mode, "amount += count; return amount;", new BigDecimal("12.50"));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void bigNumbersAreComparedExactly(Mode mode) {
        variable("a", BigDecimal.class, new BigDecimal("100000000000000000001"));
        variable("b", BigDecimal.class, new BigDecimal("100000000000000000000"));

        check(mode, "a > b", true);
        check(mode, "a == b", false);
        check(mode, "a <= b", false);
        check(mode, "0.0 == -0.0", true);
        check(mode, "Double.NaN == Double.NaN", false);
        check(mode, "Double.NaN >= 1.0", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void bigLiteralsNeedNoImport(Mode mode) {
        assertThat((Object) MVEL.map().out(Object.class).expression("5B").compile(mode).eval(new HashMap<>())).isEqualTo(new BigDecimal("5"));
        assertThat((Object) MVEL.map().out(Object.class).expression("5I").compile(mode).eval(new HashMap<>())).isEqualTo(BigInteger.valueOf(5));
        check(mode, "100000000000000000001B", new BigDecimal("100000000000000000001"));
        check(mode, "12345678901I", new BigInteger("12345678901"));
        check(mode, "1_000", 1000);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void charactersCountAsNumbers(Mode mode) {
        variable("ch", char.class, 'a');

        check(mode, "ch + 1", 98);
        check(mode, "ch < 98", true);
        check(mode, "ch == 97", true);
        check(mode, "ch == \"a\"", true);
        check(mode, "ch == \"b\"", false);
        check(mode, "-ch", -97);
        check(mode, "ch + \"b\"", "ab");
        check(mode, "ch++; return ch;", 'b');
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void bitOperators(Mode mode) {
        variable("i", int.class, 5);
        variable("n", long.class, 2L);

        check(mode, "i << n", 20);
        check(mode, "i <<= 2; return i;", 20);
        check(mode, "i = 5; i >>= 1; return i;", 2);
        check(mode, "i = -5; i >>>= 28; return i;", 15);
        check(mode, "true & false", false);
        check(mode, "true | false", true);
        check(mode, "true ^ true", false);
        check(mode, "boolean q = true; q &= false; return q;", false);
        assertThatThrownBy(() -> eval(mode, "1.5 & 1")).isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void numbersInStrings(Mode mode) {
        variable("i", int.class, 5);
        variable("amount", BigDecimal.class, new BigDecimal("2.50"));

        check(mode, "i == \"5\"", true);
        check(mode, "\"5\" == i", true);
        check(mode, "i != \"5\"", false);
        check(mode, "amount == \"2.5\"", true);
        check(mode, "int x = \"5\"; return x;", 5);
        check(mode, "i += \"8\"; return i;", 13);
        check(mode, "i = \"8\"; return i;", 8);
        check(mode, "amount = \"8.5\"; return amount;", new BigDecimal("8.5"));
    }

    // --- declared types ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void declaredTypesConvert(Mode mode) {
        variable("i", int.class, 5);

        check(mode, "long x = 5; return x;", 5L);
        check(mode, "double x = i; return x;", 5.0);
        check(mode, "int x = 1; x += 1.7; return x;", 2);
        check(mode, "BigDecimal x = 5; return x;", new BigDecimal("5"));
        check(mode, "String x = 5; return x;", "5");
        check(mode, "(int) 2.7", 2);
        assertThat(eval(mode, "i + 1", Long.class)).isEqualTo(6L);
        assertThat(eval(mode, "i + 1", Double.class)).isEqualTo(6.0);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void collectionLiteralsTakeTheDeclaredType(Mode mode) {
        assertThat(eval(mode, "Set<Integer> x = [2, 1, 2]; return x;")).isInstanceOf(HashSet.class).isEqualTo(Set.of(1, 2));
        assertThat(eval(mode, "java.util.TreeSet<Integer> x = [2, 1]; return x;")).isInstanceOf(TreeSet.class);
        assertThat(eval(mode, "java.util.Deque<Integer> x = [2, 1]; return x;")).isInstanceOf(ArrayDeque.class);
        assertThat(eval(mode, "java.util.TreeMap<String, Integer> x = [\"b\" : 1, \"a\" : 2]; return x;"))
                .isInstanceOf(TreeMap.class).hasToString("{a=2, b=1}");
        assertThat(eval(mode, "java.util.HashMap<String, Integer> x = [\"b\" : 1]; return x;")).isEqualTo(Map.of("b", 1));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void listLiteralsWithOneElement(Mode mode) {
        variable("a", String[].class, new String[] {"x", "y"});

        check(mode, "[null].size()", 1);
        check(mode, "[a].size()", 1);
        check(mode, "int x = 0; for (int i : [4]) { x += i; } return x;", 4);
        check(mode, "int x = 0; for (int i : [1, 2]) { x += i; } return x;", 3);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void collectionLiteralsCanBeChanged(Mode mode) {
        check(mode, "var x = []; x.add(1); return x;", List.of(1));
        check(mode, "var x = [:]; x.put(1, 2); return x;", Map.of(1, 2));
        check(mode, "var x = [\"a\" : 1]; x.put(\"b\", 2); return x;", Map.of("a", 1, "b", 2));
        check(mode, "m = [\"a\" : 1]; m[\"b\"] = 2; return m;", Map.of("a", 1, "b", 2));
        check(mode, "q = [1]; q[0] = 2; return q;", List.of(2));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void mapLiteralsHoldNullAndKeepTheOrder(Mode mode) {
        check(mode, "[\"a\" : null].containsKey(\"a\")", true);
        check(mode, "[\"z\":1, \"a\":2, \"m\":3, \"b\":4, \"y\":5, \"c\":6, \"x\":7, \"d\":8, \"w\":9, \"e\":10, \"v\":11].toString()",
              "{z=1, a=2, m=3, b=4, y=5, c=6, x=7, d=8, w=9, e=10, v=11}");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void arrays(Mode mode) {
        check(mode, "char[] c = new char[2]; c[0] = 'x'; return c[0];", 'x');
        check(mode, "char[] c = {'a', 'b'}; return c[1];", 'b');
        check(mode, "Object c = new char[1]; return c instanceof char[];", true);
        check(mode, "Object c = \"a\"; return c instanceof String[];", false);
        check(mode, "(int[]) null", null);
        check(mode, "int[].class", int[].class);
    }

    // --- order operators ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void orderOfStringsAndDates(Mode mode) {
        variable("s", String.class, "b");
        variable("none", String.class, null);
        variable("from", java.time.LocalDate.class, java.time.LocalDate.of(2026, 1, 1));
        variable("to", java.time.LocalDate.class, java.time.LocalDate.of(2026, 2, 1));
        variable("o", Object.class, "a");

        check(mode, "s > \"a\"", true);
        check(mode, "s <= \"a\"", false);
        check(mode, "o < s", true);
        check(mode, "none < s", false);
        check(mode, "s >= none", false);
        check(mode, "from < to", true);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void orderWithNullIsFalse(Mode mode) {
        variable("amount", BigDecimal.class, null);
        variable("o", Object.class, null);

        check(mode, "amount > 1", false);
        check(mode, "amount < 1", false);
        check(mode, "o < 1", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void nullNumberEqualsOnlyNullAndHasNoOrder(Mode mode) {
        Map<Class<?>, Object> numbers = new HashMap<>(Map.of(
                Integer.class, 1, Long.class, 1L, Short.class, (short) 1, Byte.class, (byte) 1, Double.class, 1.0,
                Float.class, 1f, BigDecimal.class, BigDecimal.ONE, BigInteger.class, BigInteger.ONE));
        numbers.forEach((type, one) -> {
            variable("n", type, null);
            variable("m", type, one);
            for (String other : List.of("1", "m", "1B")) {
                check(mode, "n == " + other, false);
                check(mode, other + " == n", false);
                check(mode, "n != " + other, true);
                for (String op : List.of("<", ">", "<=", ">=")) {
                    check(mode, "n " + op + " " + other, false);
                    check(mode, other + " " + op + " n", false);
                }
            }
            check(mode, "n == n", true);
            check(mode, "!(n < 1)", true);
            check(mode, "n == null || n < 1", true);
            check(mode, "m == 1 && m <= 1 && !(m > 1)", true);
            assertThatThrownBy(() -> eval(mode, "n + 1")).isInstanceOf(RuntimeException.class);
        });
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void nullFromACall(Mode mode) {
        variable("ages", Map.class, "<String, Integer>", new HashMap<>(Map.of("Ann", 7)));

        check(mode, "ages.get(\"Bob\") < 18", false);
        check(mode, "ages.get(\"Bob\") == 18", false);
        check(mode, "ages.get(\"Bob\") != 18", true);
        check(mode, "ages.get(\"Ann\") < 18", true);
        check(mode, "Integer[] a = new Integer[1]; int k = 0; boolean isZero = a[k++] == 0; return k;", 1);
        check(mode, "Boolean b = null; return b == true;", false);
        check(mode, "Character c = null; return c == 'a';", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void differentTypesOfNumbersAreCompared(Mode mode) {
        variable("i", int.class, 1);
        variable("n", Integer.class, 1);
        variable("l", Long.class, 1L);
        variable("s", Short.class, (short) 1);
        variable("d", Double.class, 1.5);
        variable("o", Object.class, 1L);
        variable("amount", BigDecimal.class, new BigDecimal("1.0"));
        variable("big", BigInteger.class, BigInteger.ONE);

        check(mode, "i == d", false);
        check(mode, "i < d", true);
        check(mode, "d > n", true);
        check(mode, "l == s", true);
        check(mode, "n != l", false);
        check(mode, "o == i", true);
        check(mode, "amount == o", true);
        check(mode, "amount == big", true);
        check(mode, "big < d", true);
        check(mode, "i == \"abc\"", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void in(Mode mode) {
        variable("i", int.class, 5);
        variable("l", List.class, "<Integer>", List.of(5, 6));

        check(mode, "i in l", true);
        check(mode, "7 in l", false);
        check(mode, "i in [1, 5]", true);
        check(mode, "i in 1..10", true);
    }

    // --- statements ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void severalLabelsForOneCase(Mode mode) {
        variable("i", int.class, 5);

        check(mode, "switch (i) { case 4: case 5: i = 1; break; default: i = 0; } return i;", 1);
        variable("i", int.class, 5);
        check(mode, "switch (\"q\") { case \"x\": case \"y\": case \"q\": return 1; } return 0;", 1);
        check(mode, "switch (i) { case 1: return 1; case 5: return 2; default: return 3; }", 2);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void endlessLoops(Mode mode) {
        variable("i", int.class, 5);

        check(mode, "int x = 0; for (;;) { x++; if (x > 3) { break; } } return x;", 4);
        check(mode, "int x = 0; for (;;) { x++; if (x > 3) { return x; } }", 4);
        check(mode, "while (true) { i++; if (i > 8) return i; }", 9);
        check(mode, "i = 5; do { i++; if (i > 8) return i; } while (true);", 9);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void labels(Mode mode) {
        String loops = "int x = 0; outer: for (int a = 0; a < 3; a++) { for (int b = 0; b < 3; b++) { if (b == 1) %s outer; x++; } } return x;";
        check(mode, String.format(loops, "continue"), 3);
        check(mode, String.format(loops, "break"), 1);
        check(mode, "int x = 0; outer: while (true) { while (true) { x++; if (x == 4) break outer; } } return x;", 4);
        check(mode, "int x = 0; outer: for (int a : [1, 2, 3]) { switch (a) { case 2: break outer; default: x++; } } return x;", 1);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void throwAnything(Mode mode) {
        variable("i", int.class, 5);

        check(mode, "try { throw \"boom\"; } catch (RuntimeException e) { return e.getMessage(); }", "boom");
        assertThatThrownBy(() -> eval(mode, "throw i;")).hasMessageContaining("5");
        assertThatThrownBy(() -> eval(mode, "Object o = new IllegalStateException(\"q\"); throw o;")).hasMessageContaining("q");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void checkedExceptions(Mode mode) {
        check(mode, "Thread.sleep(1); return 1;", 1);
        check(mode, "try { new java.io.FileInputStream(\"/no/such/file\"); } catch (java.io.IOException e) { return \"caught\"; } return null;", "caught");
        assertThatThrownBy(() -> eval(mode, "throw new java.io.IOException(\"q\");")).hasMessageContaining("q");
        assertThatThrownBy(() -> eval(mode, "new java.io.FileInputStream(\"/no/such/file\")")).hasMessageContaining(new java.io.File("/no/such/file").getPath());
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void otherStatements(Mode mode) {
        variable("i", int.class, 5);

        check(mode, "synchronized (\"lock\") { i = 2; } return i;", 2);
        check(mode, "if (i == 2) return; return 1;", null);
        check(mode, "; return 1;", 1);
        assertThatThrownBy(() -> eval(mode, "assert i == 6 : \"bad\"; return 1;")).isInstanceOf(AssertionError.class).hasMessage("bad");
    }

    // --- variables ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void scriptVariablesStayInTheScript(Mode mode) {
        variable("i", int.class, 5);

        check(mode, "int x = 1; y = 2; i = 6; return x + y + i;", 9);
        assertThat(values).containsOnlyKeys("i").containsEntry("i", 6);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void unchangedVariablesAreNotWritten(Mode mode) {
        var evaluator = MVEL.<Object>map(Declaration.of("i", int.class)).out(Object.class)
                            .block("int x = i + 1; return x;").compile(mode);
        assertThat((Object) evaluator.eval(Map.of("i", 5))).isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdas(Mode mode) {
        variable("i", int.class, 5);
        variable("l", List.class, "<Integer>", new ArrayList<>(List.of(3, 1, 2)));
        variable("p", Person.class, new Person());

        check(mode, "java.util.function.Function<Integer, Integer> g = x -> x + 1; return g.apply(1);", 2);
        check(mode, "java.util.function.Supplier<Integer> g = () -> i; return g.get();", 5);
        check(mode, "Runnable r = () -> p.setAge(8); r.run(); return p.age;", 8);
        check(mode, "java.util.Comparator<Integer> c = (a, b) -> b - a; l.sort(c); return l;", List.of(3, 2, 1));
        check(mode, "l.stream().map(x -> { if (x > 2) return 0; return x; }).toList()", List.of(0, 2, 1));
    }

    // --- calls ---

    /** The branches of a conditional may have different types, and a box or a type variable next to a primitive. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void conditionalWithBranchesOfDifferentTypes(Mode mode) {
        variable("onHand", int.class, 5);
        variable("picked", List.class, "<Integer>", List.of(1000, 2000));
        variable("none", List.class, "<Integer>", List.of());

        check(mode, "Object o = onHand > 0 ? 1 : \"sold out\"; return o;", 1);
        check(mode, "Object o = onHand > 9 ? 1 : \"sold out\"; return o;", "sold out");
        check(mode, "return onHand > 9 ? 1 : \"sold out\";", "sold out");
        check(mode, "int most = picked.isEmpty() ? 0 : java.util.Collections.max(picked); return most;", 2000);
        check(mode, "int most = none.isEmpty() ? 0 : java.util.Collections.max(none); return most;", 0);
        check(mode, "int first = picked.isEmpty() ? 0 : picked.get(0); return first + 1;", 1001);
        check(mode, "Integer first = none.isEmpty() ? null : none.get(0); return first;", null);
        check(mode, "Object o = onHand > 0 ? (onHand > 3 ? 'm' : 2.5) : \"none\"; return o;", 109.0);
        check(mode, "Object o = onHand > 0 ? onHand : 2.5; return o;", 5.0);
        check(mode, "Object o = onHand > 0 ? 7 : 2L; return o;", 7L);
        check(mode, "var half = 0.5; Object o = onHand > 0 ? 7 : half; return o;", 7.0);
        check(mode, "Object o = onHand > 0 ? (int) 7.9 : onHand * 1.5; return o;", 7.0);
        check(mode, "Object o = onHand > 0 ? 'm' : 0; return o;", 'm');
        check(mode, "Object o = onHand > 0 ? 'm' : onHand; return o;", 109);
        check(mode, "Object o = onHand > 0 ? -onHand : 0.5; return o;", -5.0);
        check(mode, "var o = onHand > 0 ? \"in stock\" : 0; return o;", "in stock");
        check(mode, "String s = \"\" + (onHand > 0 ? 1 : \"x\"); return s;", "1");
    }

    /** What is assigned to a variable of the script's input goes on to be used in the same expression. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void changeOfAnInputInAnExpression(Mode mode) {
        variable("onHand", int.class, 5);
        check(mode, "int[] counts = {++onHand, 1}; return counts[0];", 6);
        variable("onHand", int.class, 5);
        check(mode, "int[] counts = {onHand = 7, 1}; return counts[0] + onHand;", 14);
        variable("onHand", int.class, 5);
        check(mode, "long[] counts = {--onHand}; return counts[0];", 4L);
        variable("onHand", int.class, 5);
        check(mode, "int total = 2; total *= ++onHand; return total;", 12);
        variable("onHand", int.class, 5);
        check(mode, "int[] totals = {2}; totals[0] += (onHand -= 3); return totals[0];", 4);
        variable("onHand", int.class, 5);
        check(mode, "int total = 2; total -= onHand > 3 ? onHand++ : (onHand = 1); return total * 100 + onHand;", -294);
    }

    /** The type of the branch that is not taken is known from the declaration of what it calls or reads. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void conditionalWithACallInABranch(Mode mode) {
        variable("onHand", int.class, 5);
        variable("p", Person.class, new Person());
        variable("weight", Long.class, 9L);
        variable("rates", double[].class, new double[] {0.5});
        variable("log", List.class, "<Integer>", List.of(3));

        check(mode, "Object o = onHand > 0 ? 1 : weight.doubleValue(); return o;", 1.0);
        check(mode, "Object o = onHand > 0 ? 1 : Math.sqrt(onHand); return o;", 1.0);
        check(mode, "Object o = onHand > 0 ? 1 : Math.max(2L, 3L); return o;", 1L);
        check(mode, "Object o = onHand > 0 ? 1 : Math.max(2, 3); return o;", 1);
        check(mode, "Object o = onHand > 0 ? 1.5 : \"two\".length(); return o;", 1.5);
        check(mode, "Object o = onHand > 0 ? 'm' : log.size(); return o;", 109);
        check(mode, "Object o = onHand > 0 ? p.age : 2.5; return o;", (double) new Person().age);
        check(mode, "Object o = onHand > 0 ? 1 : rates[0]; return o;", 1.0);
        check(mode, "Object o = onHand > 0 ? 1 : java.lang.Math.sqrt(4); return o;", 1.0);
        check(mode, "Object o = onHand > 0 ? 1 : p.getClass().getName(); return o;", 1);
    }

    /** Like a conditional, but only where the value is not assigned, returned or passed to something. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void switchWithValuesOfDifferentTypes(Mode mode) {
        variable("onHand", int.class, 5);

        check(mode, "var price = switch (onHand) { case 5 -> 1; default -> 2.5; }; return price;", 1.0);
        check(mode, "var price = switch (onHand) { case 5 -> { int p = 4; yield p; } default -> 2.5; }; return price;", 4.0);
        check(mode, "var price = switch (onHand) { case 5 -> 4; default -> { var tax = 0.5; yield tax + 1; } }; return price;", 4.0);
        check(mode, "var price = switch (onHand) { case 5: yield 1; default: yield 2L; }; return price;", 1L);
        check(mode, "var grade = switch (onHand) { case 5 -> 'm'; default -> 0; }; return grade;", 'm');
        check(mode, "return switch (onHand) { case 5 -> 1; default -> 2.5; } / 2;", 0.5);
        check(mode, "Object price = (switch (onHand) { case 5 -> 1; default -> 2.5; }) + 1; return price;", 2.0);
        check(mode, "Object price = switch (onHand) { case 5 -> 1; default -> 2.5; }; return price;", 1);
        check(mode, "double price = switch (onHand) { case 5 -> 1; default -> 2.5; }; return price;", 1.0);
        check(mode, "return switch (onHand) { case 5 -> 1; default -> 2.5; };", 1);
        check(mode, "var stock = switch (onHand) { case 5 -> 1; default -> \"none\"; }; return stock;", 1);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdaThatDoesNothing(Mode mode) {
        variable("log", List.class, "<String>", new ArrayList<>());

        check(mode, "Runnable r = () -> { }; r.run(); return 1;", 1);
        check(mode, "Runnable r = () -> {}; r.run(); return 1;", 1);
        check(mode, "java.util.function.Consumer<String> c = s -> { }; c.accept(\"a\"); return 1;", 1);
        check(mode, "java.util.function.BiConsumer<String, String> c = (s, t) -> { }; c.accept(\"a\", \"b\"); return 1;", 1);
        check(mode, "java.util.List.of(1, 2).forEach(n -> { }); return 1;", 1);
        check(mode, "Runnable r = () -> { }; r = () -> { log.add(\"ran\"); }; r.run(); return log.size();", 1);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdaWithACast(Mode mode) {
        variable("price", int.class, 42);

        check(mode, "return ((java.util.function.Supplier<Integer>) () -> 42).get();", 42);
        check(mode, "return ((java.util.function.Supplier<Integer>) () -> price + 1).get();", 43);
        check(mode, "return ((java.util.function.Function<Integer, Integer>) x -> x * 2).apply(21);", 42);
        check(mode, "return ((java.util.function.BiFunction<Integer, Integer, Integer>) (a, b) -> a - b).apply(5, 3);", 2);
        check(mode, "return ((java.util.function.Function<String, Integer>) String::length).apply(\"four\");", 4);
        check(mode, "Object o = (Runnable) () -> { }; return o instanceof Runnable;", true);
        check(mode, "var f = (java.util.function.Function<String, String>) s -> s + \"!\"; return f.apply(\"a\");", "a!");
        check(mode, "return ((java.util.function.Supplier<String>) () -> { return \"b\"; }).get();", "b");
    }

    /** <code>(Integer) o + 1</code> is a cast, and <code>(a) o (b)</code> may be an operator with the name o. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void castBeforeAnOperator(Mode mode) {
        variable("o", Object.class, 41);
        variable("s", Object.class, "ab");
        variable("rows", List.class, "<Object>", List.of(10, 20));
        variable("n", int.class, 7);
        variable("m", int.class, 2);

        check(mode, "return (Integer) o + 1;", 42);
        check(mode, "return (Integer) o - 1;", 40);
        check(mode, "return (Integer) o * 2;", 82);
        check(mode, "return (Integer) o > 40;", true);
        check(mode, "return (Integer) o == 41;", true);
        check(mode, "return 1 + (Integer) o + 1;", 43);
        check(mode, "return (String) s + 1;", "ab1");
        check(mode, "return (java.lang.Integer) o + 1;", 42);
        check(mode, "return (Integer) rows[1] + 1;", 21);
        check(mode, "return (Integer) rows.get(1) - 1;", 19);
        check(mode, "return -(Integer) o + 1;", -40);
        check(mode, "return (Integer) (o) + 1;", 42);
        check(mode, "return (int) n + 1;", 8);
        check(mode, "return (double) n / m;", 3.5);
        check(mode, "int i = (Integer) o + 1; return i;", 42);
        check(mode, "return (n) + 1;", 8);
        check(mode, "return (n) - 1;", 6);
        check(mode, "return (n) - (m);", 5);
        check(mode, "return (n) * -m;", -14);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdaThatReturnsALambda(Mode mode) {
        String function = "java.util.function.Function";
        check(mode, function + "<Integer, " + function + "<Integer, Integer>> f = x -> y -> x * y; return f.apply(4).apply(5);", 20);
        check(mode, function + "<Integer, " + function + "<Integer, Integer>> f = x -> { return y -> x - y; }; return f.apply(4).apply(5);", -1);
        check(mode, function + "<Integer, java.util.function.Supplier<Integer>> f = x -> () -> x + 1; return f.apply(4).get();", 5);
        check(mode, function + "<Integer, " + function + "<Integer, " + function + "<Integer, Integer>>> f = a -> b -> c -> a * b + c;"
                    + " return f.apply(2).apply(3).apply(4);", 10);
        check(mode, function + "<String, " + function + "<String, String>> greet = a -> b -> a + \" \" + b;"
                    + " var hello = greet.apply(\"Hello\"); return hello.apply(\"Ann\") + hello.apply(\"Bob\");", "Hello AnnHello Bob");
        check(mode, "java.util.function.Supplier<Runnable> s = () -> () -> { }; s.get().run(); return 1;", 1);
    }

    /** What a lambda takes or returns is a functional interface too if the declared type says so. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdaThatTakesOrReturnsAFunction(Mode mode) {
        String function = "java.util.function.Function";
        String supplier = "java.util.function.Supplier";
        check(mode, function + "<" + function + "<Integer, Integer>, Integer> f = g -> g.apply(3); return f.apply(x -> x * 2);", 6);
        check(mode, function + "<Integer, " + function + "<Integer, Integer>> f = null; f = x -> y -> x * y; return f.apply(4).apply(5);", 20);
        check(mode, "java.util.function.UnaryOperator<" + supplier + "<String>> twice = s -> () -> s.get() + s.get();"
                    + " return twice.apply(() -> \"ho\").get();", "hoho");
        check(mode, "return ((" + function + "<Integer, " + function + "<Integer, Integer>>) x -> y -> x * y).apply(4).apply(5);", 20);
        check(mode, supplier + "<" + supplier + "<String>> s = () -> \"box\"::toUpperCase; return s.get().get();", "BOX");
        check(mode, supplier + "<" + supplier + "<String>> s = new " + supplier + "<" + supplier + "<String>>() {"
                    + " public " + supplier + "<String> get() { return () -> \"inner\"; } }; return s.get().get();", "inner");
        check(mode, "class Adder { " + function + "<Integer, " + function + "<Integer, Integer>> plus() { return x -> y -> x + y; } }"
                    + " return new Adder().plus().apply(1).apply(2);", 3);
        check(mode, "class Adder { " + function + "<Integer, " + function + "<Integer, Integer>> plus = x -> y -> x + y; }"
                    + " return new Adder().plus.apply(1).apply(2);", 3);
        check(mode, "class Caller { int call(" + function + "<Integer, " + function + "<Integer, Integer>> f) { return f.apply(1).apply(2); } }"
                    + " return new Caller().call(x -> y -> x - y);", -1);
        check(mode, function + "<Integer, ? extends " + function + "<Integer, Integer>> f = x -> y -> x + y; return f.apply(1).apply(2);", 3);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void variableArguments(Mode mode) {
        variable("p", Person.class, new Person());

        check(mode, "p.join(\"a\", \"b\", \"c\")", "a+b+c");
        check(mode, "p.join()", "");
        check(mode, "new Person(\"a\", \"b\", \"c\").name", "abc");
        check(mode, "String.format(\"%s-%s\", 1, 2)", "1-2");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void propertyOfAHiddenClass(Mode mode) {
        variable("l", List.class, "<Integer>", List.of());
        variable("a", List.class, "<Integer>", Arrays.asList(1, 2));

        check(mode, "l.empty", true);
        check(mode, "a.empty", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void classFilterAppliesToValues(Mode mode) {
        ClassFilter noFiles = ClassFilter.blocklist(java.io.File.class);
        Map<String, Object> vars = new HashMap<>(Map.of("f", new java.io.File("x")));
        for (String script : List.of("f.delete()", "f.name", "f.getName()")) {
            assertThatThrownBy(() -> MVEL.<Object>map(Declaration.of("f", java.io.File.class)).out(Object.class)
                                         .expression(script).classFilter(noFiles).compile(mode).eval(vars))
                    .as("%s: %s", mode, script).isInstanceOf(ClassFilterException.class);
        }
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void classFilterAllowsLiteralsAndOperators(Mode mode) {
        ClassFilter strings = ClassFilter.allowlist(String.class);
        for (String script : List.of("\"a\" < \"b\"", "\"a\" + \"b\"", "[1, 2]", "[\"a\" : 1]", "[]")) {
            assertThat((Object) MVEL.map().out(Object.class).expression(script).classFilter(strings).compile(mode)
                                    .eval(new HashMap<>())).as("%s: %s", mode, script).isNotNull();
        }
    }
}
