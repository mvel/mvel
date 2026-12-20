package org.mvel3.internal;

import org.junit.jupiter.api.Test;
import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Lifecycle;
import org.mvel3.operator.OperatorDescriptor;
import org.mvel3.operator.OperatorRegistry;
import org.mvel3.operator.Right;
import org.mvel3.test.res.operators.InstanceStrsimOperator;

import java.util.Collection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OperatorRegistryTest {

    @InfixOperator("contains")
    public static class TestContainsOperator {
        public static boolean contains(@Left Collection<?> c, @Right Object e) {
            return c.contains(e);
        }
    }

    @InfixOperator(value = "contains", imperfect = true)
    public static class TestFuzzyContainsOperator {
        public static double contains(@Left Collection<?> c, @Right Object e) {
            return c.contains(e) ? 1.0 : 0.0;
        }
    }

    @InfixOperator("strsim")
    public static class TestStrsimOperator {
        public static double strsim(@Left String a, @Right String b, @Arg double threshold) {
            return a.equals(b) ? 1.0 : 0.0;
        }
    }

    public static class NotAnnotated {
        public static boolean foo(@Left String a, @Right String b) {
            return true;
        }
    }

    @InfixOperator("broken")
    public static class NoLeftRight {
        public static boolean broken(String a, String b) {
            return true;
        }
    }

    @Test
    void testRegisterStaticOperator() {
        OperatorRegistry registry = new OperatorRegistry();
        registry.register(TestContainsOperator.class);
        OperatorDescriptor desc = registry.get("contains");
        assertThat(desc).isNotNull();
        assertThat(desc.isStatic()).isTrue();
        assertThat(desc.methodName()).isEqualTo("contains");
        assertThat(desc.name()).isEqualTo("contains");
        assertThat(desc.declaringClass()).isEqualTo(TestContainsOperator.class);
        assertThat(desc.leftParamIndex()).isEqualTo(0);
        assertThat(desc.rightParamIndex()).isEqualTo(1);
        assertThat(desc.argParamIndices()).isEmpty();
        assertThat(desc.lifecycle()).isEqualTo(Lifecycle.AUTO);
        assertThat(desc.imperfect()).isFalse();
    }

    @Test
    void testRegisterImperfectVariant() {
        OperatorRegistry registry = new OperatorRegistry();
        registry.register(TestContainsOperator.class);
        registry.register(TestFuzzyContainsOperator.class);

        assertThat(registry.get("contains")).isNotNull();
        assertThat(registry.get("contains").imperfect()).isFalse();

        assertThat(registry.getImperfect("contains")).isNotNull();
        assertThat(registry.getImperfect("contains").imperfect()).isTrue();
        assertThat(registry.getImperfect("contains").declaringClass()).isEqualTo(TestFuzzyContainsOperator.class);
    }

    @Test
    void testOperatorWithArgParameter() {
        OperatorRegistry registry = new OperatorRegistry();
        registry.register(TestStrsimOperator.class);
        OperatorDescriptor desc = registry.get("strsim");
        assertThat(desc).isNotNull();
        assertThat(desc.argParamIndices()).containsExactly(2);
        assertThat(desc.leftParamIndex()).isEqualTo(0);
        assertThat(desc.rightParamIndex()).isEqualTo(1);
    }

    @Test
    void testMissingAnnotationThrows() {
        OperatorRegistry registry = new OperatorRegistry();
        assertThatThrownBy(() -> registry.register(NotAnnotated.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not annotated with @InfixOperator");
    }

    @Test
    void testMissingLeftRightThrows() {
        OperatorRegistry registry = new OperatorRegistry();
        assertThatThrownBy(() -> registry.register(NoLeftRight.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No public method with @Left and @Right");
    }

    @Test
    void testDuplicateOperatorThrows() {
        OperatorRegistry registry = new OperatorRegistry();
        registry.register(TestContainsOperator.class);
        assertThatThrownBy(() -> registry.register(TestContainsOperator.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate")
                .hasMessageContaining("contains");
    }

    @Test
    void testUnregisteredOperatorReturnsNull() {
        OperatorRegistry registry = new OperatorRegistry();
        assertThat(registry.get("nonexistent")).isNull();
        assertThat(registry.getImperfect("nonexistent")).isNull();
    }

    @Test
    void testRegisterInstanceOperator() {
        OperatorRegistry registry = new OperatorRegistry();
        registry.register(InstanceStrsimOperator.class);
        OperatorDescriptor desc = registry.get("isim");
        assertThat(desc).isNotNull();
        assertThat(desc.isStatic()).isFalse();
        assertThat(desc.isInstance()).isTrue();
        assertThat(desc.constructorArgIndices()).containsExactly(0);
        assertThat(desc.argParamIndices()).isEmpty();
        assertThat(desc.leftParamIndex()).isEqualTo(0);
        assertThat(desc.rightParamIndex()).isEqualTo(1);
    }

    @Test
    void testIsEmpty() {
        OperatorRegistry registry = new OperatorRegistry();
        assertThat(registry.isEmpty()).isTrue();
        registry.register(TestContainsOperator.class);
        assertThat(registry.isEmpty()).isFalse();
    }
}
