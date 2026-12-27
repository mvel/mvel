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

import java.io.Closeable;
import java.io.IOException;

/**
 * What the programs in {@code same-as-javac.txt} and its sister files work on. It keeps a logbook, so that a
 * comparison sees the order in which things happen and not only the result.
 */
public class Depot {

    private static final StringBuilder LOGBOOK = new StringBuilder();

    public static int gates = 5;

    public int bays = 3;
    public Integer staff = 7;
    public String name = "north";
    public final int FLOORS = 1;
    public int[] shelves = {1, 2, 3};
    public Depot neighbour;

    public Depot() {
    }

    public Depot(int bays) {
        this.bays = bays;
    }

    public Depot(String name) {
        this.name = name;
    }

    public int getBays() {
        return bays;
    }

    /** Writes down that something was looked at, and gives it back. */
    public static int book(String entry, int value) {
        LOGBOOK.append(entry);
        return value;
    }

    public static boolean check(String entry, boolean value) {
        LOGBOOK.append(entry);
        return value;
    }

    /** What was written down since the last time. */
    static String logbook() {
        String log = LOGBOOK.toString();
        LOGBOOK.setLength(0);
        return log;
    }

    public static void clear(StringBuilder label) {
        label.setLength(0);
    }

    public static String kindOf(Object o) {
        return "Object";
    }

    public static String kindOf(String o) {
        return "String";
    }

    public static String kindOf(Integer o) {
        return "Integer";
    }

    public static String kindOf(int o) {
        return "int";
    }

    public static String kindOf(char o) {
        return "char";
    }

    public static String kindOf(long o) {
        return "long";
    }

    public static String kindOf(double o) {
        return "double";
    }

    public static String count(Object... things) {
        return things == null ? "no array" : things.length + " things";
    }

    public static <T> T same(T thing) {
        return thing;
    }

    public static void unload() throws IOException {
    }

    public static int unloadPallet(int pallet) throws IOException {
        return pallet;
    }

    public enum Zone { RED, GREEN, BLUE }

    public static class Crate<T> {
        public T content;

        public Crate(T content) {
            this.content = content;
        }

        public T get() {
            return content;
        }

        public void set(T content) {
            this.content = content;
        }
    }

    public static class Order<A, B> {
        private final A item;
        private final B amount;

        public Order(A item, B amount) {
            this.item = item;
            this.amount = amount;
        }

        public A getItem() {
            return item;
        }

        public B getAmount() {
            return amount;
        }
    }

    /** A door that must be closed again. One whose name begins with "bad" jams. */
    public static class Door implements AutoCloseable {
        private final String name;

        public Door(String name) {
            this.name = name;
            LOGBOOK.append("open ").append(name).append(';');
        }

        @Override
        public void close() {
            LOGBOOK.append("close ").append(name).append(';');
            if (name.startsWith("bad")) {
                throw new IllegalStateException(name + " jams");
            }
        }
    }

    public static class Lorry implements Closeable {
        @Override
        public void close() throws IOException {
        }
    }
}
