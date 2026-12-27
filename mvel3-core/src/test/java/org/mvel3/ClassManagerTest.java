package org.mvel3;

import org.junit.jupiter.api.Test;
import org.mvel3.javacompiler.KieMemoryCompiler;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ClassManagerTest {

    private static final String NAME = "org.mvel3.ClassManagerTestRule";

    private final ClassManager classManager = new ClassManager();

    @Test
    void aClassThatIsDefinedAgainIsTheOneFoundUnderItsName() {
        Map<String, byte[]> one = compile(NAME, "return 1;");
        Map<String, byte[]> two = compile(NAME, "return 2;");

        classManager.define(one);
        classManager.define(two);
        assertThat(eval(NAME)).isEqualTo(2);

        classManager.define(one);
        assertThat(eval(NAME)).isEqualTo(1);
    }

    @Test
    void equalCodeUnderAnotherNameIsFoundUnderThatNameToo() {
        classManager.define(compile(NAME, "return 1;"));
        classManager.define(compile(NAME + "2", "return 1;"));

        assertThat(eval(NAME + "2")).isEqualTo(1);
        assertThat(classManager.<Object>getClass(NAME + "2")).isSameAs(classManager.getClass(NAME));
    }

    @Test
    void rulesThatDifferOnlyInsideALambdaAreTwoClasses() {
        String body = "return java.util.stream.Stream.of(1, 2, 3).filter(x -> x > %d).toList();";
        classManager.define(compile(NAME, body.formatted(1)));
        assertThat(eval(NAME)).isEqualTo(List.of(2, 3));

        classManager.define(compile(NAME, body.formatted(2)));
        assertThat(eval(NAME)).isEqualTo(List.of(3));
    }

    @Test
    void aClassCanComeWithAnonymousClassesAndClassesOfTheCompiler() {
        classManager.define(compile(NAME, """
                java.util.Comparator<String> c = new java.util.Comparator<String>() {
                    public int compare(String a, String b) { return b.compareTo(a); }
                };
                switch (java.time.DayOfWeek.MONDAY) {
                    case MONDAY: return c.compare("a", "b");
                    default: return 0;
                }"""));

        assertThat(eval(NAME)).isEqualTo(1);
    }

    @Test
    void rulesThatDifferOnlyInsideAnAnonymousClassAreTwoClasses() {
        String body = "return new java.util.function.Supplier<Integer>() { public Integer get() { return %d; } }.get();";
        classManager.define(compile(NAME, body.formatted(1)));
        assertThat(eval(NAME)).isEqualTo(1);

        classManager.define(compile(NAME, body.formatted(2)));
        assertThat(eval(NAME)).isEqualTo(2);
    }

    @Test
    void discardedClassesCanBeDefinedAnew() {
        Map<String, byte[]> one = compile(NAME, "return new Object() { int get() { return 1; } }.get();");
        classManager.define(one);
        classManager.discard(one);
        assertThat(classManager.getClasses()).isEmpty();

        classManager.define(compile(NAME, "return 2;"));
        assertThat(eval(NAME)).isEqualTo(2);
    }

    private static Map<String, byte[]> compile(String name, String body) {
        String source = "package org.mvel3; public class " + name.substring(name.lastIndexOf('.') + 1)
                        + " { public static Object eval() { " + body + " } }";
        return KieMemoryCompiler.compileNoLoad(Map.of(name, source), ClassManagerTest.class.getClassLoader(), null);
    }

    private Object eval(String name) {
        try {
            return classManager.getClass(name).getMethod("eval").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
