package org.mvel3.tck;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Foo;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;

class MutationBlockTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compactWithReturnsSameObject(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "MVEL compact-with/modify/with syntax");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = eval(mode, "foo{name = \"alice\"}", vars);
        assertThat(result).isSameAs(foo);
        assertThat(foo.getName()).isEqualTo("alice");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compactWithMultipleProperties(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "MVEL compact-with/modify/with syntax");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = eval(mode, "foo{name = \"bob\", countTest = 42}", vars);
        assertThat(foo.getName()).isEqualTo("bob");
        assertThat(foo.getCountTest()).isEqualTo(42);
        assertThat(result).isSameAs(foo);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void modifyExecutesBodyStatements(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "MVEL compact-with/modify/with syntax");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, 
                "{ modify (foo) { foo.setName(\"carol\"); foo.setCountTest(99); } }", vars);
        assertThat(foo.getName()).isEqualTo("carol");
        assertThat(foo.getCountTest()).isEqualTo(99);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withExecutesBodyStatements(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "statement blocks");
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, 
                "{ with (foo) { foo.setName(\"dave\"); foo.setCountTest(77); } }", vars);
        assertThat(foo.getName()).isEqualTo("dave");
        assertThat(foo.getCountTest()).isEqualTo(77);
    }
}
