package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledForJreRange;
import org.junit.jupiter.api.condition.JRE;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
 * What Java decides by the declared type of an expression, and not by the value that it has: which field a name stands
 * for, which methods there are to choose from, and whether a conditional is a char. Both modes must agree.
 */
public class DeclaredTypeTest {

    public static class Desk {
        public static final int WIDTH = 98;

        public int     v = 1;
        public Desk    next;

        public int f(Object o) {return 1;}

        public int g() {return 1;}

        public Desk me() {return this;}
    }

    public static class Bench extends Desk {
        public int v = 2;

        public int f(String s) {return 2;}

        @Override
        public int g() {return 2;}
    }

    /** B hides the field of A, adds an overload, and overrides a method. */
    private static final String CLASSES = "class A { int v = 1; int f(Object o) { return 1; } int g() { return 1; } A me() { return this; } "
                                          + "int own() { return this.v; } int call() { return this.f(\"x\"); } } "
                                          + "class B extends A { int v = 2; int f(String s) { return 2; } int g() { return 2; } } ";

    private static Object eval(Mode mode, String script) {
        Map<String, Object> values = new HashMap<>();
        values.put("desk", new Bench());
        values.put("desks", new ArrayList<>(List.of(new Bench())));
        return MVEL.<Object>map(Declaration.of("desk", Desk.class), Declaration.of("desks", Type.type(List.class, "<" + Desk.class.getCanonicalName() + ">")))
                   .out(Object.class).block(script)
                   .imports(Set.of("java.util.*", "java.util.function.*", "java.util.stream.*", Desk.class.getCanonicalName(), Bench.class.getCanonicalName()))
                   .compile(mode).eval(values);
    }

