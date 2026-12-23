/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.mvel3.oopath;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MatchContextTest {

    @Test
    void emptyContextHasNoBindings() {
        assertThat(MatchContext.EMPTY.bindings()).isEmpty();
    }

    @Test
    void bindCreatesNewInstance() {
        MatchContext ctx = MatchContext.EMPTY.bind("x", 42);
        assertThat(ctx.get("x")).isEqualTo(42);
        assertThat(MatchContext.EMPTY.has("x")).isFalse();
    }

    @Test
    void typedGetCastsValue() {
        MatchContext ctx = MatchContext.EMPTY.bind("name", "Alice");
        assertThat(ctx.get("name", String.class)).isEqualTo("Alice");
    }

    @Test
    void getMissingReturnsNull() {
        assertThat(MatchContext.EMPTY.get("missing")).isNull();
    }

    @Test
    void multipleBindsAccumulate() {
        MatchContext ctx = MatchContext.EMPTY
                .bind("a", 1)
                .bind("b", 2);
        assertThat(ctx.has("a")).isTrue();
        assertThat(ctx.has("b")).isTrue();
        assertThat(ctx.get("a")).isEqualTo(1);
        assertThat(ctx.get("b")).isEqualTo(2);
    }

    @Test
    void sameNameOverwrites() {
        MatchContext ctx = MatchContext.EMPTY
                .bind("x", "first")
                .bind("x", "second");
        assertThat(ctx.get("x")).isEqualTo("second");
    }

    @Test
    void bindingsMapIsUnmodifiable() {
        MatchContext ctx = MatchContext.EMPTY.bind("k", "v");
        assertThrows(UnsupportedOperationException.class,
                () -> ctx.bindings().put("new", "val"));
    }

    @Test
    void equalityBasedOnBindings() {
        MatchContext a = MatchContext.EMPTY.bind("x", 1);
        MatchContext b = MatchContext.EMPTY.bind("x", 1);
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void differentBindingsNotEqual() {
        MatchContext a = MatchContext.EMPTY.bind("x", 1);
        MatchContext b = MatchContext.EMPTY.bind("x", 2);
        assertThat(a).isNotEqualTo(b);
    }
}
