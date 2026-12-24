package org.mvel3.test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Assumptions that skip tests failing because of known, not-yet-fixed bugs.
 * Remove each assumption together with the fix. See https://github.com/mvel/mvel/issues/721
 */
public final class KnownIssues {

    private KnownIssues() {
    }

    /**
     * COMPILED-mode lambdas fail with {@code NoClassDefFoundError} for the hidden evaluator class
     * on JDK 17 and 21. They pass on JDK 25+ (JDK 22-24 not checked).
     */
    public static void assumeCompiledLambdasWork() {
        assumeTrue(Runtime.version().feature() >= 25,
                "COMPILED-mode lambdas fail with NoClassDefFoundError on JDK < 25 (mvel/mvel#721)");
    }

    public static void assumeCompiledLambdasWork(ExecutionMode mode) {
        if (mode == ExecutionMode.COMPILED) {
            assumeCompiledLambdasWork();
        }
    }

    /**
     * {@code KieMemoryCompiler} encodes the generated source with the platform default charset,
     * so non-ASCII identifiers are lost when it is not UTF-8 (e.g. Windows with JDK 17; JDK 18+ defaults to UTF-8).
     */
    public static void assumeDefaultCharsetIsUtf8() {
        assumeTrue(Charset.defaultCharset().equals(StandardCharsets.UTF_8),
                "Non-ASCII source is broken when the default charset is not UTF-8 (mvel/mvel#721)");
    }
}