    private static void check(String script, Object expected) {
        for (Mode mode : Mode.values()) {
            assertThat(eval(mode, script)).as("%s: %s", mode, script).isEqualTo(expected);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "A a = new B(); return a.v;                                      | 1",
            "A a = new B(); return a.f(\"x\");                               | 1",
            "A a = new B(); return a.g();                                    | 2",
            "A a = new B(); return a!.v + a!.f(\"x\");                       | 2",
            "B b = new B(); return b.v + b.f(\"x\");                         | 4",
            "B b = new B(); return b.own() + b.call();                       | 2",
            "return new B().v;                                               | 2",
            "return (new B()).f(\"x\");                                      | 2",
            "A a = new B() { int v = 5; }; return a.v;                       | 1",
            "var a = new B() { int v = 5; }; return a.v;                     | 5",
            "var a = new B() { int v = 5; }; return a.me().v;                | 1",
            "var a = new B() { int w = 5; }; return a.v * 100 + a.w * 10 + a.me().v; | 251",
            "var a = new B() { int v = 5; }; a.v = 6; return a.v * 100 + ((B) a).v * 10 + ((A) a).v; | 621",
            "class C extends B { int v = 3; } B b = new C(); A a = b; return a.v * 100 + b.v * 10 + ((C) b).v; | 123",
            "class C extends A { int m() { return super.v + v; } } A a = new C(); return a.v + ((C) a).m();    | 3",
            "class C extends A { int getV() { return 5; } } A a = new C(); return a.v;                         | 1",
    })
    void ofAVariable(String script, int expected) {
        check(CLASSES + script, expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "B b = new B(); return ((A) b).v + ((A) b).f(\"x\");             | 2",
            "var a = (A) new B(); return a.v;                                | 1",
            "B b = new B(); return b.me().v + b.me().me().f(\"x\");          | 2",
            "A a = new B(); A c = null; return (c != null ? c : a).v;        | 1",
            "A a = new B(); B b = new B(); return (a == null ? b : a).v;     | 1",
            "A a = new B(); A c; return (c = a).v;                           | 1",
            "A a = new B(); return a.v * 2 + a.f(\"x\");                     | 3",
            "A a = new B(); return a.f(a.f(\"x\") > 0 ? \"y\" : \"z\");      | 1",
            "A a = new B(); Supplier<Integer> s = () -> a.v; return s.get(); | 1",
            "Object o = new B(); if (o instanceof A a) { return a.v; } return 0;               | 1",
            "A a = new B(); Function<String, Integer> f = a::f; return f.apply(\"x\");         | 1",
            "B b = new B(); Function<String, Integer> f = b::f; return f.apply(\"x\");         | 2",
    })
    void ofAnExpression(String script, int expected) {
        check(CLASSES + script, expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "A[] as = { new B() }; return as[0].v + as[0].f(\"x\");          | 2",
            "List<A> as = [new B()]; return as[0].v;                         | 1",
            "List<A> as = [new B()]; return as.get(0).v;                     | 1",
            "List<A> as = [new B()]; var a = as.get(0); return a.v;          | 1",
            "List<A> as = [new B()]; for (A a : as) { return a.v; } return 0;   | 1",
            "List<A> as = [new B()]; for (var a : as) { return a.v; } return 0; | 1",
            "Map<String, A> as = [\"k\" : new B()]; return as.get(\"k\").v;     | 1",
            "Map<String, A> as = [\"k\" : new B()]; return as[\"k\"].v;         | 1",
            "List<A> as = [new B()]; return as.stream().map(a -> a.v).toList().get(0);          | 1",
            "List<A> as = [new B()]; return as.stream().mapToInt((A a) -> a.f(\"x\")).sum();    | 1",
            "List<A> as = [new B()]; return as.stream().filter(a -> a.v == 1).toList().size();  | 1",
            "Function<A, Integer> f = a -> a.v; return f.apply(new B());     | 1",
            "Function<B, Integer> f = b -> b.v; return f.apply(new B());     | 2",
    })
    void ofElementsAndParametersOfLambdas(String script, int expected) {
        check(CLASSES + script, expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "class H { A a = new B(); A get() { return a; } } H h = new H(); return h.a.v + h.get().v + h.a.f(\"x\");         | 3",
            "class H { A a = new B(); A get() { return a; } int in() { return a.v + get().v + this.a.v; } } return new H().in(); | 3",
            "class H { int t(A a) { return a.v; } } return new H().t(new B());                                               | 1",
            "record R(A a) { } R r = new R(new B()); return r.a().v;                                                         | 1",
            "class T<X extends A> { X x; int v() { return x.v; } } T<B> t = new T<>(); t.x = new B(); return t.v() * 10 + t.x.v; | 12",
            "class T<X> { X x; X get() { return x; } } T<A> t = new T<A>(); t.x = new B(); return t.x.v * 10 + t.get().v;       | 11",
            "class T<X> { X x; } class U extends T<A> { } U u = new U(); u.x = new B(); return u.x.v;                         | 1",
            "class T<X> { X x; } var u = new T<A>() { int w() { x = new B(); return x.v; } }; return u.w();                  | 1",
            "class T<X> { X x; } class U<X> extends T<X> { } class W extends U<A> { } W w = new W(); w.x = new B(); return w.x.v; | 1",
            "class L extends ArrayList<A> { int first() { return get(0).v; } } L l = new L(); l.add(new B()); return l.first() * 100 + l.get(0).v * 10 + l[0].v; | 111",
            "class L extends ArrayList<A> { } L l = new L(); l.add(new B()); for (var a : l) { return a.v; } return 0;       | 1",
            "class T<X> { X x; } T<B> t = new T<>(); t.x = new B(); var x = t.x; return x.v;                                  | 2",
            "class H { List<A> l = [new B()]; List<A> all() { return l; } } H h = new H(); return h.l[0].v * 10 + h.all().get(0).v; | 11",
            "record R(List<A> l) { } return new R([new B()]).l().get(0).v;                                                   | 1",
            "class H { <X extends A> X same(X x) { return x; } } return new H().same(new B()).v;                             | 2",
    })
    void insideAndOfClassesOfTheScript(String script, int expected) {
        check(CLASSES + script, expected);
    }

