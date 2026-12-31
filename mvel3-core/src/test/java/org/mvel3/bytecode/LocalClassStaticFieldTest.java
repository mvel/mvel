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
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A field of a class declared in the script, named through the class itself, has to be static.
 * The bytecode backend used to emit a GETSTATIC for an instance field of such a local class,
 * so the script compiled and then failed at run time with an IncompatibleClassChangeError,
 * where the other modes reject it up front.
 */
class LocalClassStaticFieldTest {

    private static Object eval(String script) {
        Map<String, Object> values = new HashMap<>();
        values.put("i", 5);
        return MVEL.<Object>map(Declaration.of("i", int.class)).out(Object.class).block(script)
                   .imports(Set.of("java.util.*"))
                   .compile(Mode.BYTECODE).eval(values);
    }

    @Test
    void staticFieldOfLocalClassReadsThroughTheClass() {
        assertThat(eval("class Local { static int x = 7; } return Local.x;")).isEqualTo(7);
    }

    @Test
    void instanceFieldOfLocalClassReadsThroughAnInstance() {
        assertThat(eval("class Local { int x = 7; } return new Local().x;")).isEqualTo(7);
    }

    @Test
    void instanceFieldOfLocalClassIsRejectedThroughTheClass() {
        assertThatThrownBy(() -> eval("class Local { int x = 7; } return Local.x;"))
                .isInstanceOf(UnsupportedConstructException.class)
                .hasMessageContaining("non-static field x cannot be referenced from a static context");
    }
}
