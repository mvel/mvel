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

import java.net.URI;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class TerminalTypes {

    private static final Set<Class<?>> BUILTIN = Set.of(
            Boolean.class, Byte.class, Short.class, Integer.class, Long.class,
            Float.class, Double.class, Character.class, String.class,
            java.math.BigDecimal.class, java.math.BigInteger.class,
            UUID.class, URI.class, URL.class, Class.class
    );

    private final Set<Class<?>> additional = new HashSet<>();

    public boolean isTerminal(Object value) {
        if (value == null) return true;
        Class<?> clazz = value.getClass();
        if (clazz.isPrimitive() || BUILTIN.contains(clazz)) return true;
        if (clazz.isEnum()) return true;
        if (Number.class.isAssignableFrom(clazz)) return true;
        if (clazz.getPackageName().equals("java.time")) return true;
        return additional.contains(clazz);
    }

    public void markTerminal(Class<?> type) {
        additional.add(type);
    }
}
