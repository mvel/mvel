package org.mvel3;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.MvelParser;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MVELCompilerTest {

    // To switch between JavaParser and ANTLR4 parsers. This will be removed once ANTLR4 is the only parser.
    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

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

        public Foo getFoo() {
            return foo;
        }

        public Bar getBar() {
            return bar;
        }

        public List<Foo> getFoos() {
            return foos;
        }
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

        public Foo foo() {
            return foo;
        }

        public Bar bar() {
            return bar;
        }

        public List<Foo> foos() {
            return foos;
        }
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

        public Foo foo() {
            return foo;
        }

        public Bar getBar() {
            return bar;
        }

        public List<Foo> foos() {
            return foos;
        }
    }

    public static class ContextWithInts {

        private int a;
        private int b;
        private int c;
        private int d;

        public ContextWithInts() {

        }

        public ContextWithInts(int a, int b, int c, int d) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.d = d;
        }

        public int getA() {
            return a;
        }

        public void setA(int a) {
            this.a = a;
        }

        public int getB() {
            return b;
        }

        public void setB(int b) {
            this.b = b;
        }

        public int getC() {
            return c;
        }

        public void setC(int c) {
            this.c = c;
        }

        public int getD() {
            return d;
        }

        public void setD(int d) {
            this.d = d;
        }
    }

    @Test
    void testMapEvaluator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("foo", Type.type(Foo.class));
        types.put("bar", Type.type(Bar.class));

        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.setName("xxx");
        vars.put("foo", foo);

        Bar bar = new Bar();
        bar.setName("yyy");
        vars.put("bar", bar);

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, String> evaluator = mvel.compileMapExpression("foo.getName() + bar.getName()", String.class, getImports(), types);
        assertThat(evaluator.eval(vars)).isEqualTo("xxxyyy");
    }

    @Test
    void testMapEvaluatorWithGenerics() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("foos", Type.type(List.class, "<Foo>"));

        Foo foo1 = new Foo();
        foo1.setName("foo1");

        Foo foo2 = new Foo();
        foo2.setName("foo2");

        List<Foo> foos = new ArrayList<>();
        foos.add(foo1);
        foos.add(foo2);

        Map<String, Object> vars = new HashMap<>();
        vars.put("foos", foos);

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, String> evaluator = mvel.compileMapExpression("foos[0].name + foos[1].name", String.class, getImports(), types);
        assertThat(evaluator.eval(vars)).isEqualTo("foo1foo2");
    }

    @Test
    void testMapEvaluatorReturns() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(int.class));
        types.put("b", Type.type(int.class));
        types.put("c", Type.type(int.class));
        types.put("d", Type.type(int.class));

        Map<String, Integer> vars = new HashMap<>();
        vars.put("a", 1);
        vars.put("b", 2);
        vars.put("c", 3);
        vars.put("d", -1);

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Integer>, Void, Integer> evaluator = mvel.compileMapBlock("a = 4; b = 5; c = 6; return d = a + b + c;", Integer.class, getImports(), types);
        assertThat((int) evaluator.eval(vars)).isEqualTo(15);

        assertThat(vars.get("a")).isEqualTo(4);
        assertThat(vars.get("b")).isEqualTo(5);
        assertThat(vars.get("c")).isEqualTo(6);
        assertThat(vars.get("d")).isEqualTo(15);
    }

    public Object x() {
        int a = 2;
        return a = a + 1;
    }

    // @TODO this should assign back to the context (mdp)
    @Test
    void testMapEvalutorInputs() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(int.class));
        types.put("b", Type.type(int.class));
        //types.put("d", int.class);

        Map<String, Integer> vars = new HashMap<>();
        vars.put("a", 1);
        vars.put("b", 2);

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Integer>, Void, Integer> evaluator = mvel.compileMapBlock("a = 4; b = 5; int c = 6; int d = a + b + c; return d;", Integer.class, getImports(), types);
        assertThat(evaluator.eval(vars)).isEqualTo(15);

        assertThat(vars.get("a")).isEqualTo(4);
        assertThat(vars.get("b")).isEqualTo(5);
    }

    @Test
    void testMapPostfixIncrement() {
        Map<String, Type<?>> types = Map.of("count", Type.type(int.class));
        Map<String, Object> vars = new HashMap<>(Map.of("count", 0));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                mvel.compileMapBlock("count++;\nreturn null;", Object.class, getImports(), types);
        evaluator.eval(vars);

        assertThat(vars.get("count")).isEqualTo(1);
    }

    @Test
    void testMapPrefixIncrement() {
        Map<String, Type<?>> types = Map.of("count", Type.type(int.class));
        Map<String, Object> vars = new HashMap<>(Map.of("count", 0));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                mvel.compileMapBlock("++count;\nreturn null;", Object.class, getImports(), types);
        evaluator.eval(vars);

        assertThat(vars.get("count")).isEqualTo(1);
    }

    @Test
    void testMapPostfixIncrementReturn() {
        Map<String, Type<?>> types = Map.of("count", Type.type(int.class));
        Map<String, Object> vars = new HashMap<>(Map.of("count", 0));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Integer> evaluator =
                mvel.compileMapBlock("return count++;", Integer.class, getImports(), types);
        int result = evaluator.eval(vars);

        assertThat(result).as("postfix return value should be old value").isEqualTo(0);
        assertThat(vars.get("count")).as("map should have new value").isEqualTo(1);
    }

    @Test
    void testMapPrefixIncrementReturn() {
        Map<String, Type<?>> types = Map.of("count", Type.type(int.class));
        Map<String, Object> vars = new HashMap<>(Map.of("count", 0));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Integer> evaluator =
                mvel.compileMapBlock("return ++count;", Integer.class, getImports(), types);
        int result = evaluator.eval(vars);

        assertThat(result).isEqualTo(1);
        assertThat(vars.get("count")).isEqualTo(1);
    }

    @Test
    void testListEvaluator() {
        Declaration[] declrs = new Declaration[]{new Declaration("foo", Foo.class),
                new Declaration("bar", Bar.class)};

        Foo foo = new Foo();
        foo.setName("xxx");

        Bar bar = new Bar();
        bar.setName("yyy");

        MVEL mvel = new MVEL();
        Evaluator<List<Object>, Void, String> evaluator = mvel.compileListExpression("foo.getName() + bar.getName()", String.class, getImports(), declrs);

        assertThat(evaluator.eval(List.of(foo, bar))).isEqualTo("xxxyyy");
    }

    @Test
    void testListEvaluatorWithGenerics() {
        Declaration[] types = new Declaration[]{new Declaration("foos", List.class, "<Foo>")};

        Foo foo1 = new Foo();
        foo1.setName("foo1");

        Foo foo2 = new Foo();
        foo2.setName("foo2");

        List<Foo> foos = new ArrayList<>();
        foos.add(foo1);
        foos.add(foo2);

        MVEL mvel = new MVEL();
        Evaluator<List<Object>, Void, String> evaluator = mvel.compileListExpression("foos[0].name", String.class, getImports(), types);
        assertThat(evaluator.eval(List.of(foos))).isEqualTo("foo1");
    }

    @Test
    void testListEvaluatorReturns() {
        Declaration[] types = new Declaration[]{
                new Declaration("a", int.class),
                new Declaration("b", int.class),
                new Declaration("c", int.class),
                new Declaration("d", int.class)
        };

        List<Object> vars = Arrays.asList(1, 2, 3, -1);

        MVEL mvel = new MVEL();
        Evaluator<List<Object>, Void, Integer> evaluator = mvel.compileListBlock("a = 4; b = 5; c = 6; return d = a + b + c;", Integer.class, getImports(), types);
        assertThat(evaluator.eval(vars)).isEqualTo(15);

        assertThat(vars.get(0)).isEqualTo(4);
        assertThat(vars.get(1)).isEqualTo(5);
        assertThat(vars.get(2)).isEqualTo(6);
        assertThat(vars.get(3)).isEqualTo(15);
    }

    @Test
    void testRootObjectWithMapEvaluator() {
        Foo foo1 = new Foo();
        foo1.setName("xxx");

        Foo foo2 = new Foo();
        foo2.setName("xxx");

        Map<String, Foo> foos = new HashMap<>();
        foos.put("foo1", foo1);
        foos.put("foo2", foo2);

        CompilerParameters<ContextWithInts, Void, Integer> evalInfo = MVEL.<ContextWithInts>pojo(ContextWithInts.class, Declaration.of("a", int.class),
                                                                                                 Declaration.of("b", int.class))
                .<Integer>out(Integer.class)
                .block("a = 4; b = 5; int c = 6; int d = a + b + c; return d;")
                .imports(getImports()).classManager(new ClassManager())
                .build();

//        RootObjectValues evalValues = RootObjectValuesBuilder.create()
//                                                             .imports(getImports())
//                                                             .expression("foo1.getName() + foo2.getName()")
//                                                             .rootClass(Map.class)
//                                                             .rootGenerics("<String, Foo>")
//                                                             .vars("foo1", "foo2")
//                                                             .outClass(String.class)
//                                                             .build();
//
//        MVEL mvel = new MVEL();
//        RootObjectEvaluator<Map<String, Foo>, String> evaluator = mvel.compileRootObjectEvaluator(evalValues);
//
//        assertThat(evaluator.eval(foos)).isEqualTo("xxxyyy");
    }

    public static class TextClass<T> {

    }

    @Test
    void testPojoEvalutorInputs() {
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
    void testPojoContextCamelCaseEvaluator() {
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
    void testPojoContextRecordEvaluator() {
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
    void testPojoContextRecordEvaluatorWithGenerics() {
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
    void testPojoContextMixed() {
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

    @Test
    void testPojoEvaluatorReturns() {
//        ContextWithInts context = new ContextWithInts(1, 2, 3, -4);
//
//
//        MVEL mvel = new MVEL();
//        PojoEvaluator<ContextWithInts, Integer> evaluator = mvel.compilePojoEvaluator("a = 4; b = 5; c = 6; d = a + b + c;",
//                                                                                      ContextWithInts.class, Integer.class,
//                                                                                      "a", "d");
//        assertThat((int) evaluator.eval(context)).isEqualTo(15);
//
//        assertThat(context.getA()).isEqualTo(4); // updated
//        assertThat(context.getB()).isEqualTo(2); // not updated
//        assertThat(context.getC()).isEqualTo(3); // not updated
//        assertThat(context.getD()).isEqualTo(15); // updated
    }


    @Test
    void testListContainsMethodCall() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Boolean> evaluator = mvel.compileMapExpression(
                "list.contains(\"hello\")", Boolean.class, getImports(), types);

        assertThat(evaluator.eval(Map.of("list", List.of("hello", "world")))).isTrue();
        assertThat(evaluator.eval(Map.of("list", List.of("foo", "bar")))).isFalse();
    }

    @Test
    void testStringMatchesMethodCall() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("s", Type.type(String.class));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Boolean> evaluator = mvel.compileMapExpression(
                "s.matches(\"[a-z]+\")", Boolean.class, getImports(), types);

        assertThat(evaluator.eval(Map.of("s", "hello"))).isTrue();
        assertThat(evaluator.eval(Map.of("s", "HELLO"))).isFalse();
    }

    @Test
    void testContainsInBlockStatement() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("names", Type.type(List.class, "<String>"));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, String> evaluator = mvel.compileMapBlock(
                "if (names.contains(\"Alice\")) { return \"found\"; } else { return \"missing\"; }",
                String.class, getImports(), types);

        assertThat(evaluator.eval(Map.of("names", List.of("Alice", "Bob")))).isEqualTo("found");
        assertThat(evaluator.eval(Map.of("names", List.of("Bob", "Charlie")))).isEqualTo("missing");
    }

    @Test
    void testInfixContainsOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));
        types.put("item", Type.type(String.class));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("list contains item")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "b"))).isTrue();
        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "z"))).isFalse();
    }

    @Test
    void testUnregisteredOperatorError() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        try {
            MVEL.<Object>map(Declaration.from(types))
                .<Boolean>out(Boolean.class)
                .expression("a foo b")
                .imports(getImports())
                .compile();
            org.assertj.core.api.Assertions.fail("Expected exception for unregistered operator");
        } catch (Exception e) {
            assertThat(e.getMessage()).contains("Unknown operator 'foo'");
        }
    }

    @Test
    void testParameterizedInfixOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a strsim(0.5) b")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void testMultiArgInfixOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a multisim(0.5, \"exact\") b")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestMultiArgStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(0.0);
    }

    @Test
    void testInstanceOperatorPerCall() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a isim(0.5) b")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestInstanceStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void testInstanceOperatorWithVariableArg() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));
        types.put("threshold", Type.type(double.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a isim(threshold) b")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestInstanceStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO", "threshold", 0.5))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world", "threshold", 0.5))).isEqualTo(0.0);
    }

    @Test
    void testImperfectNamedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));
        types.put("item", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("list ~contains item")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestContainsOperator.class)
                    .addOperator(org.mvel3.operator.TestFuzzyContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "b"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "z"))).isEqualTo(0.0);
    }

    @Test
    void testImperfectSymbolicOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a ~==(0.5) b")
                    .imports(getImports())
                    .addOperator(org.mvel3.operator.TestFuzzyEqualsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void testManagedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        org.mvel3.operator.OperatorRegistry registry = new org.mvel3.operator.OperatorRegistry();
        registry.register(org.mvel3.operator.TestManagedStrsimOperator.class);
        registry.registerInstance("msim", new org.mvel3.operator.TestManagedStrsimOperator("exact"));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a msim(0.5) b")
                    .imports(getImports())
                    .operatorRegistry(registry)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(0.0);
    }

    public static Set<String> getImports() {

        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(org.mvel3.Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());

        return imports;
    }
}
