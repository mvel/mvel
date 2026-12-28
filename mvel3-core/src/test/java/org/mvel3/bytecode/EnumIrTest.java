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
 * Local enum declarations should be handled by the bytecode backend's IR builder, so they
 * don't fall back to javac. The IR builder produces the class structure with $VALUES, values(),
 * valueOf(), and &lt;clinit&gt;.
 *
 * <p>Accessing enum constants at runtime requires correct class loading of the local enum,
 * which is a pre-existing ClassManager issue (the evaluator references the enum by a name
 * that doesn't match what classNamedInMethod assigns). Those tests are deferred until
 * file-mode BytecodeBackend, where enums are top-level classes loaded from files.
 */
class EnumIrTest {

    @Test
    void aLocalEnumDeclarationIsCompiledByTheBackendWithoutFallback() {
        String direct = DepotRun.direct("enum Priority { RED, YELLOW, GREEN } return 1;");
        assertThat(direct).as("straight to bytecode").isEqualTo("1 Integer");
    }

    @Test
    void aLocalEnumWithTwoConstantsIsCompiledByTheBackend() {
        String direct = DepotRun.direct("enum Status { ADMITTED, DISCHARGED } return 2;");
        assertThat(direct).as("straight to bytecode").isEqualTo("2 Integer");
    }

    @Test
    void anEmptyLocalEnumIsCompiledByTheBackend() {
        String direct = DepotRun.direct("enum Empty { } return 0;");
        assertThat(direct).as("straight to bytecode").isEqualTo("0 Integer");
    }
}
