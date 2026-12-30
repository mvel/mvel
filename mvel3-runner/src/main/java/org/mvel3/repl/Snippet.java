package org.mvel3.repl;

public record Snippet(SnippetId id, SnippetKind kind, String source,
                      SnippetStatus status, Object value, Class<?> type) {

    public Snippet withStatus(SnippetStatus newStatus) {
        return new Snippet(id, kind, source, newStatus, value, type);
    }

    public Snippet withValue(Object newValue, Class<?> newType) {
        return new Snippet(id, kind, source, status, newValue, newType);
    }
}
