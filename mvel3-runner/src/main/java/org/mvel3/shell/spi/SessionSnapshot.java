package org.mvel3.shell.spi;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record SessionSnapshot(
        String contextName,
        Map<String, VariableInfo> variables,
        List<HistoryEntry> recentHistory,
        Set<String> imports,
        Set<String> methodNames,
        Set<String> typeNames,
        ErrorInfo lastError
) {
    public record VariableInfo(String name, Object value, String typeName) {}

    public record HistoryEntry(String expression, String resultSummary,
                               String resultType, boolean success) {}

    public record ErrorInfo(String expression, String message) {}
}
