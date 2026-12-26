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

import com.github.javaparser.ast.CompilationUnit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The switch for compiling straight to bytecode, and the count of how often that worked.
 *
 * <p>The mode is read once from the system property {@value #PROPERTY}:
 * <ul>
 *     <li>{@code off} (the default): every unit is printed as Java and compiled by javac;</li>
 *     <li>{@code prefer}: a unit is compiled straight to bytecode where the backend can, and by javac where
 *     it cannot yet;</li>
 *     <li>{@code require}: as {@code prefer}, but a unit the backend cannot compile is an error. For tests
 *     of the backend itself.</li>
 * </ul>
 *
 * <p>If the system property {@value #REPORT_PROPERTY} names a file, the {@linkplain #statistics() statistics}
 * are written to it when the JVM exits: how many units went which way, and for those javac compiled, why.
 */
public final class DirectBytecode {

    public static final String PROPERTY = "mvel3.bytecode";
    public static final String REPORT_PROPERTY = "mvel3.bytecode.report";

    public enum Mode { OFF, PREFER, REQUIRE }

    private static volatile Mode mode = fromProperty();

    private static final AtomicInteger DIRECT = new AtomicInteger();
    private static final AtomicInteger FALLBACK = new AtomicInteger();
    private static final AtomicInteger REJECTED = new AtomicInteger();
    private static final Map<String, AtomicInteger> REASONS = new ConcurrentHashMap<>();
    /** One line for each unit javac compiled instead, up to a limit, for the report. */
    private static final Queue<String> DETAILS = new ConcurrentLinkedQueue<>();
    private static final int MAX_DETAILS = 5000;

    static {
        String report = System.getProperty(REPORT_PROPERTY);
        if (report != null && !report.isBlank()) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Path file = Path.of(report);
                    if (file.getParent() != null) {
                        Files.createDirectories(file.getParent());
                    }
                    Files.writeString(file, statistics() + System.lineSeparator() + String.join(System.lineSeparator(), DETAILS) + System.lineSeparator(),
                                      StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException | RuntimeException e) {
                    // a report that cannot be written must not turn a finished run into a failed one
                }
            }, "mvel3-bytecode-report"));
        }
    }

    private DirectBytecode() {
    }

    private static Mode fromProperty() {
        String value = System.getProperty(PROPERTY, "off").trim().toLowerCase();
        switch (value) {
            case "prefer":
            case "true":
            case "on":
                return Mode.PREFER;
            case "require":
                return Mode.REQUIRE;
            default:
                return Mode.OFF;
        }
    }

    public static Mode mode() {
        return mode;
    }

    /** For tests and tools; applications set the system property. */
    public static void setMode(Mode newMode) {
        mode = newMode;
    }

    /**
     * Compiles the unit straight to bytecode.
     *
     * @return the class files by class name, or null if the mode is {@code prefer} and the backend cannot
     *         compile this unit, in which case the caller compiles it with javac
     */
    public static Map<String, byte[]> compile(CompilationUnit unit, ClassLoader classLoader, String sourceFile) {
        try {
            Map<String, byte[]> classes = BytecodeCompiler.compile(unit, classLoader, sourceFile);
            DIRECT.incrementAndGet();
            return classes;
        } catch (UnsupportedConstructException e) {
            if (mode == Mode.REQUIRE) {
                throw e;
            }
            FALLBACK.incrementAndGet();
            REASONS.computeIfAbsent(e.construct(), k -> new AtomicInteger()).incrementAndGet();
            if (DETAILS.size() < MAX_DETAILS) {
                DETAILS.add(String.valueOf(e.getMessage()).replaceAll("\\s+", " "));
            }
            return null;
        }
    }

    /**
     * Records that the JVM refused classes this backend produced. That is a defect of the backend, never of
     * the program being compiled, and is counted apart from what the backend declined to compile.
     */
    public static void rejectedByJvm(LinkageError error) {
        DIRECT.decrementAndGet();
        REJECTED.incrementAndGet();
        REASONS.computeIfAbsent("rejected by the JVM: " + error.getClass().getSimpleName(), k -> new AtomicInteger()).incrementAndGet();
    }

    /** What happened to the units compiled since the start or the last {@link #resetStatistics()}. */
    public record Statistics(int direct, int fallback, int rejectedByJvm, Map<String, Integer> fallbackReasons) {

        public int total() {
            return direct + fallback + rejectedByJvm;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("compiled straight to bytecode: ").append(direct).append(" of ").append(total())
              .append("; by javac instead: ").append(fallback)
              .append("; refused by the JVM: ").append(rejectedByJvm);
            fallbackReasons.entrySet().stream()
                           .sorted((a, b) -> b.getValue() - a.getValue())
                           .forEach(e -> sb.append(System.lineSeparator()).append("  ").append(e.getValue()).append("  ").append(e.getKey()));
            return sb.toString();
        }
    }

    public static Statistics statistics() {
        Map<String, Integer> reasons = new TreeMap<>();
        REASONS.forEach((k, v) -> reasons.put(k, v.get()));
        return new Statistics(DIRECT.get(), FALLBACK.get(), REJECTED.get(), reasons);
    }

    public static void resetStatistics() {
        DIRECT.set(0);
        FALLBACK.set(0);
        REJECTED.set(0);
        REASONS.clear();
        DETAILS.clear();
    }
}
