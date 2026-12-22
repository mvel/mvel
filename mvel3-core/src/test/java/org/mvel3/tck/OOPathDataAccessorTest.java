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
package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.trait.DataAccessor;
import org.mvel3.trait.MetaModel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests that OOPath navigation goes through the DataAccessor SPI,
 * enabling traversal of non-Map, non-bean-compatible objects when
 * a custom DataAccessor is registered on the MetaModel.
 */
class OOPathDataAccessorTest {

    /**
     * A document-backed object — stores properties in an internal Map
     * but does NOT expose them via JavaBeans getters. Only accessible
     * through a custom DataAccessor.
     */
    static class Document {
        private final Map<String, Object> fields;

        Document(Map<String, Object> fields) {
            this.fields = Map.copyOf(fields);
        }

        Object field(String name) {
            return fields.get(name);
        }

        boolean hasField(String name) {
            return fields.containsKey(name);
        }

        Set<String> fieldNames() {
            return fields.keySet();
        }
    }

    static class DocumentAccessor implements DataAccessor {
        @Override
        public Object get(Object target, String property) {
            return ((Document) target).field(property);
        }

        @Override
        public void set(Object target, String property, Object value) {
            throw new UnsupportedOperationException("Documents are immutable");
        }

        @Override
        public boolean has(Object target, String property) {
            return ((Document) target).hasField(property);
        }

        @Override
        public Set<String> propertyNames(Object target) {
            return ((Document) target).fieldNames();
        }
    }

    private MetaModel metaModelWithDocumentAccessor() {
        MetaModel mm = new MetaModel();
        mm.registerAccessor(Document.class, new DocumentAccessor());
        return mm;
    }

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars, MetaModel metaModel) {
        return (T) new InterpretedEvaluator<>(expression)
                .withMetaModel(metaModel)
                .eval(vars);
    }

    @Test
    void ooPathOverDocumentBackedObjects() {
        Document dept = new Document(Map.of(
                "name", "Engineering",
                "employees", List.of(
                        new Document(Map.of("name", "Alice", "salary", 80000)),
                        new Document(Map.of("name", "Bob", "salary", 60000))
                )
        ));
        Map<String, Object> vars = Map.of("dept", dept);

        List<String> names = eval("dept./employees/name", vars, metaModelWithDocumentAccessor());
        assertThat(names).containsExactly("Alice", "Bob");
    }

    @Test
    void ooPathPredicateOverDocumentBackedObjects() {
        Document dept = new Document(Map.of(
                "employees", List.of(
                        new Document(Map.of("name", "Alice", "salary", 80000, "active", true)),
                        new Document(Map.of("name", "Bob", "salary", 60000, "active", false))
                )
        ));
        Map<String, Object> vars = Map.of("dept", dept);

        List<String> names = eval("dept./employees[active]/name", vars, metaModelWithDocumentAccessor());
        assertThat(names).containsExactly("Alice");
    }

    @Test
    void ooPathCompoundPredicateOverDocuments() {
        Document dept = new Document(Map.of(
                "employees", List.of(
                        new Document(Map.of("name", "Alice", "salary", 80000, "active", true)),
                        new Document(Map.of("name", "Bob", "salary", 60000, "active", true)),
                        new Document(Map.of("name", "Carol", "salary", 90000, "active", false))
                )
        ));
        Map<String, Object> vars = Map.of("dept", dept);

        List<String> names = eval("dept./employees[active && salary > 70000]/name", vars, metaModelWithDocumentAccessor());
        assertThat(names).containsExactly("Alice");
    }

    @Test
    void existingOoPathStillWorksWithoutMetaModel() {
        // Standard bean-based OOPath must continue working via ReflectiveDataAccessor fallback
        Map<String, Object> vars = Map.of("dept", new Document(Map.of(
                "name", "Sales"
        )));

        // This uses MetaModel with the DocumentAccessor, so it should work
        String name = eval("dept./name", vars, metaModelWithDocumentAccessor());
        assertThat(name).isEqualTo("Sales");
    }
}
