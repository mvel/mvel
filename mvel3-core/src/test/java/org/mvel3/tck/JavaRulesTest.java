package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What a script may do beyond Java, and what it may not do, as in Java. Both modes agree on both.
 */
public class JavaRulesTest {

    public static class Person {
        public  String name = "Ann";
        private int    age  = 5;

        public int getAge() {return age;}

        public void setAge(int age) {this.age = age;}
    }

    private static Object eval(Mode mode, String script) {
        Map<String, Object> values = new HashMap<>();
        values.put("i", 5);
        values.put("s", "abc");
        values.put("o", "obj");
        values.put("l", new ArrayList<>(List.of(3, 1, 2)));
        values.put("p", new Person());
        var target = MVEL.<Object>map(Declaration.of("i", int.class), Declaration.of("s", String.class), Declaration.of("o", Object.class),
                                      Declaration.of("l", Type.type(List.class, "<Integer>")),
                                      Declaration.of("p", Person.class)).out(Object.class);
        var content = script.endsWith(";") || script.endsWith("}") ? target.block(script) : target.expression(script);
        return content.imports(Set.of("java.util.*", "java.util.function.*", "java.util.stream.*", "java.math.BigDecimal"))
                      .compile(mode).eval(values);
    }

    private static void check(Mode mode, String script, Object expected) {
        assertThat(eval(mode, script)).as("%s: %s", mode, script).isEqualTo(expected);
    }

    private static void refused(Mode mode, String script, String... messages) {
        assertThatThrownBy(() -> eval(mode, script)).as("%s: %s", mode, script)
                .satisfies(e -> assertThat(messages).anySatisfy(message -> assertThat(allMessages(e)).contains(message)));
    }

