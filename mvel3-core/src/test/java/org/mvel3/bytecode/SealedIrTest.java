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
 * Sealed classes and interfaces (Java 17) should compile directly in the bytecode backend.
 * The {@code PermittedSubclasses} class file attribute lists the allowed subtypes, and the
 * {@code sealed} / {@code non-sealed} modifiers have no JVM flag — they are source-level only.
 */
class SealedIrTest {

    @Test
    void aSealedInterfaceWithFinalImplementationsCompilesAndRuns() {
        String program = "sealed interface Severity permits Low, High {}"
                         + " final class Low implements Severity {}"
                         + " final class High implements Severity {}"
                         + " Severity s = new High(); return s instanceof High ? 1 : 0;";
        assertThat(DepotRun.direct(program)).as("straight to bytecode").isEqualTo("1 Integer");
    }

    @Test
    void aSealedClassWithFinalSubclassesCompilesAndRuns() {
        String program = "sealed class Priority permits Urgent, Routine {}"
                         + " final class Urgent extends Priority {}"
                         + " final class Routine extends Priority {}"
                         + " Priority p = new Urgent(); return p instanceof Urgent ? 1 : 0;";
        assertThat(DepotRun.direct(program)).as("straight to bytecode").isEqualTo("1 Integer");
    }

    @Test
    void aNonSealedSubclassIsAccepted() {
        String program = "sealed interface Risk permits Known, Unknown {}"
                         + " final class Known implements Risk {}"
                         + " non-sealed class Unknown implements Risk {}"
                         + " Risk r = new Unknown(); return r instanceof Unknown ? 1 : 0;";
        assertThat(DepotRun.direct(program)).as("straight to bytecode").isEqualTo("1 Integer");
    }

    @Test
    void theBytecodeBackendCompilesWhatJavacDeclinesForLocalSealedTypes() {
        String program = "sealed interface Severity permits Low, High {}"
                         + " final class Low implements Severity {}"
                         + " final class High implements Severity {}"
                         + " Severity s = new Low(); return s instanceof Low ? 1 : 0;";
        assertThat(DepotRun.withJavac(program)).as("javac declines local sealed types").isEqualTo(DepotRun.INVALID);
        assertThat(DepotRun.direct(program)).as("straight to bytecode").isEqualTo("1 Integer");
    }
}
