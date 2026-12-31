package org.mvel3.shell.spi;

public sealed interface ExtensionEvent {
    String extensionId();

    record Suggestion(
            String extensionId, String streamId, String content,
            String codeSnippet, boolean streaming, boolean complete
    ) implements ExtensionEvent {}

    record Explanation(
            String extensionId, String streamId, String content,
            boolean streaming, boolean complete
    ) implements ExtensionEvent {}

    record CodeBlock(
            String extensionId, String code, String description
    ) implements ExtensionEvent {}

    record Notification(
            String extensionId, String message, Severity severity
    ) implements ExtensionEvent {}

    enum Severity { INFO, WARNING, ERROR }
}
