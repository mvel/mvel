package org.mvel3.repl;

import java.time.Instant;

public record Snippet(SnippetId id, SnippetKind kind, String source,
                      SnippetStatus status, Instant createdAt, Object value, Class<?> type) {

    public Snippet withStatus(SnippetStatus newStatus) {
        return new Snippet(id, kind, source, newStatus, createdAt, value, type);
    }

    public Snippet withValue(Object newValue, Class<?> newType) {
        return new Snippet(id, kind, source, status, createdAt, newValue, newType);
    }
}