    /** What an argument is declared as decides between methods in the same way. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "B b = new B(); A a = b; return new H().o(a) * 100 + new H().o(b) * 10 + new H().o((A) b); | 121",
            "B b = new B(); return new H().o(b.me());                        | 1",
            "B b = new B(); A a = b; return new H().o(b != null ? a : b);    | 1",
            "List<A> as = [new B()]; return new H().o(as.get(0));            | 1",
            "List<A> as = [new B()]; return new H().o(as[0]);                | 1",
            "List<B> bs = [new B()]; return new H().o(bs.get(0));            | 2",
            "A[] as = { new B() }; return new H().o(as[0]);                  | 1",
    })
    void ofAnArgument(String script, int expected) {
        check(CLASSES + "class H { int o(A a) { return 1; } int o(B b) { return 2; } } " + script, expected);
    }

    @Test
    void ofThisAsAnArgument() {
        check("class A { class B extends A { } int o(B b) { return 2; } int o(A a) { return 1; } int pass() { return o(this); } A inner() { return new B(); } } "
              + "return new A().inner().pass();", 1);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "a.v = 7;                | 7",
            "a.v += 7;               | 8",
            "a.v++;                  | 2",
            "a.me().v = 7;           | 7",
            "with (a) { v = 7; }     | 7",
            "a { v = 7 };            | 7",
    })
    void ofWhatIsAssigned(String assignment, int expected) {
        check(CLASSES + "A a = new B(); " + assignment + " return a.v + \" \" + ((B) a).v;", expected + " 2");
        check(assignment.replace("a.", "desk.").replace("(a)", "(desk)").replace("a {", "desk {")
              + " return desk.v + \" \" + ((Bench) desk).v;", expected + " 2");
    }

    @Test
    void ofObjectsThatTheScriptGets() {
        check("return desk.v + desk.f(\"x\") + desk.me().v;", 3);
        check("return desk.g();", 2);
        check("return ((Bench) desk).v + ((Bench) desk).f(\"x\");", 4);
        check("return desks[0].v + desks.get(0).f(\"x\");", 2);
        check("for (Desk d : desks) { return d.v; } return 0;", 1);
        check("desk.next = new Bench(); return desk.next.v;", 1);
    }

    /** An ArrayList has a remove(int), which a Collection does not have. */
    @Test
    void ofACollection() {
        check("Collection<Integer> c = new ArrayList<Integer>(List.of(1, 5, 0)); c.remove(1); return c;", List.of(5, 0));
        check("List<Integer> c = new ArrayList<Integer>(List.of(5, 1, 0)); c.remove(0); return c;", List.of(1, 0));
        check("StringBuilder b = new StringBuilder(); CharSequence s = \"ab\"; Object o = s; b.append(s).append(o).append('c'); return b.toString();", "ababc");
    }

