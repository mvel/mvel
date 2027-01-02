/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.bytecode;

import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mvel3.javacompiler.JavaConfiguration;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Java has corners: what {@code c ? 'a' : 0} is, when {@code finally} runs, which overload a boxed number picks.
 * The bytecode backend has to turn every one of them the way javac does. The programs are in text files, one on
 * a line, so that a corner is added by writing it down:
 *
 * <ul>
 * <li>{@code same-as-javac.txt}: programs and their outcome, the same from both compilers;</li>
 * <li>{@code left-to-javac.txt}: valid programs the backend does not compile yet, but must not get wrong either. One
 *     that it learns moves to the first file. It can learn one without a change here: the symbol solver is developed
 *     in another repository, and the backend compiles more as it knows more types;</li>
 * <li>{@code not-valid.txt}: programs javac rejects. The backend must not accept them, because nobody would then
 *     tell the author of the mistake.</li>
 * </ul>
 */
// A program that does not end fails, instead of holding up the build.
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class SameAsJavacTest {

    static Stream<Arguments> sameAsJavac() {
        return programs("same-as-javac.txt");
    }

    static Stream<Arguments> leftToJavac() {
        return programs("left-to-javac.txt");
    }

    static Stream<String> notValid() {
        return lines("not-valid.txt");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sameAsJavac")
    void aProgramMeansTheSameCompiledStraightToBytecode(String program, String outcome) {
        assertThat(DepotRun.withJavac(program)).as("with javac").isEqualTo(outcome);
        assertThat(DepotRun.direct(program)).as("straight to bytecode").isEqualTo(outcome);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("leftToJavac")
    void aProgramTheBackendDoesNotCompileYetIsLeftToJavac(String program, String outcome) {
        assertThat(DepotRun.withJavac(program)).as("with javac").isEqualTo(outcome);
        String direct = DepotRun.direct(program);
        if (!direct.startsWith(DepotRun.DECLINED)) {
            assertThat(direct).as("straight to bytecode").isEqualTo(outcome);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notValid")
    void aProgramThatIsNotValidIsNotAccepted(String program) {
        assertThat(DepotRun.compiled(program, DirectBytecode.Mode.OFF)).as("with javac").isEqualTo(DepotRun.INVALID);
        // Some of them are refused before it comes to the backend.
        assertThat(DepotRun.compiled(program, DirectBytecode.Mode.REQUIRE)).as("straight to bytecode")
                .matches(outcome -> outcome.startsWith(DepotRun.DECLINED) || outcome.equals(DepotRun.INVALID));
    }

    /** Java 21 brought these. Javac takes them only where Java has them; the backend may compile some already. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiterString = "==>", value = {
            "Zone c = Zone.RED; switch (c) { case Zone.RED: return 1; } return 2; ==> 1 Integer",
            "Object c = sku; return switch (c) { case String s -> s; default -> 1; }; ==> str String",
            "Object c = sku; return switch (c) { case String s when s.isEmpty() -> 1; default -> 2; }; ==> 2 Integer",
            "record P(int x) { } Object o = new P(5); return o instanceof P(int x) ? x : 0; ==> 5 Integer",
            "record P(int x) { } Object o = new P(5); return o instanceof P(var x) ? x : 0; ==> 5 Integer"})
    void aProgramInTheJavaOfLaterIsValidWhereJavaHasIt(String program, String outcome) {
        boolean isKnown = Integer.parseInt(JavaConfiguration.findJavaVersion()) >= 21;
        assertThat(DepotRun.withJavac(program)).as("with javac").isEqualTo(isKnown ? outcome : DepotRun.INVALID);
        String direct = DepotRun.direct(program);
        if (!direct.startsWith(DepotRun.DECLINED)) {
            assertThat(direct).as("straight to bytecode").isEqualTo(outcome);
        }
    }

    private static Stream<Arguments> programs(String file) {
        return lines(file).map(line -> {
            int arrow = line.lastIndexOf(" ==> ");
            return Arguments.of(line.substring(0, arrow), line.substring(arrow + 5));
        });
    }

    private static Stream<String> lines(String file) {
        try (InputStream in = SameAsJavacTest.class.getResourceAsStream(file);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<String> lines = reader.lines().filter(line -> !line.isBlank() && !line.startsWith("#")).collect(Collectors.toList());
            return lines.stream();
        } catch (IOException e) {
            throw new IllegalStateException(file, e);
        }
    }
}
