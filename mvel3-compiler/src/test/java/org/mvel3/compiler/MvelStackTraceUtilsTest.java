package org.mvel3.compiler;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MvelStackTraceUtilsTest {

    @Test
    void sanitizesMvelFramesToReferenceSourceFile() {
        Map<String, SourcePositionMap> sourceMaps = Map.of(
                "com.example.Calculator",
                new SourcePositionMap("com/example/Calculator.mvel",
                        new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10}));

        Exception e = new RuntimeException("test");
        e.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Calculator",
                        "add", "Calculator.java", 5),
                new StackTraceElement("java.lang.Thread",
                        "run", "Thread.java", 42)
        });

        MvelStackTraceUtils.sanitize(e, sourceMaps);

        StackTraceElement[] sanitized = e.getStackTrace();
        assertThat(sanitized).hasSize(2);
        assertThat(sanitized[0].getFileName()).isEqualTo("Calculator.mvel");
        assertThat(sanitized[0].getLineNumber()).isEqualTo(5);
        assertThat(sanitized[0].getMethodName()).isEqualTo("add");
        assertThat(sanitized[1].getFileName()).isEqualTo("Thread.java");
        assertThat(sanitized[1].getLineNumber()).isEqualTo(42);
    }

    @Test
    void mapsLineNumbersViaSoucePositionMap() {
        Map<String, SourcePositionMap> sourceMaps = Map.of(
                "com.example.Service",
                new SourcePositionMap("com/example/Service.mvel",
                        new int[]{0, 1, 1, 3, 4, 5, 5, 7}));

        Exception e = new RuntimeException("mapped");
        e.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Service",
                        "process", "Service.java", 6)
        });

        MvelStackTraceUtils.sanitize(e, sourceMaps);

        assertThat(e.getStackTrace()[0].getLineNumber()).isEqualTo(5);
        assertThat(e.getStackTrace()[0].getFileName()).isEqualTo("Service.mvel");
    }

    @Test
    void leavesUnmappedFramesUnchanged() {
        Map<String, SourcePositionMap> sourceMaps = Map.of(
                "com.example.Mapped",
                new SourcePositionMap("Mapped.mvel",
                        new int[]{0, 1, 2, 3}));

        Exception e = new RuntimeException("partial");
        e.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Unmapped",
                        "run", "Unmapped.java", 10),
                new StackTraceElement("com.example.Mapped",
                        "call", "Mapped.java", 2)
        });

        MvelStackTraceUtils.sanitize(e, sourceMaps);

        assertThat(e.getStackTrace()[0].getFileName()).isEqualTo("Unmapped.java");
        assertThat(e.getStackTrace()[1].getFileName()).isEqualTo("Mapped.mvel");
    }

    @Test
    void handlesOutOfRangeLineNumber() {
        Map<String, SourcePositionMap> sourceMaps = Map.of(
                "com.example.Foo",
                new SourcePositionMap("Foo.mvel",
                        new int[]{0, 1, 2}));

        Exception e = new RuntimeException("oob");
        e.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Foo",
                        "bar", "Foo.java", 999)
        });

        MvelStackTraceUtils.sanitize(e, sourceMaps);

        // Out of range -> keeps original line number
        assertThat(e.getStackTrace()[0].getFileName()).isEqualTo("Foo.mvel");
        assertThat(e.getStackTrace()[0].getLineNumber()).isEqualTo(999);
    }

    @Test
    void sanitizesCausedByChain() {
        Map<String, SourcePositionMap> sourceMaps = Map.of(
                "com.example.Outer",
                new SourcePositionMap("Outer.mvel",
                        new int[]{0, 1, 2, 3, 4, 5}));

        Exception cause = new IllegalArgumentException("inner");
        cause.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Outer",
                        "validate", "Outer.java", 3)
        });

        Exception outer = new RuntimeException("outer", cause);
        outer.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Outer",
                        "process", "Outer.java", 5)
        });

        MvelStackTraceUtils.sanitize(outer, sourceMaps);

        assertThat(outer.getStackTrace()[0].getFileName()).isEqualTo("Outer.mvel");
        assertThat(outer.getCause().getStackTrace()[0].getFileName()).isEqualTo("Outer.mvel");
        assertThat(outer.getCause().getStackTrace()[0].getLineNumber()).isEqualTo(3);
    }

    @Test
    void sanitizesSuppressedExceptions() {
        Map<String, SourcePositionMap> sourceMaps = Map.of(
                "com.example.Resource",
                new SourcePositionMap("com/example/Resource.mvel",
                                      new int[]{0, 1, 2, 3, 4, 5}));

        Exception suppressed = new IllegalStateException("close failed");
        suppressed.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Resource",
                                      "close", "Resource.java", 4)
        });

        Exception primary = new RuntimeException("try body failed");
        primary.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Resource",
                                      "process", "Resource.java", 2)
        });
        primary.addSuppressed(suppressed);

        MvelStackTraceUtils.sanitize(primary, sourceMaps);

        assertThat(primary.getStackTrace()[0].getFileName()).isEqualTo("Resource.mvel");
        assertThat(primary.getSuppressed()[0].getStackTrace()[0].getFileName())
                .isEqualTo("Resource.mvel");
        assertThat(primary.getSuppressed()[0].getStackTrace()[0].getLineNumber())
                .isEqualTo(4);
    }

}
