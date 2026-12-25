package org.mvel3.units;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class FunctionCombinatorTest {

    @Test
    void function1AndThenComposesForward() {
        Function1<String, Integer> length = String::length;
        Function1<String, String> lengthThenToString = length.andThen(Object::toString);
        assertThat(lengthThenToString.apply("hello")).isEqualTo("5");
    }

    @Test
    void function1ComposeComposesBackward() {
        Function1<Integer, String> toString = Object::toString;
        Function1<String, String> lengthThenToString = toString.compose(String::length);
        assertThat(lengthThenToString.apply("hello")).isEqualTo("5");
    }

    @Test
    void function2AndThenComposesForward() {
        Function2<String, Integer, String> repeat = (s, n) -> s.repeat(n);
        Function2<String, Integer, Integer> repeatThenLength = repeat.andThen(String::length);
        assertThat(repeatThenLength.apply("ab", 3)).isEqualTo(6);
    }

    @Test
    void function3AndThenExpandsLambdaParams() {
        Function3<Integer, Integer, Integer, Integer> sum3 = (a, b, c) -> a + b + c;
        Function3<Integer, Integer, Integer, String> sum3ToString = sum3.andThen(Object::toString);
        assertThat(sum3ToString.apply(1, 2, 3)).isEqualTo("6");
    }
}
