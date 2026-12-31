package org.mvel3.repl;

import java.time.Instant;

public record FormattedEntry(
        SnippetId id, SnippetKind kind, String displayName,
        String displayValue, String displayType, Instant createdAt,
        boolean isDependency, boolean isDependent) {}
