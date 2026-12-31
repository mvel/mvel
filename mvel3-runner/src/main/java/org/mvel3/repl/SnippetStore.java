package org.mvel3.repl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SnippetStore {

    private final Map<SnippetId, Snippet> snippets = new LinkedHashMap<>();
    private int autoCounter = 0;

    public void add(Snippet snippet) {
        snippets.put(snippet.id(), snippet);
    }

    public Snippet get(SnippetId id) {
        return snippets.get(id);
    }

    public Snippet byName(String name) {
        return snippets.get(new SnippetId(name));
    }

    public boolean remove(SnippetId id) {
        return snippets.remove(id) != null;
    }

    public void replace(SnippetId id, Snippet snippet) {
        snippets.remove(id);
        snippets.put(id, snippet);
    }

    public List<Snippet> all() {
        return new ArrayList<>(snippets.values());
    }

    public SnippetId nextAutoId() {
        return new SnippetId("$" + (autoCounter + 1));
    }

    public SnippetId allocateAutoId() {
        return new SnippetId("$" + (++autoCounter));
    }

    public void clear() {
        snippets.clear();
        autoCounter = 0;
    }
}
