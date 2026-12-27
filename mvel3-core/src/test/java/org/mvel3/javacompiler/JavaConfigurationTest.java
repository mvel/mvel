package org.mvel3.javacompiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which Java the generated classes are compiled as. It decides whether a rule may use a switch with arrows. */
class JavaConfigurationTest {

    @ParameterizedTest
    @CsvSource({
            "1.8.0_402, 1.8",
            "11.0.22,   11",
            "17,        17",
            "17.0.9,    17",
            "21.0.2,    21",
            "22-ea,     22",
            "21,        21"})
    void theLevelIsThatOfTheRunningJava(String javaVersion, String level) {
        assertThat(JavaConfiguration.findJavaVersion(javaVersion)).isEqualTo(level);
    }

    @Test
    void aJavaNewerThanMvelKnowsIsUsedLikeTheNewestItKnows() {
        assertThat(JavaConfiguration.findJavaVersion("25.0.1")).isEqualTo("23");
        assertThat(JavaConfiguration.findJavaVersion("99")).isEqualTo("23");
    }

    @Test
    void aSwitchWithArrowsCanBeCompiledOnEverySupportedJava() {
        assertThat(Integer.parseInt(JavaConfiguration.findJavaVersion())).isGreaterThanOrEqualTo(17);
    }
}
