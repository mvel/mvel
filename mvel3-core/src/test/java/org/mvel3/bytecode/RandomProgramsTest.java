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

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compiles made-up programs with javac and straight to bytecode, and compares what they do. The programs are the
 * same in every run. For a longer search, say how many and where to begin:
 *
 * <pre>mvn test -pl mvel3-core -Dtest=RandomProgramsTest -Dmvel3.bytecode.random.programs=5000 -Dmvel3.bytecode.random.seed=1000</pre>
 *
 * <p>A program that fails here is worth a line in {@code same-as-javac.txt} or {@code not-valid.txt}, once it is
 * cut down to what matters.
 */
class RandomProgramsTest {

    private static final int PROGRAMS = Integer.getInteger("mvel3.bytecode.random.programs", 100);
    private static final long FIRST_SEED = Long.getLong("mvel3.bytecode.random.seed", 1L);

    @Test
    void aMadeUpProgramDoesTheSameCompiledStraightToBytecode() {
        int compared = 0;
        int leftToJavac = 0;
        for (long seed = FIRST_SEED; seed < FIRST_SEED + PROGRAMS; seed++) {
            String program = RandomPrograms.program(seed);
            String withJavac;
            try {
                withJavac = DepotRun.withJavac(program);
            } catch (RuntimeException | AssertionError | StackOverflowError e) {
                continue; // it did not get as far as either compiler
            }
            String direct = DepotRun.direct(program);

            if (withJavac.equals(DepotRun.INVALID)) {
                assertThat(direct).as("not valid, seed %d: %s", seed, program)
                                  .matches(result -> result.equals(DepotRun.INVALID) || result.startsWith(DepotRun.DECLINED), "is refused as well");
            } else if (direct.startsWith(DepotRun.DECLINED)) {
                leftToJavac++;
            } else {
                assertThat(direct).as("seed %d: %s", seed, program).isEqualTo(withJavac);
                compared++;
            }
        }
        // or the test would pass without having looked at anything
        assertThat(compared).as("programs compared").isGreaterThan(PROGRAMS / 3);
        assertThat(leftToJavac).as("valid programs left to javac").isLessThan(1 + PROGRAMS / 10);
        System.out.printf("%d made-up programs: %d compared, %d left to javac%n", PROGRAMS, compared, leftToJavac);
    }
}
