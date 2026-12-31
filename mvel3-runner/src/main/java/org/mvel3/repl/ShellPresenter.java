package org.mvel3.repl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

public class ShellPresenter implements ShellListener {

    public interface View {
        void onStateChanged();
    }

    private final MvelShell shell;
    private final FilterState filterState = new FilterState();
    private final Map<SnippetId, Snippet> snippetsByOrder = new LinkedHashMap<>();
    private final List<View> views = new CopyOnWriteArrayList<>();
    private SnippetId selectedId;

    public ShellPresenter(MvelShell shell) {
        this.shell = shell;
    }

    public List<FormattedEntry> entries() {
        Set<SnippetId> deps = selectedDependencies();
        Set<SnippetId> dependents = selectedDependents();

        List<FormattedEntry> result = new ArrayList<>();
        for (Snippet s : snippetsByOrder.values()) {
            if (!filterState.isVisible(s.kind())) continue;
            String displayValue = s.value() != null
                    ? ShellCommandHandler.formatValue(s.value()) : "";
            String displayType = s.type() != null && s.type() != void.class
                    ? s.type().getSimpleName() : "";
            result.add(new FormattedEntry(
                    s.id(), s.kind(), s.id().name(),
                    displayValue, displayType, s.createdAt(),
                    deps.contains(s.id()), dependents.contains(s.id())));
        }
        return Collections.unmodifiableList(result);
    }

    public void toggleFilter(SnippetKind kind) {
        filterState.toggle(kind);
        notifyViews();
    }

    public FilterState filterState() {
        return filterState;
    }

    public void select(SnippetId id) {
        this.selectedId = id;
        notifyViews();
    }

    public SnippetId selectedId() {
        return selectedId;
    }

    public Set<SnippetId> selectedDependencies() {
        if (selectedId == null) return Set.of();
        return shell.activeContext().dependentsOf(selectedId);
    }

    public Set<SnippetId> selectedDependents() {
        if (selectedId == null) return Set.of();
        Set<SnippetId> result = new HashSet<>();
        for (Snippet s : snippetsByOrder.values()) {
            if (shell.activeContext().dependentsOf(s.id()).contains(selectedId)) {
                result.add(s.id());
            }
        }
        return result;
    }

    public void addView(View view) {
        views.add(view);
    }

    // --- ShellListener ---

    @Override
    public void onSnippetAdded(String context, Snippet snippet) {
        snippetsByOrder.put(snippet.id(), snippet);
        notifyViews();
    }

    @Override
    public void onSnippetRemoved(String context, ImpactReport impact) {
        snippetsByOrder.remove(impact.target());
        if (selectedId != null && selectedId.equals(impact.target())) {
            selectedId = null;
        }
        notifyViews();
    }

    @Override
    public void onSnippetRedefined(String context, Snippet old,
            Snippet replacement, List<Snippet> invalidated) {
        snippetsByOrder.remove(old.id());
        snippetsByOrder.put(replacement.id(), replacement);
        for (Snippet inv : invalidated) {
            snippetsByOrder.put(inv.id(), inv.withStatus(SnippetStatus.INVALIDATED));
        }
        notifyViews();
    }

    @Override
    public void onVariableChanged(String context, String name,
            Object value, Class<?> type) {
        // Variable changes are reflected via snippets; no separate action needed
    }

    @Override
    public void onReset(String context) {
        snippetsByOrder.clear();
        selectedId = null;
        notifyViews();
    }

    private void notifyViews() {
        for (View v : views) {
            v.onStateChanged();
        }
    }
}
