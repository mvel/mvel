package org.mvel3.api;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.Address;
import org.mvel3.Bar;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.Person;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MapContextTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @Test
    void mapEvaluator() {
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
    void mapEvaluatorWithGenerics() {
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
    void mapEvaluatorReturns() {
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

    @Test
    void mapEvaluatorInputs() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(int.class));
        types.put("b", Type.type(int.class));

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
    void mapPostfixIncrement() {
        Map<String, Type<?>> types = Map.of("count", Type.type(int.class));
        Map<String, Object> vars = new HashMap<>(Map.of("count", 0));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                mvel.compileMapBlock("count++;\nreturn null;", Object.class, getImports(), types);
        evaluator.eval(vars);

        assertThat(vars.get("count")).isEqualTo(1);
    }

    @Test
    void mapPrefixIncrement() {
        Map<String, Type<?>> types = Map.of("count", Type.type(int.class));
        Map<String, Object> vars = new HashMap<>(Map.of("count", 0));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                mvel.compileMapBlock("++count;\nreturn null;", Object.class, getImports(), types);
        evaluator.eval(vars);

        assertThat(vars.get("count")).isEqualTo(1);
    }

    @Test
    void mapPostfixIncrementReturn() {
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
    void mapPrefixIncrementReturn() {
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
    void containsInBlockStatement() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("names", Type.type(List.class, "<String>"));

        MVEL mvel = new MVEL();
        Evaluator<Map<String, Object>, Void, String> evaluator = mvel.compileMapBlock(
                "if (names.contains(\"Alice\")) { return \"found\"; } else { return \"missing\"; }",
                String.class, getImports(), types);

        assertThat(evaluator.eval(Map.of("names", List.of("Alice", "Bob")))).isEqualTo("found");
        assertThat(evaluator.eval(Map.of("names", List.of("Bob", "Charlie")))).isEqualTo("missing");
    }


    static Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
        return imports;
    }
}
