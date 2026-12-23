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

import java.util.List;
import java.util.function.Predicate;

public sealed interface PatternStep {

    Quantifier quantifier();

    Predicate<Object> predicate();

    PatternStep star();

    PatternStep plus();

    PatternStep optional();

    PatternStep times(int n);

    PatternStep range(int min, int max);

    PatternStep where(Predicate<Object> predicate);

    record TypeStep(String typeName, Class<?> type, Quantifier quantifier, Predicate<Object> predicate) implements PatternStep {
        @Override
        public PatternStep star() { return new TypeStep(typeName, type, Quantifier.ZERO_OR_MORE, predicate); }

        @Override
        public PatternStep plus() { return new TypeStep(typeName, type, Quantifier.ONE_OR_MORE, predicate); }

        @Override
        public PatternStep optional() { return new TypeStep(typeName, type, Quantifier.OPTIONAL, predicate); }

        @Override
        public PatternStep times(int n) { return new TypeStep(typeName, type, Quantifier.exact(n), predicate); }

        @Override
        public PatternStep range(int min, int max) { return new TypeStep(typeName, type, Quantifier.range(min, max), predicate); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return new TypeStep(typeName, type, quantifier, predicate); }
    }

    record PropertyStep(String propertyName, Quantifier quantifier, Predicate<Object> predicate) implements PatternStep {
        @Override
        public PatternStep star() { return new PropertyStep(propertyName, Quantifier.ZERO_OR_MORE, predicate); }

        @Override
        public PatternStep plus() { return new PropertyStep(propertyName, Quantifier.ONE_OR_MORE, predicate); }

        @Override
        public PatternStep optional() { return new PropertyStep(propertyName, Quantifier.OPTIONAL, predicate); }

        @Override
        public PatternStep times(int n) { return new PropertyStep(propertyName, Quantifier.exact(n), predicate); }

        @Override
        public PatternStep range(int min, int max) { return new PropertyStep(propertyName, Quantifier.range(min, max), predicate); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return new PropertyStep(propertyName, quantifier, predicate); }
    }

    record WildcardStep(Quantifier quantifier, Predicate<Object> predicate) implements PatternStep {
        @Override
        public PatternStep star() { return new WildcardStep(Quantifier.ZERO_OR_MORE, predicate); }

        @Override
        public PatternStep plus() { return new WildcardStep(Quantifier.ONE_OR_MORE, predicate); }

        @Override
        public PatternStep optional() { return new WildcardStep(Quantifier.OPTIONAL, predicate); }

        @Override
        public PatternStep times(int n) { return new WildcardStep(Quantifier.exact(n), predicate); }

        @Override
        public PatternStep range(int min, int max) { return new WildcardStep(Quantifier.range(min, max), predicate); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return new WildcardStep(quantifier, predicate); }
    }

    record SelectionStep(String typeName, Class<?> targetType, Quantifier quantifier, Predicate<Object> predicate) implements PatternStep {
        @Override
        public PatternStep star() { return new SelectionStep(typeName, targetType, Quantifier.ZERO_OR_MORE, predicate); }

        @Override
        public PatternStep plus() { return new SelectionStep(typeName, targetType, Quantifier.ONE_OR_MORE, predicate); }

        @Override
        public PatternStep optional() { return new SelectionStep(typeName, targetType, Quantifier.OPTIONAL, predicate); }

        @Override
        public PatternStep times(int n) { return new SelectionStep(typeName, targetType, Quantifier.exact(n), predicate); }

        @Override
        public PatternStep range(int min, int max) { return new SelectionStep(typeName, targetType, Quantifier.range(min, max), predicate); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return new SelectionStep(typeName, targetType, quantifier, predicate); }
    }

    record GroupStep(List<List<PatternStep>> alternatives, Quantifier quantifier, Predicate<Object> predicate) implements PatternStep {
        @Override
        public PatternStep star() { return new GroupStep(alternatives, Quantifier.ZERO_OR_MORE, predicate); }

        @Override
        public PatternStep plus() { return new GroupStep(alternatives, Quantifier.ONE_OR_MORE, predicate); }

        @Override
        public PatternStep optional() { return new GroupStep(alternatives, Quantifier.OPTIONAL, predicate); }

        @Override
        public PatternStep times(int n) { return new GroupStep(alternatives, Quantifier.exact(n), predicate); }

        @Override
        public PatternStep range(int min, int max) { return new GroupStep(alternatives, Quantifier.range(min, max), predicate); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return new GroupStep(alternatives, quantifier, predicate); }
    }

    static final Predicate<Object> ALWAYS_TRUE = x -> true;

    static TypeStep type(Class<?> type) {
        return new TypeStep(type.getSimpleName(), type, Quantifier.ONCE, ALWAYS_TRUE);
    }

    static TypeStep type(String typeName) {
        return new TypeStep(typeName, null, Quantifier.ONCE, ALWAYS_TRUE);
    }

    static SelectionStep select(Class<?> type) {
        return new SelectionStep(type.getSimpleName(), type, Quantifier.ONCE, ALWAYS_TRUE);
    }

    static SelectionStep select(String typeName) {
        return new SelectionStep(typeName, null, Quantifier.ONCE, ALWAYS_TRUE);
    }

    static WildcardStep wildcard() {
        return new WildcardStep(Quantifier.ONCE, ALWAYS_TRUE);
    }

    static PropertyStep property(String name) {
        return new PropertyStep(name, Quantifier.ONCE, ALWAYS_TRUE);
    }

    @SafeVarargs
    static GroupStep group(List<PatternStep>... alternatives) {
        return new GroupStep(List.of(alternatives), Quantifier.ONCE, ALWAYS_TRUE);
    }
}
