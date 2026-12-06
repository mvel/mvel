package org.mvel3.api;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.Bar;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ListContextTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @Test
    void listEvaluator() {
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
    void listEvaluatorWithGenerics() {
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
    void listEvaluatorReturns() {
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
