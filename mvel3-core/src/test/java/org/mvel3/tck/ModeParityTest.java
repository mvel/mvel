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
/**
 * Scripts that once worked, or gave the same answer, in only one of the two modes — verified with
 * shipping and logistics scenarios: parcels, weights, carrier rates, and warehouse inventory.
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
        variable("shipmentCost", BigDecimal.class, new BigDecimal("100000000000000000001"));
        variable("budgetLimit", BigDecimal.class, new BigDecimal("100000000000000000000"));

        check(mode, "shipmentCost > budgetLimit", true);
        check(mode, "shipmentCost == budgetLimit", false);
        check(mode, "shipmentCost <= budgetLimit", false);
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
        variable("gradeCode", char.class, 'a');

        check(mode, "gradeCode + 1", 98);
        check(mode, "gradeCode < 98", true);
        check(mode, "gradeCode == 97", true);
        check(mode, "gradeCode == \"a\"", true);
        check(mode, "gradeCode == \"b\"", false);
        check(mode, "-gradeCode", -97);
        check(mode, "gradeCode + \"b\"", "ab");
        check(mode, "gradeCode++; return gradeCode;", 'b');
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void bitOperators(Mode mode) {
        variable("flags", int.class, 5);
        variable("shift", long.class, 2L);

        check(mode, "flags << shift", 20);
        check(mode, "flags <<= 2; return flags;", 20);
        check(mode, "flags = 5; flags >>= 1; return flags;", 2);
        check(mode, "flags = -5; flags >>>= 28; return flags;", 15);
        check(mode, "true & false", false);
        check(mode, "true | false", true);
        check(mode, "true ^ true", false);
        check(mode, "boolean q = true; q &= false; return q;", false);
        assertThatThrownBy(() -> eval(mode, "1.5 & 1")).isInstanceOf(RuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void numbersInStrings(Mode mode) {
        variable("parcels", int.class, 5);
        variable("amount", BigDecimal.class, new BigDecimal("2.50"));

        check(mode, "parcels == \"5\"", true);
        check(mode, "\"5\" == parcels", true);
        check(mode, "parcels != \"5\"", false);
        check(mode, "amount == \"2.5\"", true);
        check(mode, "int units = \"5\"; return units;", 5);
        check(mode, "parcels += \"8\"; return parcels;", 13);
        check(mode, "parcels = \"8\"; return parcels;", 8);
        check(mode, "amount = \"8.5\"; return amount;", new BigDecimal("8.5"));
    }

    // --- declared types ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void declaredTypesConvert(Mode mode) {
        variable("parcels", int.class, 5);

        check(mode, "long weight = 5; return weight;", 5L);
        check(mode, "double weight = parcels; return weight;", 5.0);
        check(mode, "int weight = 1; weight += 1.7; return weight;", 2);
        check(mode, "BigDecimal weight = 5; return weight;", new BigDecimal("5"));
        check(mode, "String label = 5; return label;", "5");
        check(mode, "(int) 2.7", 2);
        assertThat(eval(mode, "parcels + 1", Long.class)).isEqualTo(6L);
        assertThat(eval(mode, "parcels + 1", Double.class)).isEqualTo(6.0);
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
        variable("labels", String[].class, new String[] {"x", "y"});

        check(mode, "[null].size()", 1);
        check(mode, "[labels].size()", 1);
        check(mode, "int total = 0; for (int weight : [4]) { total += weight; } return total;", 4);
        check(mode, "int total = 0; for (int weight : [1, 2]) { total += weight; } return total;", 3);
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
        variable("carrier", String.class, "b");
        variable("unassigned", String.class, null);
        variable("shipDate", java.time.LocalDate.class, java.time.LocalDate.of(2026, 1, 1));
        variable("deliveryDate", java.time.LocalDate.class, java.time.LocalDate.of(2026, 2, 1));
        variable("origin", Object.class, "a");

        check(mode, "carrier > \"a\"", true);
        check(mode, "carrier <= \"a\"", false);
        check(mode, "origin < carrier", true);
        check(mode, "unassigned < carrier", false);
        check(mode, "carrier >= unassigned", false);
        check(mode, "shipDate < deliveryDate", true);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void orderWithNullIsFalse(Mode mode) {
        variable("amount", BigDecimal.class, null);
        variable("payload", Object.class, null);

        check(mode, "amount > 1", false);
        check(mode, "amount < 1", false);
        check(mode, "payload < 1", false);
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
        variable("parcels", int.class, 1);
        variable("boxCount", Integer.class, 1);
        variable("trackingId", Long.class, 1L);
        variable("priority", Short.class, (short) 1);
        variable("weight", Double.class, 1.5);
        variable("payload", Object.class, 1L);
        variable("amount", BigDecimal.class, new BigDecimal("1.0"));
        variable("bulkQty", BigInteger.class, BigInteger.ONE);

        check(mode, "parcels == weight", false);
        check(mode, "parcels < weight", true);
        check(mode, "weight > boxCount", true);
        check(mode, "trackingId == priority", true);
        check(mode, "boxCount != trackingId", false);
        check(mode, "payload == parcels", true);
        check(mode, "amount == payload", true);
        check(mode, "amount == bulkQty", true);
        check(mode, "bulkQty < weight", true);
        check(mode, "parcels == \"abc\"", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void in(Mode mode) {
        variable("zone", int.class, 5);
        variable("activeZones", List.class, "<Integer>", List.of(5, 6));

        check(mode, "zone in activeZones", true);
        check(mode, "7 in activeZones", false);
        check(mode, "zone in [1, 5]", true);
        check(mode, "zone in 1..10", true);
    }

    // --- statements ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void severalLabelsForOneCase(Mode mode) {
        variable("parcels", int.class, 5);

        check(mode, "switch (parcels) { case 4: case 5: parcels = 1; break; default: parcels = 0; } return parcels;", 1);
        variable("parcels", int.class, 5);
        check(mode, "switch (\"q\") { case \"x\": case \"y\": case \"q\": return 1; } return 0;", 1);
        check(mode, "switch (parcels) { case 1: return 1; case 5: return 2; default: return 3; }", 2);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void endlessLoops(Mode mode) {
        variable("retries", int.class, 5);

        check(mode, "int attempts = 0; for (;;) { attempts++; if (attempts > 3) { break; } } return attempts;", 4);
        check(mode, "int attempts = 0; for (;;) { attempts++; if (attempts > 3) { return attempts; } }", 4);
        check(mode, "while (true) { retries++; if (retries > 8) return retries; }", 9);
        check(mode, "retries = 5; do { retries++; if (retries > 8) return retries; } while (true);", 9);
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
        variable("errorCode", int.class, 5);

        check(mode, "try { throw \"boom\"; } catch (RuntimeException e) { return e.getMessage(); }", "boom");
        assertThatThrownBy(() -> eval(mode, "throw errorCode;")).hasMessageContaining("5");
        assertThatThrownBy(() -> eval(mode, "Object fault = new IllegalStateException(\"q\"); throw fault;")).hasMessageContaining("q");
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
        variable("parcels", int.class, 5);

        check(mode, "synchronized (\"lock\") { parcels = 2; } return parcels;", 2);
        check(mode, "if (parcels == 2) return; return 1;", null);
        check(mode, "; return 1;", 1);
        assertThatThrownBy(() -> eval(mode, "assert parcels == 6 : \"bad\"; return 1;")).isInstanceOf(AssertionError.class).hasMessage("bad");
    }

    // --- variables ---

    @ParameterizedTest
    @EnumSource(Mode.class)
    void scriptVariablesStayInTheScript(Mode mode) {
        variable("parcels", int.class, 5);

        check(mode, "int local = 1; temp = 2; parcels = 6; return local + temp + parcels;", 9);
        assertThat(values).containsOnlyKeys("parcels").containsEntry("parcels", 6);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void unchangedVariablesAreNotWritten(Mode mode) {
        var evaluator = MVEL.<Object>map(Declaration.of("parcels", int.class)).out(Object.class)
                            .block("int next = parcels + 1; return next;").compile(mode);
        assertThat((Object) evaluator.eval(Map.of("parcels", 5))).isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdas(Mode mode) {
        variable("parcels", int.class, 5);
        variable("weights", List.class, "<Integer>", new ArrayList<>(List.of(3, 1, 2)));
        variable("sender", Person.class, new Person());

        check(mode, "java.util.function.Function<Integer, Integer> addSurcharge = w -> w + 1; return addSurcharge.apply(1);", 2);
        check(mode, "java.util.function.Supplier<Integer> getParcels = () -> parcels; return getParcels.get();", 5);
        check(mode, "Runnable updateAge = () -> sender.setAge(8); updateAge.run(); return sender.age;", 8);
        check(mode, "java.util.Comparator<Integer> heaviestFirst = (w1, w2) -> w2 - w1; weights.sort(heaviestFirst); return weights;", List.of(3, 2, 1));
        check(mode, "weights.stream().map(w -> { if (w > 2) return 0; return w; }).toList()", List.of(0, 2, 1));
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
        check(mode, "java.util.function.Consumer<String> handler = label -> { }; handler.accept(\"a\"); return 1;", 1);
        check(mode, "java.util.function.BiConsumer<String, String> handler = (from, to) -> { }; handler.accept(\"a\", \"b\"); return 1;", 1);
        check(mode, "java.util.List.of(1, 2).forEach(item -> { }); return 1;", 1);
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
        variable("payload", Object.class, 41);
        variable("label", Object.class, "ab");
        variable("manifest", List.class, "<Object>", List.of(10, 20));
        variable("weight", int.class, 7);
        variable("divisor", int.class, 2);

        check(mode, "return (Integer) payload + 1;", 42);
        check(mode, "return (Integer) payload - 1;", 40);
        check(mode, "return (Integer) payload * 2;", 82);
        check(mode, "return (Integer) payload > 40;", true);
        check(mode, "return (Integer) payload == 41;", true);
        check(mode, "return 1 + (Integer) payload + 1;", 43);
        check(mode, "return (String) label + 1;", "ab1");
        check(mode, "return (java.lang.Integer) payload + 1;", 42);
        check(mode, "return (Integer) manifest[1] + 1;", 21);
        check(mode, "return (Integer) manifest.get(1) - 1;", 19);
        check(mode, "return -(Integer) payload + 1;", -40);
        check(mode, "return (Integer) (payload) + 1;", 42);
        check(mode, "return (int) weight + 1;", 8);
        check(mode, "return (double) weight / divisor;", 3.5);
        check(mode, "int result = (Integer) payload + 1; return result;", 42);
        check(mode, "return (weight) + 1;", 8);
        check(mode, "return (weight) - 1;", 6);
        check(mode, "return (weight) - (divisor);", 5);
        check(mode, "return (weight) * -divisor;", -14);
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
        variable("emptyManifest", List.class, "<Integer>", List.of());
        variable("loadedManifest", List.class, "<Integer>", Arrays.asList(1, 2));

        check(mode, "emptyManifest.empty", true);
        check(mode, "loadedManifest.empty", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void classFilterAppliesToValues(Mode mode) {
        ClassFilter noFiles = ClassFilter.blocklist(java.io.File.class);
        Map<String, Object> vars = new HashMap<>(Map.of("manifest", new java.io.File("x")));
        for (String script : List.of("manifest.delete()", "manifest.name", "manifest.getName()")) {
            assertThatThrownBy(() -> MVEL.<Object>map(Declaration.of("manifest", java.io.File.class)).out(Object.class)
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
