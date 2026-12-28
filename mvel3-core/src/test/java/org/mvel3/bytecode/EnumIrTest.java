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
 * Local enum declarations are declined by the bytecode backend because ClassManager cannot load
 * them by the name the evaluator references. The enum IR infrastructure (Enums.java) exists for
 * file-mode compilation, where enums are top-level classes loaded from files.
 *
 * <p>These tests verify that local enums fall back to javac correctly in expression mode.
 */
class EnumIrTest {

    @Test
    void aLocalEnumIsDecliedByTheBackendAndCompiledByJavac() {
        assertThat(DepotRun.withJavac("enum Triage { RED, YELLOW, GREEN } return 1;")).isEqualTo("1 Integer");
        String direct = DepotRun.direct("enum Triage { RED, YELLOW, GREEN } return 1;");
        assertThat(direct).startsWith(DepotRun.DECLINED);
    }

    @Test
    void aLocalEnumWithAccessIsCompiledByJavacAndProducesCorrectResults() {
        assertThat(DepotRun.withJavac("enum Triage { RED, YELLOW, GREEN } return Triage.GREEN.ordinal();")).isEqualTo("2 Integer");
    }
}
