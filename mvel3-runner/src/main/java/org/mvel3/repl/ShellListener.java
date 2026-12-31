package org.mvel3.repl;

import java.util.List;

public interface ShellListener {
    default void onSnippetAdded(String context, Snippet snippet) {}
    default void onSnippetRemoved(String context, ImpactReport impact) {}
    default void onSnippetRedefined(String context, Snippet old,
            Snippet replacement, List<Snippet> invalidated) {}
    default void onVariableChanged(String context, String name,
            Object value, Class<?> type) {}
    default void onImportAdded(String context, String importDecl) {}
    default void onContextCreated(String name) {}
    default void onContextSwitched(String from, String to) {}
    default void onReset(String context) {}
}
