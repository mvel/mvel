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

import org.mvel3.trait.ReflectiveDataAccessor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

public final class OOPathRuntime {

    private static final ReflectiveDataAccessor ACCESSOR = new ReflectiveDataAccessor();

    private OOPathRuntime() {}

    public static Object getProperty(Object target, String property) {
        if (target == null) return null;
        return ACCESSOR.get(target, property);
    }

    @SuppressWarnings("unchecked")
    public static List<Object> navigate(Object root, String property) {
        if (root == null) return Collections.emptyList();
        Object value = ACCESSOR.get(root, property);
        return flatten(value);
    }

    public static List<Object> navigateAndFilter(Object root, String property, Predicate<Object> predicate) {
        List<Object> items = navigate(root, property);
        List<Object> result = new ArrayList<>();
        for (Object item : items) {
            if (predicate.test(item)) result.add(item);
        }
        return result;
    }

    public static List<Object> navigateAll(List<?> roots, String property) {
        List<Object> result = new ArrayList<>();
        for (Object root : roots) {
            result.addAll(navigate(root, property));
        }
        return result;
    }

    public static List<Object> navigateAllAndFilter(List<?> roots, String property, Predicate<Object> predicate) {
        List<Object> result = new ArrayList<>();
        for (Object root : roots) {
            for (Object item : navigate(root, property)) {
                if (predicate.test(item)) result.add(item);
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> flatten(Object value) {
        if (value == null) return Collections.emptyList();
        if (value instanceof Collection<?> coll) {
            return new ArrayList<>((Collection<Object>) coll);
        }
        if (value.getClass().isArray()) {
            return arrayToList(value);
        }
        return List.of(value);
    }

    private static List<Object> arrayToList(Object array) {
        int len = java.lang.reflect.Array.getLength(array);
        List<Object> list = new ArrayList<>(len);
        for (int i = 0; i < len; i++) {
            Object item = java.lang.reflect.Array.get(array, i);
            if (item != null) list.add(item);
        }
        return list;
    }
}
