package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Classes, records and anonymous classes that a script declares, in both modes.
 */
public class ScriptClassTest {

    private static Object eval(Mode mode, String script) {
        Map<String, Object> values = new HashMap<>();
        values.put("i", 5);
        values.put("s", "abc");
        values.put("o", "obj");
        values.put("l", new ArrayList<>(List.of(3, 1, 2)));
        var target = MVEL.<Object>map(Declaration.of("i", int.class), Declaration.of("s", String.class), Declaration.of("o", Object.class),
                                      Declaration.of("l", Type.type(List.class, "<Integer>"))).out(Object.class);
        var content = script.endsWith(";") || script.endsWith("}") ? target.block(script) : target.expression(script);
        return content.imports(Set.of("java.util.*", "java.util.function.*", "java.util.stream.*"))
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
    void classes(Mode mode) {
        check(mode, "class P { int x = 3; } return new P().x;", 3);
        check(mode, "class P { int x; P(int y) { x = y; } int twice() { return x * 2; } } return new P(4).twice();", 8);
        check(mode, "class P { int x; P(int y) { x = y; } P() { this(9); x++; } } return new P().x + new P(1).x;", 11);
        check(mode, "class P { int x = 2; { x += 3; } P() { x *= 2; } } return new P().x;", 10);
        check(mode, "class P { P next; int v; P(int v, P next) { this.v = v; this.next = next; } } P p = new P(1, new P(2, null)); return p.next.v + p.v;", 3);
        check(mode, "class P { int f(int n) { for (int i = 0; i < 10; i++) { if (i == n) { return i * 2; } } return -1; } } return new P().f(4);", 8);
        check(mode, "class P<T> { T v; P(T v) { this.v = v; } T get() { return v; } } return new P<Integer>(5).get() + 1;", 6);
        check(mode, "class P { int v; P(int v) { this.v = v; } } return Stream.of(1, 2).map(P::new).mapToInt(p -> p.v).sum();", 3);
        check(mode, "class P { public String toString() { return \"P!\"; } } return \"\" + new P();", "P!");
        check(mode, "int k = 3; class P { int f() { return k; } } return new P().f();", 3);
        check(mode, "class P { int x; } P p = new P(); p.x += 5; p.x++; return p.x;", 6);
    }

    /** Within a class, a type parameter can be used wherever Java allows it. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void typeParametersOfClasses(Mode mode) {
        String shelf = "class Shelf<T> { T item; T[] row = (T[]) new Object[2]; "
                       + "void put(T t) { item = t; row[0] = t; } T last() { T found = row[0]; found = item; return found; } } ";
        check(mode, shelf + "Shelf<String> shelf = new Shelf<>(); shelf.put(\"lamp\"); return shelf.last() + shelf.item.length();", "lamp4");
        check(mode, shelf + "Shelf<Integer> shelf = new Shelf<>(); shelf.put(12); return shelf.last() + 1;", 13);

        check(mode, "class Shelf<T> { T item; Supplier<T> later() { return new Supplier<T>() { public T get() { return item; } }; } } "
                    + "Shelf<String> shelf = new Shelf<>(); var later = shelf.later(); shelf.item = \"lamp\"; return later.get();", "lamp");
        check(mode, "class Clerk { <T> T same(T t) { return t; } int next(int n) { return this.<Integer>same(n) + 1; } } return new Clerk().next(4);", 5);
        check(mode, "return Stream.of(1, 2).<String>map(n -> \"desk \" + n).toList();", List.of("desk 1", "desk 2"));

        check(mode, "class Clerk { <T> T find(Object o) { return (T) o; } } String name = new Clerk().find(\"Ada\"); return name;", "Ada");
        check(mode, "class Scale<T extends Number> { int grams(Object o) { return ((T) o).intValue(); } } return new Scale<Double>().grams(2.5);", 2);
        check(mode, "class Box<T> { T item; Runnable packing(T t) { return () -> { item = t; }; } } var box = new Box<String>(); box.packing(\"cup\").run(); return box.item;", "cup");
    }

    /** What a type variable stands for is not known when the code runs. What is known is its bound. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void castToATypeParameterChecksItsBound(Mode mode) {
        String scale = "class Scale<T extends Number> { int grams(Object o) { return ((T) o).intValue(); } } ";
        refused(mode, scale + "return new Scale<Double>().grams(\"heavy\");", "String", "Number");
    }

    /** A field counts before a getter of the same name, as the code of a script can see it. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void propertiesOfClasses(Mode mode) {
        check(mode, "class P { int v = 1; int getV() { return 7; } } return new P().v;", 1);
        check(mode, "class P { int v; int getV() { return v; } void setV(int v) { this.v = v; } } P p = new P(); p.v = 5; return p.getV();", 5);
        check(mode, "class P { boolean isOk() { return true; } } return new P().ok;", true);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticMembers(Mode mode) {
        check(mode, "class P { static int n = 0; P() { n++; } } new P(); new P(); return P.n;", 2);
        check(mode, "class P { static int twice(int x) { return x * 2; } } return P.twice(4);", 8);
        check(mode, "class P { static int v = 3; } P.v = 4; P.v++; return P.v;", 5);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void inheritance(Mode mode) {
        check(mode, "class P { int x; P(int y) { x = y; } } class Q extends P { int z = x + 1; Q(int y) { super(y * 2); } int sum() { return x + z; } } return new Q(5).sum();", 21);
        check(mode, "class P { int x = 1; int get() { return x; } } class Q extends P { int get() { return super.get() + 10; } } P p = new Q(); return p.get();", 11);
        check(mode, "abstract class P { abstract int f(); int g() { return f() + 1; } } P p = new P() { int f() { return 4; } }; return p.g();", 5);
        check(mode, "class P implements Comparable<P> { int v; P(int v) { this.v = v; } public int compareTo(P other) { return Integer.compare(v, other.v); } } return Collections.max(List.of(new P(3), new P(1))).v;", 3);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void superReachesTheFieldsAndStaticMethodsOfTheParent(Mode mode) {
        String employee = "class Employee { int days = 25; static int retirement() { return 67; } } ";
        check(mode, employee + "class Manager extends Employee { int days = 30; int extra() { return days - super.days; } } return new Manager().extra();", 5);
        check(mode, employee + "class Manager extends Employee { int promote() { super.days += 3; super.days++; return days; } } return new Manager().promote();", 29);
        check(mode, employee + "class Pilot extends Employee { static int retirement() { return 60; } int gap() { return super.retirement() - retirement(); } } return new Pilot().gap();", 7);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aClassCanNameItselfInItsStaticMembers(Mode mode) {
        check(mode, "class Badge { static int last = 100; static { Badge.last = 200; } static int next() { return ++Badge.last; } } Badge.next(); return Badge.next();", 202);
        // A constant is known before the class is initialised, any other field is not.
        check(mode, "class Shift { static final int WEEK = Shift.DAY * 5; static final int DAY = 8; } return Shift.WEEK;", 40);
        check(mode, "class Shift { static int week = Shift.day * 5; static int day = 8; } return Shift.week;", 0);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aPrivateMethodIsNotOverridden(Mode mode) {
        String employee = "class Employee { private int bonus() { return 100; } int pay() { return 2000 + bonus(); } int payAgain() { return 2000 + this.bonus(); } } "
                          + "class Manager extends Employee { int bonus() { return 900; } } ";
        check(mode, employee + "return new Manager().pay();", 2100);
        check(mode, employee + "return new Manager().payAgain();", 2100);
        check(mode, employee + "return new Manager().bonus();", 900);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aMethodCanReturnEarly(Mode mode) {
        check(mode, "class Till { int total; void add(int amount) { if (amount < 0) { return; } total += amount; } } "
                    + "Till till = new Till(); till.add(20); till.add(-5); till.add(3); return till.total;", 23);
        check(mode, "class Till { int float_; Till(int start) { if (start > 100) { return; } float_ = start; } } return new Till(500).float_ + new Till(50).float_;", 50);
    }

    /** The result of the script has its own type, which is not that of the methods in it. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void methodsKeepTheirTypeWhateverTheScriptReturns(Mode mode) {
        var price = MVEL.<Object>map(Declaration.of("units", int.class)).out(String.class)
                        .block("class Order { int total() { return units * 4; } } return \"EUR \" + new Order().total();").compile(mode);
        assertThat(price.eval(new HashMap<>(Map.of("units", 3)))).isEqualTo("EUR 12");

        var number = MVEL.<Object>map(Declaration.of("units", int.class)).out(Integer.class)
                         .block("class Order { String label() { return \"order\"; } } return new Order().label().length() + units;").compile(mode);
        assertThat(number.eval(new HashMap<>(Map.of("units", 3)))).isEqualTo(8);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void records(Mode mode) {
        check(mode, "record P(int x) { } return new P(3).x();", 3);
        check(mode, "record P(int x) { } var p = new P(3); return p.x + 1;", 4);
        check(mode, "record P(int x) { public int x() { return x + 100; } } return new P(3).x;", 103);
        check(mode, "record P(int x, String y) { } return new P(3, \"a\").toString();", "P[x=3, y=a]");
        check(mode, "record P(int x, String y) { } return new P(3, \"a\").equals(new P(3, \"a\")) && new P(3, \"a\").hashCode() == new P(3, \"a\").hashCode();", true);
        check(mode, "record P(int x) { P { x = x + 1; } int twice() { return x * 2; } } return new P(3).twice();", 8);
        check(mode, "record P(int x, int y) { P(int x) { this(x, 7); } static P of(int z) { return new P(z); } } return P.of(1).y() + P.of(1).x();", 8);
        check(mode, "record P(int x) { } Object p = new P(3); if (p instanceof P q) { return q.x(); } return 0;", 3);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anonymousClasses(Mode mode) {
        check(mode, "new ArrayList<Integer>() {{ add(7); add(8); }}", List.of(7, 8));
        check(mode, "var c = new Object() { int f = 3; int twice() { f++; return this.f * 2; } }; c.twice(); return c.twice();", 10);
        check(mode, "var c = new ArrayList<Integer>() { public boolean add(Integer x) { super.add(x); return super.add(x + 1); } }; c.add(1); return c;", List.of(1, 2));
        check(mode, "Comparator<String> c = new Comparator<>() { public int compare(String p, String q) { return q.compareTo(p); } }; return c.reversed().compare(\"a\", \"b\");", -1);
        check(mode, "Iterator<Integer> c = new Iterator<Integer>() { int k = 0; public boolean hasNext() { return k < 3; } public Integer next() { return k++; } }; int n = 0; while (c.hasNext()) { n += c.next(); } return n;", 3);
        check(mode, "var c = new AbstractList<String>() { public String get(int x) { return \"v\" + x; } public int size() { return 2; } }; return c.toString();", "[v0, v1]");
        check(mode, "Runnable c = new Runnable() { public void run() { help(3); } void help(int x) { l.add(x); } }; c.run(); return l;", List.of(3, 1, 2, 3));
        check(mode, "int k = 0; Runnable r = new Runnable() { public void run() { k++; } }; r.run(); r.run(); return k;", 2);
        check(mode, "var c = new Object() { int f = 1; Runnable r() { return new Runnable() { public void run() { f = 6; } }; } }; c.r().run(); return c.f;", 6);
        check(mode, "var c = new Object() { int fact(int x) { return x < 2 ? 1 : x * fact(x - 1); } }; return c.fact(5);", 120);
        check(mode, "return new Object() { int f() { return 3; } }.f();", 3);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void errorsInClasses(Mode mode) {
        refused(mode, "class P { int f() { return zork; } } return 1;", "zork");
        refused(mode, "class P { final int x = 3; void f() { x = 4; } } return new P();", "final variable x", "final field");
        refused(mode, "class P { int x = 1; static int f() { return x; } } return P.f();", "static");
        refused(mode, "int k = 3; record P(int x) { int of() { return k; } } return new P(1).of();", "static", "variable of the method");
        refused(mode, "abstract class P { abstract int f(); } return new P();", "abstract");
        refused(mode, "class P { static P of() { return new P(); } } return P.of();", "static");
        refused(mode, "Zork z = null; return z;", "Zork");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aFinalFieldGetsItsValueOnce(Mode mode) {
        check(mode, "class Badge { final int id; Badge(int id) { this.id = id; } Badge() { this(7); } } return new Badge().id;", 7);
        check(mode, "class Badge { final String level; Badge(int age) { if (age < 18) { level = \"junior\"; } else { level = \"staff\"; } } } return new Badge(30).level;", "staff");
        refused(mode, "class Badge { final int id; } return 1;", "id", "final field");
        refused(mode, "class Badge { final int id; Badge(boolean isNew) { if (isNew) { id = 1; } } } return 1;", "id", "final field");
        refused(mode, "class Badge { final int id; Badge() { id = 1; id = 2; } } return 1;", "id", "final field");
        refused(mode, "class Badge { final int id = 1; void renew() { this.id = 2; } } return 1;", "id", "final field");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void fieldsGetTheirValuesInOrder(Mode mode) {
        check(mode, "class Box { int width = 3; int area = width * 2; } return new Box().area;", 6);
        refused(mode, "class Box { int area = width * 2; int width = 3; } return 1;", "forward reference", "declared later");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticCodeHasNoObject(Mode mode) {
        refused(mode, "class Desk { static int code() { return this.hashCode(); } } return 1;", "static");
        refused(mode, "class Desk { static int code() { return number(); } int number() { return 1; } } return 1;", "static");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aClassFitsTheOneItExtends(Mode mode) {
        refused(mode, "final class Safe { } class Locker extends Safe { } return 1;", "final");
        refused(mode, "class Safe { Safe(int code) { } } class Locker extends Safe { } return 1;", "constructor");
        refused(mode, "class Safe { final int code() { return 1; } } class Locker extends Safe { int code() { return 2; } } return 1;", "code()", "code cannot replace", "ModifiersParser");
        refused(mode, "class Safe { public int code() { return 1; } } class Locker extends Safe { int code() { return 2; } } return 1;", "code()", "less visible");
        refused(mode, "class Safe { int code() { return 1; } } class Locker extends Safe { long code() { return 2; } } return 1;", "code()", "code cannot replace", "code returns");
        refused(mode, "class Safe { int code() { return 1; } } class Locker extends Safe { static int code() { return 2; } } return 1;", "code()", "code cannot replace");
        refused(mode, "abstract class Safe { abstract int code(); } class Locker extends Safe { int code() { return super.code(); } } return 1;", "abstract", "superclass does not have");
    }

    /** As a condition that is written as true or false. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void aFinalBooleanCanBeAConstantCondition(Mode mode) {
        check(mode, "final boolean isOpen = true; int visitors; if (isOpen) { visitors = 5; } return visitors;", 5);
        check(mode, "class Shop { final boolean isOpen = true; int visitors() { int n; if (isOpen) { n = 5; } return n; } } return new Shop().visitors();", 5);
        refused(mode, "boolean isOpen = true; int visitors; if (isOpen) { visitors = 5; } return visitors;", "visitors");
        refused(mode, "final boolean isOpen = false; while (isOpen) { i++; } return i;", "");
    }
}
