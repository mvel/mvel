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

import java.util.LinkedHashMap;
import java.util.Map;

public final class MatchContext {

    public static final MatchContext EMPTY = new MatchContext(Map.of());

    private final Map<String, Object> bindings;

    private MatchContext(Map<String, Object> bindings) {
        this.bindings = bindings;
    }

    public MatchContext bind(String name, Object value) {
        var copy = new LinkedHashMap<>(bindings);
        copy.put(name, value);
        return new MatchContext(Map.copyOf(copy));
    }

    public Object get(String name) {
        return bindings.get(name);
    }

    public <T> T get(String name, Class<T> type) {
        return type.cast(bindings.get(name));
    }

    public boolean has(String name) {
        return bindings.containsKey(name);
    }

    public Map<String, Object> bindings() {
        return bindings;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MatchContext mc)) return false;
        return bindings.equals(mc.bindings);
    }

    @Override
    public int hashCode() {
        return bindings.hashCode();
    }
}
