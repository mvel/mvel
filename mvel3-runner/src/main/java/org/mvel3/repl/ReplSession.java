package org.mvel3.repl;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReplSession {

    private final MvelContext delegate;

    public ReplSession() {
        this.delegate = new MvelContext("default", new ArrayList<>());
    }

    public SnippetResult submit(String input) {
        return delegate.submit(input);
    }

    public ImpactReport remove(SnippetId id) {
        return delegate.remove(id);
    }

    public Map<String, Object> variables() {
        return delegate.variables();
    }

    public List<Snippet> snippets() {
        return delegate.snippets();
    }

    public Set<String> imports() {
        return delegate.imports();
    }

    public Set<SnippetId> dependentsOf(SnippetId id) {
        return delegate.dependentsOf(id);
    }

    public void reset() {
        delegate.reset();
    }

    public LoadResult loadFile(Path path) {
        return delegate.loadFile(path);
    }

    public LoadResult loadJson(Path path) {
        return delegate.loadJson(path);
    }

    public LoadResult loadMvel(Path path) {
        return delegate.loadMvel(path);
    }
}