    /** If one side of a conditional is a char, a constant on the other side that fits makes it a char. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "class A { final int x = 98; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { static final int x = 98; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { static final int x = 98; } Object o = 5 > 3 ? A.x : 'a'; return o;",
            "class A { final int x = 90 + 8; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { final int y = 90; final int x = y + 8; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { final int x = 98; } class B extends A { Object f() { return 5 > 3 ? x : 'a'; } } return new B().f();",
            "interface I { int X = 98; } Object o = 5 > 3 ? I.X : 'a'; return o;",
            "final int x = 98; Object o = 5 > 3 ? x : 'a'; return o;",
            "final var x = 98; Object o = 5 > 3 ? x : 'a'; return o;",
            "final int x = 90 + 8; Object o = 5 > 3 ? x : 'a'; return o;",
            "final int x = 98; Supplier<Object> s = () -> 5 > 3 ? x : 'a'; return s.get();",
            "Object o = 5 > 3 ? 90 + 8 : 'a'; return o;",
            "Object o = 5 > 3 ? (int) 98 : 'a'; return o;",
            "Object o = 5 > 3 ? 49 << 1 : 'a'; return o;",
            "Object o = 5 > 3 ? 'b' + 0 : 'a'; return o;",
            "Object o = 5 > 3 ? Desk.WIDTH : 'a'; return o;",
    })
    void aConstantInAConditional(String script) {
        check(script, 'b');
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "class A { int x = 98; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { final int x; A() { x = 98; } Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { final Integer x = 98; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();",
            "class A { final int x = 98; Object f(int x) { return 5 > 3 ? x : 'a'; } } return new A().f(98);",
            "class A { final int x = 98; Object f() { return 5 > 3 ? this.x : 'a'; } } return new A().f();",
            "class A { final int x = 98; } A a = new A(); Object o = 5 > 3 ? a.x : 'a'; return o;",
            "int x = 98; Object o = 5 > 3 ? x : 'a'; return o;",
            "final int x = Integer.parseInt(\"98\"); Object o = 5 > 3 ? x : 'a'; return o;",
            "final int x; x = 98; Object o = 5 > 3 ? x : 'a'; return o;",
            "final int x = 98; Object o = switch (3) { case 3 -> x; default -> 'a'; }; return o;",
    })
    void noConstantInAConditional(String script) {
        check(script, 98);
    }

    @Test
    void constantsOfOtherTypes() {
        check("class A { final int x = 98000; Object f() { return 5 > 3 ? x : 'a'; } } return new A().f();", 98000);
        check("final byte b = 5; final int x = 6; Object o = 5 > 3 ? x : b; return o;", (byte) 6);
        check("Object o = 5 > 3 ? ~5 : (short) 1; return o;", (short) -6);
        check("Object o = 5 > 3 ? Character.MAX_RADIX : 'a'; return o;", '$');
        check("Object o = 5 > 3 ? Integer.MAX_VALUE : 'a'; return o;", Integer.MAX_VALUE);
        check("Object o = 5 > 3 ? 1 : Math.PI; return o;", 1.0);
        check("class A { int x = 98; Object f() { return 5 > 3 ? this.x : 2L; } } return new A().f();", 98L);
    }

    @Test
    @EnabledForJreRange(min = JRE.JAVA_21) // javac has no patterns in a switch before
    void ofAPatternInASwitch() {
        check(CLASSES + "Object o = new B(); return switch (o) { case A a -> a.v; default -> 0; };", 1);
    }

    /** Java infers their type from the arguments. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "List<B> l = [new B()]; return l.stream().map(x -> x.me()).map(x -> x.v).toList().get(0);                  | 1",
            "List<B> l = [new B()]; return l.stream().map(x -> x.me()).map(x -> x.f(\"x\")).toList().get(0);           | 1",
            "List<B> l = [new B()]; return l.stream().map(B::me).map(x -> x.v).toList().get(0);                        | 1",
            "List<B> l = [new B()]; return l.stream().map(x -> (A) x).toList().get(0).v;                               | 1",
            "List<B> l = [new B()]; return l.stream().map(x -> x).toList().get(0).v;                                   | 2",
            "List<A> l = [new B()]; return l.stream().flatMap(x -> List.of(x, x).stream()).map(x -> x.v).toList().get(1); | 1",
            "List<A> l = [new B()]; return l.stream().findFirst().map(x -> x.f(\"x\")).orElse(0);                      | 1",
            "List<A> l = [new B()]; return l.stream().collect(Collectors.toList()).get(0).v;                           | 1",
            "A a = new B(); return List.of(a).get(0).v * 10 + List.of(new B()).get(0).v;                               | 12",
            "A a = new B(); var l = List.of(a, a); return l.get(1).v;                                                  | 1",
            "A a = new B(); return Optional.of(a).get().v;                                                             | 1",
    })
    void ofWhatGenericMethodsReturn(String script, int expected) {
        check(CLASSES + script, expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "return List.of(\"x\").stream().map(x -> (Object) x).map(x -> t.o(x)).toList().get(0); | 1",
            "return List.of(\"x\").stream().map(x -> x.trim()).map(x -> t.o(x)).toList().get(0);   | 2",
            "return List.of(\"x\").stream().map(x -> x.length()).map(x -> t.o(x)).toList().get(0); | 1",
    })
    void ofAnArgumentThatALambdaMakes(String script, int expected) {
        check("class T { int o(Object o) { return 1; } int o(String s) { return 2; } } T t = new T(); " + script, expected);
    }

    /** As in Java, it is the reference that fails, and not the first call of it. */
    @Test
    void aMethodOfNull() {
        assertThatThrownBy(() -> eval(Mode.INTERPRETED, "Desk none = null; Supplier<Integer> s = none::g; return 1;"))
                .hasMessageContaining("Cannot create method reference on null");
    }
}
