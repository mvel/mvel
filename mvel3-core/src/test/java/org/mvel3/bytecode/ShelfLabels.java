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

/** Prints shelf labels. Which overload prints one depends on the type its argument has in the rule. */
public class ShelfLabels {

    private ShelfLabels() {
    }

    public static String print(Object anything) {
        return "[" + anything + "]";
    }

    public static String print(String sku) {
        return "SKU " + sku;
    }

    public static String print(Integer count) {
        return count + " pcs";
    }

    public static String blank() {
        return "SKU ______";
    }

    /** A bin on a shelf, holding one thing of any kind. */
    public static class Bin<T> {
        private final T content;

        public Bin(T content) {
            this.content = content;
        }

        public T content() {
            return content;
        }
    }
}
