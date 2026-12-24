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

    PatternGuard guard();

    String bindingName();

    PatternStep star();

    PatternStep plus();

    PatternStep optional();

    PatternStep times(int n);

    PatternStep range(int min, int max);

    PatternStep where(PatternGuard guard);

    PatternStep where(Predicate<Object> predicate);

    PatternStep as(String name);

    record TypeStep(String typeName, Class<?> type, Quantifier quantifier, PatternGuard guard, String bindingName) implements PatternStep {
        @Override
        public PatternStep star() { return new TypeStep(typeName, type, Quantifier.ZERO_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep plus() { return new TypeStep(typeName, type, Quantifier.ONE_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep optional() { return new TypeStep(typeName, type, Quantifier.OPTIONAL, guard, bindingName); }

        @Override
        public PatternStep times(int n) { return new TypeStep(typeName, type, Quantifier.exact(n), guard, bindingName); }

        @Override
        public PatternStep range(int min, int max) { return new TypeStep(typeName, type, Quantifier.range(min, max), guard, bindingName); }

        @Override
        public PatternStep where(PatternGuard guard) { return new TypeStep(typeName, type, quantifier, guard, bindingName); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return where(PatternGuard.of(predicate)); }

        @Override
        public PatternStep as(String name) { return new TypeStep(typeName, type, quantifier, guard, name); }
    }

    record PropertyStep(String propertyName, Quantifier quantifier, PatternGuard guard, String bindingName) implements PatternStep {
        @Override
        public PatternStep star() { return new PropertyStep(propertyName, Quantifier.ZERO_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep plus() { return new PropertyStep(propertyName, Quantifier.ONE_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep optional() { return new PropertyStep(propertyName, Quantifier.OPTIONAL, guard, bindingName); }

        @Override
        public PatternStep times(int n) { return new PropertyStep(propertyName, Quantifier.exact(n), guard, bindingName); }

        @Override
        public PatternStep range(int min, int max) { return new PropertyStep(propertyName, Quantifier.range(min, max), guard, bindingName); }

        @Override
        public PatternStep where(PatternGuard guard) { return new PropertyStep(propertyName, quantifier, guard, bindingName); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return where(PatternGuard.of(predicate)); }

        @Override
        public PatternStep as(String name) { return new PropertyStep(propertyName, quantifier, guard, name); }
    }

    record WildcardStep(Quantifier quantifier, PatternGuard guard, String bindingName) implements PatternStep {
        @Override
        public PatternStep star() { return new WildcardStep(Quantifier.ZERO_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep plus() { return new WildcardStep(Quantifier.ONE_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep optional() { return new WildcardStep(Quantifier.OPTIONAL, guard, bindingName); }

        @Override
        public PatternStep times(int n) { return new WildcardStep(Quantifier.exact(n), guard, bindingName); }

        @Override
        public PatternStep range(int min, int max) { return new WildcardStep(Quantifier.range(min, max), guard, bindingName); }

        @Override
        public PatternStep where(PatternGuard guard) { return new WildcardStep(quantifier, guard, bindingName); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return where(PatternGuard.of(predicate)); }

        @Override
        public PatternStep as(String name) { return new WildcardStep(quantifier, guard, name); }
    }

    record SelectionStep(String typeName, Class<?> targetType, Quantifier quantifier, PatternGuard guard, String bindingName) implements PatternStep {
        @Override
        public PatternStep star() { return new SelectionStep(typeName, targetType, Quantifier.ZERO_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep plus() { return new SelectionStep(typeName, targetType, Quantifier.ONE_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep optional() { return new SelectionStep(typeName, targetType, Quantifier.OPTIONAL, guard, bindingName); }

        @Override
        public PatternStep times(int n) { return new SelectionStep(typeName, targetType, Quantifier.exact(n), guard, bindingName); }

        @Override
        public PatternStep range(int min, int max) { return new SelectionStep(typeName, targetType, Quantifier.range(min, max), guard, bindingName); }

        @Override
        public PatternStep where(PatternGuard guard) { return new SelectionStep(typeName, targetType, quantifier, guard, bindingName); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return where(PatternGuard.of(predicate)); }

        @Override
        public PatternStep as(String name) { return new SelectionStep(typeName, targetType, quantifier, guard, name); }
    }

    record GroupStep(List<List<PatternStep>> alternatives, Quantifier quantifier, PatternGuard guard, String bindingName) implements PatternStep {
        @Override
        public PatternStep star() { return new GroupStep(alternatives, Quantifier.ZERO_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep plus() { return new GroupStep(alternatives, Quantifier.ONE_OR_MORE, guard, bindingName); }

        @Override
        public PatternStep optional() { return new GroupStep(alternatives, Quantifier.OPTIONAL, guard, bindingName); }

        @Override
        public PatternStep times(int n) { return new GroupStep(alternatives, Quantifier.exact(n), guard, bindingName); }

        @Override
        public PatternStep range(int min, int max) { return new GroupStep(alternatives, Quantifier.range(min, max), guard, bindingName); }

        @Override
        public PatternStep where(PatternGuard guard) { return new GroupStep(alternatives, quantifier, guard, bindingName); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { return where(PatternGuard.of(predicate)); }

        @Override
        public PatternStep as(String name) { return new GroupStep(alternatives, quantifier, guard, name); }
    }

    static TypeStep type(Class<?> type) {
        return new TypeStep(type.getSimpleName(), type, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    static TypeStep type(String typeName) {
        return new TypeStep(typeName, null, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    static SelectionStep select(Class<?> type) {
        return new SelectionStep(type.getSimpleName(), type, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    static SelectionStep select(String typeName) {
        return new SelectionStep(typeName, null, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    static WildcardStep wildcard() {
        return new WildcardStep(Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    static PropertyStep property(String name) {
        return new PropertyStep(name, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    @SafeVarargs
    static GroupStep group(List<PatternStep>... alternatives) {
        return new GroupStep(List.of(alternatives), Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }

    record NegationStep(List<PatternStep> negated, Quantifier quantifier,
                        PatternGuard guard, String bindingName) implements PatternStep {
        @Override
        public PatternStep star() { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }

        @Override
        public PatternStep plus() { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }

        @Override
        public PatternStep optional() { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }

        @Override
        public PatternStep times(int n) { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }

        @Override
        public PatternStep range(int min, int max) { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }

        @Override
        public PatternStep where(PatternGuard guard) { throw new UnsupportedOperationException("Guards not supported on NegationStep — negation is zero-width"); }

        @Override
        public PatternStep where(Predicate<Object> predicate) { throw new UnsupportedOperationException("Guards not supported on NegationStep — negation is zero-width"); }

        @Override
        public PatternStep as(String name) { throw new UnsupportedOperationException("Binding not supported on NegationStep — negation is zero-width"); }
    }

    static NegationStep not(PatternStep... steps) {
        return new NegationStep(List.of(steps), Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
    }
}
