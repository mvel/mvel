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

import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.trait.ReflectiveDataAccessor;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class OOPathPredicate implements Predicate<Object> {

    private static final ReflectiveDataAccessor ACCESSOR = new ReflectiveDataAccessor();

    private final String expression;
    private final Set<String> imports;

    private OOPathPredicate(String expression, Set<String> imports) {
        this.expression = expression;
        this.imports = imports;
    }

    public static Predicate<Object> create(String expression, Set<String> imports) {
        return new OOPathPredicate(expression, imports);
    }

    public static Predicate<Object> create(String expression) {
        return new OOPathPredicate(expression, Set.of());
    }

    @Override
    public boolean test(Object element) {
        if (element == null) return false;
        Map<String, Object> scope = new HashMap<>();
        for (String prop : ACCESSOR.propertyNames(element)) {
            try {
                scope.put(prop, ACCESSOR.get(element, prop));
            } catch (Exception e) {
                // skip inaccessible properties
            }
        }
        Object result = new InterpretedEvaluator<>(expression, imports).eval(scope);
        return result instanceof Boolean b ? b : result != null;
    }
}