    private static String allMessages(Throwable e) {
        return e == null ? "" : e.getMessage() + "\n" + allMessages(e.getCause());
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void conversionsThatLoseNothing(Mode mode) {
        check(mode, "Long x = 5; return x;", 5L);
        check(mode, "Integer x = 5L; return x;", 5);
        check(mode, "Integer x = 'a'; return x;", 97);
        check(mode, "float f = 1.5; return f;", 1.5f);
        check(mode, "byte b = i; return b;", (byte) 5);
        check(mode, "short h = 1; h = h + 1; return h;", (short) 2);
        check(mode, "double d = 1; return d;", 1.0);
        check(mode, "Long x = l.get(0); return x;", 3L);
        check(mode, "BigDecimal x = 5; return x;", new BigDecimal("5"));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void conversionsThatLoseSomething(Mode mode) {
        refused(mode, "int x = 1.5; return x;", "1.5", "incompatible", "cannot hold", "lossy", "conversion");
        refused(mode, "byte b = 100 + 100; return b;", "cannot hold it", "conversion");
        refused(mode, "int x = 5; x = 1.5; return x;", "1.5", "incompatible", "cannot hold", "lossy", "conversion");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void compoundAssignmentsKeepTheType(Mode mode) {
        check(mode, "int x = 5; x += 1.5; return x;", 6);
        check(mode, "Integer x = 5; x += 1.5; return x;", 6);
        check(mode, "var b = 5I; b += 1.5; return b;", BigInteger.valueOf(6));
        check(mode, "long x = 5; x *= 1.5; return x;", 7L);
        check(mode, "char c = 'a'; c += 1; return c;", 'b');
        check(mode, "int x = 1; x += \"2\"; return x;", 3);
        check(mode, "char c = 0; c += \"b\"; return c;", 'b');
        refused(mode, "Short x = 1; x += \"2\"; return x;", "Short");
        check(mode, "double d = 1; d += 2; return d;", 3.0);
        check(mode, "long x = 6; return x & 3;", 2L);
    }

    /** A variable that nothing declares is declared by its first value. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void assignmentsInsideExpressions(Mode mode) {
        check(mode, "int q = z = 5; return q + z;", 10);
        check(mode, "z = y = 5; return z + y;", 10);
        check(mode, "if ((z = i) > 3) { return z; } return 0;", 5);
        check(mode, "while ((z = l.size()) < 5) { l.add(z); } return z;", 5);
        check(mode, "for (int x = 0; (z = x) < 3; x++) { l.add(z); } return z;", 3);
        check(mode, "for (int x = 0; x < 3; x = x + 2) { z = x; } return i;", 5);
        check(mode, "if (i > 3) l.add(z = 5); return l;", List.of(3, 1, 2, 5));
        check(mode, "if (i > 3) z = 5; return 1;", 1);
        check(mode, "switch (i) { case 5 -> l.add(z = 9); default -> { } } return l;", List.of(3, 1, 2, 9));
        check(mode, "return l.stream().map(x -> z = x).toList();", List.of(3, 1, 2));
        refused(mode, "if (i > 9 && (z = 5) > 3) { return 1; } return z;", "might not have been initialized", "variable without a value");
        refused(mode, "return l.stream().map(x -> x + (z = x)).toList();", "Variable z is not declared");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void lambdasThatChangeVariables(Mode mode) {
        check(mode, "int k = 0; l.forEach(x -> k += x); return k;", 6);
        check(mode, "int k = 0; l.forEach(x -> { k++; }); return k;", 3);
        check(mode, "int k = 5; Supplier<Integer> f = () -> k; k = 6; return f.get();", 6);
        check(mode, "i = i + 1; l.forEach(x -> { i += x; }); return i;", 12);
        check(mode, "int k = 0; Runnable r = () -> { Runnable t = () -> { k++; }; t.run(); k++; }; r.run(); return k;", 2);
        check(mode, "String q = null; Runnable r = () -> { q = \"x\"; }; r.run(); return q.length();", 1);
        check(mode, "boolean c = false; l.forEach(x -> { c = true; }); if (c) { return 1; } return 2;", 1);
        check(mode, "BigDecimal k = 0B; l.forEach(x -> { k += x; }); return k;", new BigDecimal("6"));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void orderOfComparables(Mode mode) {
        check(mode, "java.time.LocalDate.of(2026, 1, 1) < java.time.LocalDate.of(2026, 1, 2)", true);
        check(mode, "java.time.Duration.ofSeconds(5) >= java.time.Duration.ofSeconds(6)", false);
        check(mode, "new Date(5) <= new Date(5)", true);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void listLiteralsUsedDirectly(Mode mode) {
        check(mode, "[1, 2, 3].map(x -> x + 1).toList()", List.of(2, 3, 4));
        check(mode, "[1, 2].stream().filter(x -> x > 1).count()", 1L);
        check(mode, "[\"a\", \"bc\"].get(1).length()", 2);
        check(mode, "[\"a\", \"bc\"][1].length()", 2);
        check(mode, "[\"a\", \"b\"].stream().map(x -> x.toUpperCase()).toList()", List.of("A", "B"));
        check(mode, "[\"a\", \"b\"].add(5)", true);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void valueOfTheLastStatement(Mode mode) {
        check(mode, "if (i > 3) { \"big\"; } else { \"small\"; }", "big");
        check(mode, "if (i > 3) { i + 1; } else { i - 1; }", 6);
        check(mode, "while (i > 3) { i--; }", 4);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void overloadsGoByTheDeclaredType(Mode mode) {
        check(mode, "class P { int f(Object x) { return 1; } int f(String x) { return 2; } } return new P().f(o);", 1);
        check(mode, "class P { int f(Object x) { return 1; } int f(String x) { return 2; } } return new P().f((String) o);", 2);
        check(mode, "class P { int f(Object x) { return 1; } int f(String x) { return 2; } } String q = null; return new P().f(q);", 2);
        check(mode, "class P { int f(Object x) { return 1; } int f(String x) { return 2; } } return new P().f(null);", 2);
        check(mode, "class P { int f(long x) { return 1; } int f(Integer x) { return 2; } } int q = 3; return new P().f(q);", 1);
        check(mode, "class P { int f(String... x) { return x.length; } } return new P().f((String) null);", 1);
        check(mode, "List<Integer> q = [5, 6, 7]; int w = 1; q.remove(w); return q;", List.of(5, 7));
        check(mode, "List<Integer> q = [5, 6, 7]; Integer w = 6; q.remove(w); return q;", List.of(5, 7));
        check(mode, "List<Integer> q = [5, 6, 7]; var w = q.get(1); q.remove(w); return q;", List.of(5, 7));
        check(mode, "List<Integer> q = [5, 6, 7]; q.remove(q[1]); return q;", List.of(5, 7));
        check(mode, "List<Integer> q = [5, 6, 7]; q.remove(q.size() - 2); return q;", List.of(5, 7));
        check(mode, "List<Integer> q = [5, 6, 7]; for (Integer x : [6]) { q.remove(x); } return q;", List.of(5, 7));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void instanceOf(Mode mode) {
        check(mode, "s instanceof Integer", false);
        check(mode, "Integer k = 1; return k instanceof Integer q ? q + 1 : 0;", 2);
        check(mode, "Integer k = 1; return k instanceof Number q ? q.intValue() + 1 : 0;", 2);
        check(mode, "record R(int x) { } R r = new R(3); if (r instanceof R q) { return q.x(); } return 0;", 3);
        check(mode, "l instanceof ArrayList && l.size() > 0", true);
        refused(mode, "o instanceof List<Integer>", "List<Integer>", "type arguments");
    }

    /** What the object has goes before a variable of the same name. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void withBlocksSetTheProperty(Mode mode) {
        check(mode, "String name = \"q\"; with (p) { name = \"z\"; } return p.name + name;", "zq");
        check(mode, "int k = 1; with (p) { k = k + 5; age = k; } return p.age + k;", 12);
        check(mode, "with (p) { age += 5; } return p.age;", 10);
        check(mode, "p{ age = age + 5 }; return p.age;", 10);
        check(mode, "String name = \"q\"; p{ name = \"z\" }; return p.name + name;", "zq");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void variablesAreDeclaredOnceAndSetBeforeUse(Mode mode) {
        refused(mode, "int k = 1; int k = 2; return k;", "already defined", "duplicate variable");
        refused(mode, "int i = 2; return i;", "already defined", "duplicate variable");
        refused(mode, "l.forEach(x -> { int x = 1; }); return 1;", "already defined", "duplicate variable");
        check(mode, "for (int k = 0; k < 2; k++) { } int k = 3; return k;", 3);
        refused(mode, "final int k = 1; k = 2; return k;", "final variable k", "assignment to a final");
        refused(mode, "int k; return k;", "might not have been initialized", "variable without a value");
        refused(mode, "int k; if (i > 3) { k = 1; } return k;", "might not have been initialized", "variable without a value");
        check(mode, "int k; if (i > 3) { k = 1; } else { k = 2; } return k;", 1);
        refused(mode, "return zork;", "zork");
        refused(mode, "if (i > 100) { return zork; } return 1;", "zork");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void whatJavaRefuses(Mode mode) {
        refused(mode, "Boolean k = 1; return k;", "Boolean");
        refused(mode, "while (false) { i++; } return i;", "nreachable", "never reached");
        refused(mode, "return true == 1;", "ncomparable");
        refused(mode, "i + 1; return i;", "ot a statement");
        refused(mode, "l.get(0) == 3; return i;", "ot a statement");
    }

    /** A value that is declared as Object has the methods of Object. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void methodsOfAnObject(Mode mode) {
        refused(mode, "return o.length();", "length");
        check(mode, "return ((String) o).length();", 3);
        check(mode, "return o.toString();", "obj");
        refused(mode, "return s.concat(o);", "Object cannot be converted", "unresolved");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticImports(Mode mode) {
        for (Set<String> imports : List.of(Set.of("java.lang.Math.max", "java.lang.Math.PI", "java.lang.Integer.MAX_VALUE"),
                                           Set.of("java.lang.Math.*", "java.lang.Integer.MAX_VALUE"))) {
            Map<String, Object> results = new HashMap<>(Map.of("max(i, 7)", 7, "max(i, 2) + 1", 6, "PI > 3", true, "MAX_VALUE", Integer.MAX_VALUE,
                                                               "[1, 9].map(x -> max(x, i)).toList()", List.of(5, 9)));
            results.forEach((script, expected) -> assertThat(
                    (Object) MVEL.map(Declaration.of("i", int.class)).out(Object.class).expression(script).staticImports(imports)
                                 .compile(mode).eval(new HashMap<>(Map.of("i", 5))))
                    .as("%s: %s with %s", mode, script, imports).isEqualTo(expected));
        }
    }
}
