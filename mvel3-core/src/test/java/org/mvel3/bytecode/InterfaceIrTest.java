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
 * Local interface declarations should be handled by the bytecode backend's IR builder,
 * so they don't fall back to javac. Interfaces may have abstract methods, default methods,
 * static methods, and static final fields.
 */
class InterfaceIrTest {

    @Test
    void aLocalInterfaceDeclarationIsCompiledByTheBackendWithoutFallback() {
        String direct = DepotRun.direct("interface Treatable { int severity(); } return 1;");
        assertThat(direct).as("straight to bytecode").isEqualTo("1 Integer");
    }

    @Test
    void aLocalInterfaceWithAbstractMethodIsImplementable() {
        String direct = DepotRun.direct("interface Treatable { int severity(); } Treatable t = () -> 5; return t.severity();");
        assertThat(direct).as("straight to bytecode").isEqualTo("5 Integer");
    }

    @Test
    void aLocalInterfaceWithParameterIsImplementable() {
        String direct = DepotRun.direct("interface Scorer { int score(int n); } Scorer s = n -> n * 2; return s.score(onHand);");
        assertThat(direct).as("straight to bytecode").isEqualTo("10 Integer");
    }
}
