package org.mvel3.api;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.Bar;
import org.mvel3.ClassManager;
import org.mvel3.CompilerParameters;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class PojoContextTest {

    public static class ContextCamelCase {

        private Foo foo;
        private Bar bar;
        private List<Foo> foos;

        public ContextCamelCase(Foo foo, Bar bar, Foo... foos) {
            this.foo = foo;
            this.bar = bar;
            this.foos = new ArrayList<>();
            this.foos.addAll(Arrays.asList(foos));
        }

        public Foo getFoo() { return foo; }
        public Bar getBar() { return bar; }
        public List<Foo> getFoos() { return foos; }
    }

    public static class ContextRecord {

        private Foo foo;
        private Bar bar;
        private List<Foo> foos;

        public ContextRecord(Foo foo, Bar bar, Foo... foos) {
            this.foo = foo;
            this.bar = bar;
            this.foos = new ArrayList<>();
            this.foos.addAll(Arrays.asList(foos));
        }

        public Foo foo() { return foo; }
        public Bar bar() { return bar; }
        public List<Foo> foos() { return foos; }
    }

    public static class ContextMixed {

        private Foo foo;
        private Bar bar;
        private List<Foo> foos;

        public ContextMixed(Foo foo, Bar bar, Foo... foos) {
            this.foo = foo;
            this.bar = bar;
            this.foos = new ArrayList<>();
            this.foos.addAll(Arrays.asList(foos));
        }

        public Foo foo() { return foo; }
        public Bar getBar() { return bar; }
        public List<Foo> foos() { return foos; }
    }

    public static class ContextWithInts {

        private int a;
        private int b;
        private int c;
        private int d;

        public ContextWithInts() {}

        public ContextWithInts(int a, int b, int c, int d) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.d = d;
        }

        public int getA() { return a; }
        public void setA(int a) { this.a = a; }
        public int getB() { return b; }
        public void setB(int b) { this.b = b; }
        public int getC() { return c; }
        public void setC(int c) { this.c = c; }
        public int getD() { return d; }
        public void setD(int d) { this.d = d; }
    }

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @Test
    void pojoEvaluatorInputs() {
        ContextWithInts context = new ContextWithInts();
        context.setA(1);
        context.setB(1);

        CompilerParameters<ContextWithInts, Void, Integer> evalInfo = MVEL.<ContextWithInts>pojo(ContextWithInts.class,
                        Declaration.of("a", int.class),
                        Declaration.of("b", int.class))
                .<Integer>out(Integer.class)
                .block("a = 4; b = 5; int c = 6; int d = a + b + c; return d;")
                .imports(getImports()).classManager(new ClassManager())
                .build();

        MVEL mvel = new MVEL();
        Evaluator<ContextWithInts, Void, Integer> evaluator = mvel.compilePojoEvaluator(evalInfo);
        assertThat(evaluator.eval(context)).isEqualTo(15);

        assertThat(context.getA()).isEqualTo(4);
        assertThat(context.getB()).isEqualTo(5);
    }

    @Test
    void pojoContextCamelCaseEvaluator() {
        Foo foo = new Foo();
        foo.setName("xxx");

        Bar bar = new Bar();
        bar.setName("yyy");

        CompilerParameters<ContextCamelCase, Void, String> evalInfo = MVEL
                .<ContextCamelCase>pojo(ContextCamelCase.class, Declaration.of("foo", Foo.class),
                        Declaration.of("bar", Bar.class))
                .<String>out(String.class)
                .expression("foo.getName() + bar.getName()")
                .classManager(new ClassManager())
                .imports(getImports())
                .build();

        MVEL mvel = new MVEL();
        Evaluator<ContextCamelCase, Void, String> evaluator = mvel.compile(evalInfo);

        ContextCamelCase context = new ContextCamelCase(foo, bar);
        assertThat(evaluator.eval(context)).isEqualTo("xxxyyy");
    }

    @Test
    void pojoContextRecordEvaluator() {
        Foo foo = new Foo();
        foo.setName("xxx");

        Bar bar = new Bar();
        bar.setName("yyy");

        CompilerParameters<ContextRecord, Void, String> evalValues = MVEL.<ContextRecord>pojo(ContextRecord.class, Declaration.of("foo", Foo.class), Declaration.of("bar", Bar.class))
                .<String>out(String.class).expression("foo.getName() + bar.getName()")
                .imports(getImports()).classManager(new ClassManager())
                .build();

        MVEL mvel = new MVEL();
        Evaluator<ContextRecord, Void, String> evaluator = mvel.compilePojoEvaluator(evalValues);

        ContextRecord context = new ContextRecord(foo, bar);
        assertThat(evaluator.eval(context)).isEqualTo("xxxyyy");
    }

    @Test
    void pojoContextRecordEvaluatorWithGenerics() {
        Foo foo1 = new Foo();
        foo1.setName("foo1");

        Foo foo2 = new Foo();
        foo2.setName("foo2");

        CompilerParameters<ContextRecord, Void, String> evalValues = MVEL.<ContextRecord>pojo(ContextRecord.class, Declaration.of("foos", Type.type(List.class, "<" + Foo.class.getCanonicalName() + ">")))
                .<String>out(String.class).expression("foos[0].name + foos[1].name").imports(getImports()).classManager(new ClassManager())
                .build();

        MVEL mvel = new MVEL();
        Evaluator<ContextRecord, Void, String> evaluator = mvel.compilePojoEvaluator(evalValues);

        ContextRecord context = new ContextRecord(null, null, foo1, foo2);
        assertThat(evaluator.eval(context)).isEqualTo("foo1foo2");
    }

    @Test
    void pojoContextMixed() {
        Foo foo = new Foo();
        foo.setName("xxx");

        Bar bar = new Bar();
        bar.setName("yyy");

        CompilerParameters<ContextMixed, Void, String> evalValues = MVEL.<ContextMixed>pojo(ContextMixed.class, Declaration.of("foo", Foo.class),
                        Declaration.of("bar", Bar.class))
                .<String>out(String.class).expression("foo.getName() + bar.getName()").imports(getImports()).classManager(new ClassManager())
                .build();

        MVEL mvel = new MVEL();
        Evaluator<ContextMixed, Void, String> evaluator = mvel.compilePojoEvaluator(evalValues);

        ContextMixed context = new ContextMixed(foo, bar);
        assertThat(evaluator.eval(context)).isEqualTo("xxxyyy");
    }

    static Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        return imports;
    }
}
