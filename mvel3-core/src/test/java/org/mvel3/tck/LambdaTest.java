package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mvel3.MVEL;
import org.mvel3.MVELCompilationException;
import org.mvel3.test.res.Foo;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.mvel3.Type;
import org.mvel3.test.res.Person;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LambdaTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaStreamMap(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map(x -> x.toUpperCase()).toList()",
                   Map.of("list", List.of("hello", "world")),
                   List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaWithParenthesizedParam(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map((x) -> x.toUpperCase()).toList()",
                   Map.of("list", List.of("hello", "world")),
                   List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaCapturingOuterVariable(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map(x -> prefix + x).toList()",
                   Map.of("list", List.of("a", "b", "c"), "prefix", "item_"),
                   List.of("item_a", "item_b", "item_c"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaStreamFilter(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().filter(x -> x > 3).toList()",
                   Map.of("list", List.of(1, 2, 3, 4, 5)),
                   List.of(4, 5));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaStreamFilterAndMap(ExecutionMode mode) {
        assertEvalLambda(mode, "names.stream().filter(n -> n.length() > 3).map(n -> n.toUpperCase()).toList()",
                   Map.of("names", List.of("alice", "bob", "charlie")),
                   List.of("ALICE", "CHARLIE"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaMultiParamReduce(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().reduce(0, (a, b) -> a + b)",
                   Map.of("list", List.of(1, 2, 3, 4, 5)),
                   15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaForEachSideEffect(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        eval(mode, 
                "list.forEach(x -> result.add(x.toUpperCase()))", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaShadowsOuterVariable(ExecutionMode mode) {
        assertEvalLambda(mode, "list.stream().map(x -> x.toUpperCase()).toList()",
                   Map.of("x", "outer", "list", List.of("inner")),
                   List.of("INNER"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithReturn(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 3, 4));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaIfElseReturn(ExecutionMode mode) {
        assertThat(eval(mode, 
                "list.stream().map(x -> { if (x > 0) { return x; } else { return -x; } }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, -1, 2, 5)))))
                .isEqualTo(List.of(3, 1, 2, 5));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaIfWithoutElseFallThrough(ExecutionMode mode) {
        assertThat(eval(mode, 
                "list.stream().map(x -> { if (x > 0) { return x; } return -x; }).toList()",
                new HashMap<>(Map.of("list", List.of(-3, 2)))))
                .isEqualTo(List.of(3, 2));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnDoesNotLeakFromInnerLambda(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(x -> { return x * 2; }).map(x -> { return x + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultipleStatements(ExecutionMode mode) {
        assertThat(eval(mode, 
                "list.stream().map(x -> { y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaLocalVarDeclaration(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(x -> { int y = x * 2; return y + 1; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(3, 5, 7));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaReturnVoid(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        eval(mode, 
                "list.forEach(x -> { result.add(x.toUpperCase()); return; })", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("A", "B", "C"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithFilterAndReturn(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().filter(x -> { return x > 2; }).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4)))))
                .isEqualTo(List.of(30, 40));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultiParamReduce(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().reduce(0, (a, b) -> { return a + b; })",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaParamMutation(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(x -> { x = x + 10; return x; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(11, 12, 13));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedExpressionAndBlockBodyLambdas(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().filter(x -> x > 1).map(x -> { return x * 10; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(20, 30));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodySideEffectsThenReturn(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b"));
        vars.put("log", new java.util.ArrayList<>());
        eval(mode, 
                "list.forEach(x -> { log.add(x); log.add(x.toUpperCase()); })", vars);
        assertThat(vars.get("log")).isEqualTo(List.of("a", "A", "b", "B"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unboundMethodReference(ExecutionMode mode) {
        assertThat(eval(mode,
                        "list.stream().map(String::toUpperCase).toList()",
                        new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void boundMethodReference(ExecutionMode mode) {

        Foo foo = new Foo();
        foo.setName("test");
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("foo", foo);
        assertThat(eval(mode, 
                "list.stream().map(foo::toUC).toList()", vars))
                .isEqualTo(List.of("A", "B", "C"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void staticMethodReference(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(Integer::parseInt).toList()",
                new HashMap<>(Map.of("list", List.of("1", "2", "3")))))
                .isEqualTo(List.of(1, 2, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceWithFilter(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("hello", "", "world", ""));
        assertThat(eval(mode,
                        "list.stream().filter(s -> s.length() > 0).map(String::toUpperCase).toList()", vars))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceChained(ExecutionMode mode) {
        assertThat(eval(mode,
                        "list.stream().map(String::trim).map(String::toUpperCase).toList()",
                        new HashMap<>(Map.of("list", List.of(" hello ", " world ")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceForEach(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("result", new java.util.ArrayList<>());
        eval(mode, "list.forEach(result::add)", vars);
        assertThat(vars.get("result")).isEqualTo(List.of("a", "b", "c"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void capturedVariableLiveReference(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        vars.put("list", List.of(1, 2, 3));
        assertThat(eval(mode, 
                "list.stream().map(n -> n + x).toList()", vars))
                .isEqualTo(List.of(11, 12, 13));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nestedBlockLambdasWithCapture(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(x -> { int doubled = x * 2; return doubled + offset; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3), "offset", 100))))
                .isEqualTo(List.of(102, 104, 106));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaWithMethodRefInChain(ExecutionMode mode) {
        assertThat(eval(mode,
                        "list.stream().map(x -> { return x + suffix; }).map(String::toUpperCase).toList()",
                        new HashMap<>(Map.of("list", List.of("hello", "world"), "suffix", "!"))))
                .isEqualTo(List.of("HELLO!", "WORLD!"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deeplyNestedIfElseInLambda(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5, 6)));
        assertThat(eval(mode, 
                "list.stream().map(x -> { " +
                "  if (x < 2) { return \"tiny\"; } " +
                "  else { if (x < 4) { return \"small\"; } " +
                "  else { return \"big\"; } } " +
                "}).toList()", vars))
                .isEqualTo(List.of("tiny", "small", "small", "big", "big", "big"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyLambdaMultipleLocalVars(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map(x -> { int a = x + 1; int b = a * 2; return b; }).toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(4, 6, 8));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnFromOuterBlockDoesNotAffectLambda(ExecutionMode mode) {
        assertThat(eval(mode, 
                "{ result = list.stream().map(x -> { return x * 2; }).toList(); return result; }",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(List.of(2, 4, 6));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void returnInFilterBlockDoesNotLeakToMap(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream()" +
                "    .filter(x -> { if (x > 2) { return true; } return false; })" +
                "    .map(x -> { return x * 10; })" +
                "    .toList()",
                new HashMap<>(Map.of("list", List.of(1, 2, 3, 4, 5)))))
                .isEqualTo(List.of(30, 40, 50));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lambdaCaptureMutatedBySiblingLambda(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("list", List.of("a", "b", "c"));
        vars.put("counter", new java.util.concurrent.atomic.AtomicInteger(0));
        eval(mode, 
                "list.forEach(x -> counter.incrementAndGet())", vars);
        assertThat(((java.util.concurrent.atomic.AtomicInteger) vars.get("counter")).get())
                .isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceAndBlockBodyMixed(ExecutionMode mode) {
        assertThat(eval(mode,
                        "list.stream()" +
                        "    .map(String::trim)" +
                        "    .filter(s -> { return s.length() > 0; })" +
                        "    .map(String::toUpperCase)" +
                        "    .toList()",
                        new HashMap<>(Map.of("list", List.of(" hello ", "  ", " world ", "")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockBodyReduceWithAccumulator(ExecutionMode mode) {
        assertThat(eval(mode, 
                "list.stream().reduce(\"\", (acc, x) -> { " +
                "  if (acc.length() > 0) { return acc + \",\" + x; } " +
                "  return x; " +
                "})",
                new HashMap<>(Map.of("list", List.of("a", "b", "c")))))
                .isEqualTo("a,b,c");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaParameter(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map((String x) -> x.toUpperCase()).toList()",
                new HashMap<>(Map.of("list", List.of("hello", "world")))))
                .isEqualTo(List.of("HELLO", "WORLD"));
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaMultipleParams(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().reduce(0, (Integer a, Integer b) -> a + b)",
                new HashMap<>(Map.of("list", List.of(1, 2, 3)))))
                .isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void typedLambdaWithBlockBody(ExecutionMode mode) {

        assertThat(eval(mode, 
                "list.stream().map((String x) -> { return x.length(); }).toList()",
                new HashMap<>(Map.of("list", List.of("hi", "hello", "!")))))
                .isEqualTo(List.of(2, 5, 1));
    }

    // Properties of a lambda's parameter: person.name is getName(), as everywhere else.

    private static final Map<String, Type<?>> STAFF = Map.of("staff", Type.type(List.class, "<" + Person.class.getName() + ">"));

    private static Map<String, Object> staff() {
        Person ann = new Person("Ann");
        ann.setAge(41);
        Person bob = new Person("Bob");
        bob.setAge(7);
        return new HashMap<>(Map.of("staff", List.of(ann, bob)));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyOfALambdaParameter(ExecutionMode mode) {
        assertThat(eval(mode, "staff.stream().map(p -> p.name).toList()", STAFF, staff())).isEqualTo(List.of("Ann", "Bob"));
        assertThat(eval(mode, "staff.stream().mapToInt(p -> p.age).sum()", STAFF, staff())).isEqualTo(48);
        assertThat(eval(mode, "staff.stream().map(p -> { return p.name; }).toList()", STAFF, staff())).isEqualTo(List.of("Ann", "Bob"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyOfALambdaParameter_afterOtherSteps(ExecutionMode mode) {
        assertThat(eval(mode, "staff.stream().filter(p -> p.age > 10).map(p -> p.name).toList()", STAFF, staff())).isEqualTo(List.of("Ann"));
        assertThat(eval(mode, "staff.stream().sorted((a, b) -> a.age - b.age).map(p -> p.name).findFirst().get()", STAFF, staff())).isEqualTo("Bob");
        assertThat(eval(mode, "staff.stream().map(p -> p.name).map(n -> n.length()).toList()", STAFF, staff())).isEqualTo(List.of(3, 3));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyOfALambdaParameter_inForEach(ExecutionMode mode) {
        assertThat(eval(mode, "{ var names = new ArrayList<String>(); staff.forEach(p -> names.add(p.name)); names; }", STAFF, staff()))
                .isEqualTo(List.of("Ann", "Bob"));
    }

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void propertyOfALambdaParameter_changedInForEach(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        eval(mode, "{ staff.forEach(p -> { p.age = p.age + 1; }); }", STAFF, vars);
        eval(mode, "{ staff.forEach(p -> p.age++); }", STAFF, vars);
        assertThat((List<Person>) vars.get("staff")).extracting(Person::getAge).containsExactly(43, 9);

        eval(mode, "{ staff.forEach(p -> ++p.age); }", STAFF, vars);
        eval(mode, "{ staff.forEach(p -> p.age += 10); }", STAFF, vars);
        assertThat((List<Person>) vars.get("staff")).extracting(Person::getAge).containsExactly(54, 20);
        assertThat(eval(mode, "{ staff.stream().map(p -> p.age++).toList(); }", STAFF, vars)).isEqualTo(List.of(54, 20));
        assertThat(eval(mode, "{ staff.stream().map(p -> --p.age).toList(); }", STAFF, vars)).isEqualTo(List.of(54, 20));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void methodReferenceOfANestedType(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("stock", Type.type(Map.class, "<String, Integer>"));
        Map<String, Object> vars = Map.of("stock", new TreeMap<>(Map.of("apples", 3, "pears", 4)));

        assertThat(eval(mode, "stock.entrySet().stream().map(Map.Entry::getKey).toList()", types, new HashMap<>(vars))).isEqualTo(List.of("apples", "pears"));
        assertThat(eval(mode, "stock.entrySet().stream().mapToInt(Map.Entry::getValue).sum()", types, new HashMap<>(vars))).isEqualTo(7);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aReferenceToAConstructor(ExecutionMode mode) {
        assertThat(eval(mode, "{ java.util.function.Function<String, org.mvel3.test.res.Person> hire = org.mvel3.test.res.Person::new; hire.apply(\"Ann\").name; }"))
                .isEqualTo("Ann");
        assertThat(eval(mode, "{ java.util.function.IntFunction<String[]> desks = String[]::new; desks.apply(3).length; }")).isEqualTo(3);
        assertThat(eval(mode, "{ java.util.function.Supplier<ArrayList<String>> team = ArrayList<String>::new; team.get().size(); }")).isEqualTo(0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aLambda_hasTheOtherMethodsOfItsInterface(ExecutionMode mode) {
        assertThat(eval(mode, "{ java.util.Comparator<String> byLength = (a, b) -> a.length() - b.length(); byLength.reversed().compare(\"Bo\", \"Anna\"); }"))
                .isEqualTo(2);
        assertThat(eval(mode, "{ java.util.function.ToLongFunction<String> length = s -> s.length(); length.applyAsLong(\"Anna\"); }")).isEqualTo(4L);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anAnonymousClass(ExecutionMode mode) {
        assertThat(eval(mode, """
                {
                    var staff = new ArrayList<String>(List.of("Bo", "Anna", "Eve"));
                    staff.sort(new java.util.Comparator<String>() {
                        public int compare(String a, String b) { return b.length() - a.length(); }
                    });
                    staff;
                }""")).isEqualTo(List.of("Anna", "Eve", "Bo"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aLambdaWithNothingToDo(ExecutionMode mode) {
        assertThat(eval(mode, "{ Runnable nothing = () -> { }; nothing.run(); \"idle\"; }")).isEqualTo("idle");
        assertThat(eval(mode, "{ var staff = new ArrayList<String>(List.of(\"Bo\", \"Anna\")); staff.forEach(name -> { }); staff; }"))
                .isEqualTo(List.of("Bo", "Anna"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aLambdaThatReturnsALambda(ExecutionMode mode) {
        // the price of a number of items, given the price of one
        assertThat(eval(mode, "{ java.util.function.Function<Integer, java.util.function.Function<Integer, Integer>> price = each -> count -> each * count; price.apply(4).apply(5); }"))
                .isEqualTo(20);
        assertThat(eval(mode, "{ java.util.function.Function<Integer, java.util.function.Function<Integer, Integer>> price = each -> { return count -> { return each * count; }; }; price.apply(4).apply(5); }"))
                .isEqualTo(20);
        assertThat(eval(mode, "{ java.util.function.Supplier<java.util.function.Supplier<Integer>> stock = () -> () -> 5; stock.get().get(); }"))
                .isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aReturnedLambda_isOfTheTypeThatIsDeclared(ExecutionMode mode) {
        // Java code gets it as a Predicate
        assertThat(eval(mode, "{ java.util.function.Function<Integer, java.util.function.Predicate<String>> longerThan = n -> name -> name.length() > n; List.of(\"Bo\", \"Anna\", \"Eve\").stream().filter(longerThan.apply(2)).toList(); }"))
                .isEqualTo(List.of("Anna", "Eve"));
        // it has the other methods of its interface
        assertThat(eval(mode, "{ java.util.function.Function<Integer, java.util.function.Function<Integer, Integer>> price = each -> count -> each * count; price.apply(4).andThen(total -> total + 1).apply(5); }"))
                .isEqualTo(21);
        // the interface can inherit its method, and the declaration can have a wildcard
        assertThat(eval(mode, "{ java.util.function.Function<Integer, java.util.function.UnaryOperator<Integer>> price = each -> count -> each * count; price.apply(4).apply(5); }"))
                .isEqualTo(20);
        assertThat(eval(mode, "{ java.util.function.Supplier<? extends java.util.function.Function<String, Integer>> measure = () -> name -> name.length(); measure.get().apply(\"Anna\"); }"))
                .isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aLambda_outOfACollection(ExecutionMode mode) {
        assertThat(eval(mode, "{ List<java.util.function.Supplier<Integer>> counters = new ArrayList<>(); counters.add(() -> 5); counters.get(0).get(); }"))
                .isEqualTo(5);
        assertThat(eval(mode, "{ var discounts = new java.util.HashMap<String, java.util.function.Function<Integer, Integer>>(); discounts.put(\"staff\", price -> price / 2); discounts.get(\"staff\").apply(8); }"))
                .isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aComparatorOfTheJdk_isCalled(ExecutionMode mode) {
        assertThat(eval(mode, "{ java.util.Comparator<String> byName = java.util.Comparator.naturalOrder(); byName.compare(\"Anna\", \"Bo\") < 0; }"))
                .isEqualTo(true);
    }

    /**
     * What the call returns has to be known: for the property, the operator and the index after it.
     */
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void oneOfTwoLambdas_isPassed(ExecutionMode mode) {
        Map<String, Type<?>> types = Map.of("member", Type.type(boolean.class), "name", Type.type(String.class));
        Map<String, Object> member = Map.of("member", true, "name", "Anna");
        Map<String, Object> guest = Map.of("member", false, "name", "Anna");

        // a guest is not greeted by name
        String greeted = "java.util.Optional.of(name).map(member ? n -> n : n -> \"you\").get().bytes.length";
        assertThat(eval(mode, greeted, types, new HashMap<>(member))).isEqualTo(4);
        assertThat(eval(mode, greeted, types, new HashMap<>(guest))).isEqualTo(3);

        // two tickets, which are cheaper for a member
        String price = "java.util.Optional.of(name).map(member ? n -> new BigDecimal(3) : n -> new BigDecimal(4)).get() * 2";
        assertThat(eval(mode, price, types, new HashMap<>(member))).isEqualTo(new BigDecimal(6));
        assertThat(eval(mode, price, types, new HashMap<>(guest))).isEqualTo(new BigDecimal(8));

        String first = "List.of(name).stream().map(member ? n -> n : n -> \"you\").toList()[0].bytes.length";
        assertThat(eval(mode, first, types, new HashMap<>(member))).isEqualTo(4);
        assertThat(eval(mode, first, types, new HashMap<>(guest))).isEqualTo(3);
    }

    /** The user is told so, and not that a type of the solver did not match another one. */
    @ParameterizedTest
    @ValueSource(strings = {
            "java.util.function.Supplier<Integer> stock = () -> \"five\"; return stock.get();",
            "java.util.function.Supplier<Integer> stock; stock = () -> \"five\"; return stock.get();",
            "return ((java.util.function.Supplier<Integer>) () -> \"five\").get();",
            "java.util.function.Function<Integer, java.util.function.Function<Integer, Integer>> price = each -> count -> \"five\"; return price.apply(1).apply(2);"})
    void aLambdaThatReturnsTheWrongType_isAnErrorOfTheCompiler(String expression) {
        assertThatThrownBy(() -> new MVEL().executeExpression(expression, Set.of("java.util.List"), new HashMap<>()))
                .isInstanceOf(MVELCompilationException.class)
                .hasMessageContaining("bad return type in lambda expression");
    }
}
