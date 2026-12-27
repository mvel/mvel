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
import com.github.javaparser.ast.body.MethodDeclaration;
import org.mvel3.parser.printer.PrintUtil;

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
    private static final Queue<Detail> DETAILS = new ConcurrentLinkedQueue<>();
    private static final int MAX_DETAILS = 5000;
    /** Of the units handed to javac, those it compiled; the others it rejected as well. */
    private static final AtomicInteger FALLBACK_COMPILED = new AtomicInteger();
    /** The unit this thread last handed to javac, until javac's success with it is reported. */
    private static final ThreadLocal<Detail> HANDED_OVER = new ThreadLocal<>();

    private static final boolean REPORTING = !System.getProperty(REPORT_PROPERTY, "").isBlank();

    private static final class Detail {
        final String reason;
        /** The method that was to be compiled, as Java; kept only when a report is written. */
        final String code;
        volatile boolean compiledByJavac;

        Detail(String reason, String code) {
            this.reason = reason;
            this.code = code;
        }

        @Override
        public String toString() {
            if (!compiledByJavac) {
                return "javac rejected it:  " + reason;
            }
            // what the backend should have compiled is worth showing in full
            return "javac compiled it:  " + reason + (code == null ? "" : System.lineSeparator() + code.indent(8).stripTrailing());
        }
    }

    private static String evalMethod(CompilationUnit unit) {
        try {
            return unit.findFirst(MethodDeclaration.class, m -> m.getNameAsString().equals("eval"))
                       .map(m -> m.getBody().map(PrintUtil::printNode).orElse(null))
                       .orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static {
        String report = System.getProperty(REPORT_PROPERTY);
        if (report != null && !report.isBlank()) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Path file = Path.of(report);
                    if (file.getParent() != null) {
                        Files.createDirectories(file.getParent());
                    }
                    StringBuilder text = new StringBuilder(statistics().toString()).append(System.lineSeparator());
                    DETAILS.forEach(detail -> text.append(detail).append(System.lineSeparator()));
                    Files.writeString(file, text,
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
            HANDED_OVER.remove();
            Map<String, byte[]> classes = BytecodeCompiler.compile(unit, classLoader, sourceFile);
            DIRECT.incrementAndGet();
            return classes;
        } catch (UnsupportedConstructException e) {
            if (mode == Mode.REQUIRE) {
                throw e;
            }
            FALLBACK.incrementAndGet();
            REASONS.computeIfAbsent(e.construct(), k -> new AtomicInteger()).incrementAndGet();
            Detail detail = new Detail(String.valueOf(e.getMessage()).replaceAll("\\s+", " "), REPORTING ? evalMethod(unit) : null);
            HANDED_OVER.set(detail);
            if (DETAILS.size() < MAX_DETAILS) {
                DETAILS.add(detail);
            }
            return null;
        }
    }

    /**
     * Records that javac compiled the unit this thread last handed to it. A unit that is handed over and not
     * reported here was rejected by javac too: it was not a valid program, and no backend could compile it.
     */
    public static void compiledByJavacInstead() {
        takeHandedOver().run();
    }

    /**
     * For a caller that gives javac several units at once: what to run when javac has compiled the unit this
     * thread last handed over. It does nothing if none was.
     */
    public static Runnable takeHandedOver() {
        Detail detail = HANDED_OVER.get();
        HANDED_OVER.remove();
        if (detail == null || mode == Mode.OFF) { // another unit: with the backend off nothing is handed over
            return () -> { };
        }
        return () -> {
            detail.compiledByJavac = true;
            FALLBACK_COMPILED.incrementAndGet();
        };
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
    public record Statistics(int direct, int fallback, int fallbackCompiled, int rejectedByJvm, Map<String, Integer> fallbackReasons) {

        public int total() {
            return direct + fallback + rejectedByJvm;
        }

        /** Units handed to javac that javac rejected as well: programs that are not valid. */
        public int fallbackRejected() {
            return fallback - fallbackCompiled;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("compiled straight to bytecode: ").append(direct).append(" of ").append(total())
              .append("; handed to javac: ").append(fallback)
              .append(" (javac compiled ").append(fallbackCompiled).append(" and rejected ").append(fallbackRejected()).append(")")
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
        return new Statistics(DIRECT.get(), FALLBACK.get(), FALLBACK_COMPILED.get(), REJECTED.get(), reasons);
    }

    public static void resetStatistics() {
        DIRECT.set(0);
        FALLBACK.set(0);
        FALLBACK_COMPILED.set(0);
        REJECTED.set(0);
        REASONS.clear();
        DETAILS.clear();
    }
}
