package org.mvel3.shell.spi;

import org.mvel3.repl.ImpactReport;
import org.mvel3.repl.Snippet;
import org.mvel3.repl.SnippetId;
import org.mvel3.repl.SnippetKind;

import java.util.List;

public sealed interface ShellEvent {

    record ExpressionEvaluated(
            String context, String expression, Object result,
            Class<?> type, SnippetKind kind
    ) implements ShellEvent {}

    record ErrorOccurred(
            String context, String expression, String errorMessage,
            Exception cause
    ) implements ShellEvent {}

    record VariableChanged(
            String context, String name, Object value, Class<?> type
    ) implements ShellEvent {}

    record SnippetRemoved(
            String context, SnippetId id, ImpactReport impact
    ) implements ShellEvent {}

    record SnippetRedefined(
            String context, Snippet old, Snippet replacement,
            List<Snippet> invalidated
    ) implements ShellEvent {}

    record ContextSwitched(String from, String to) implements ShellEvent {}

    record ContextCreated(String name) implements ShellEvent {}

    record Reset(String context) implements ShellEvent {}
}
