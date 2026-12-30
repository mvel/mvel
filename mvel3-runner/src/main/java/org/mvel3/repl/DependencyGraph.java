package org.mvel3.repl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DependencyGraph {

    private final Map<SnippetId, Set<SnippetId>> dependsOn = new HashMap<>();
    private final Map<SnippetId, Set<SnippetId>> dependedBy = new HashMap<>();

    public void addDependency(SnippetId from, SnippetId to) {
        dependsOn.computeIfAbsent(from, k -> new LinkedHashSet<>()).add(to);
        dependedBy.computeIfAbsent(to, k -> new LinkedHashSet<>()).add(from);
    }

    public Set<SnippetId> dependentsOf(SnippetId id) {
        return Collections.unmodifiableSet(dependedBy.getOrDefault(id, Set.of()));
    }

    public Set<SnippetId> dependenciesOf(SnippetId id) {
        return Collections.unmodifiableSet(dependsOn.getOrDefault(id, Set.of()));
    }

    public ImpactReport impactOf(SnippetId id) {
        List<SnippetId> invalidated = new ArrayList<>();
        Set<SnippetId> visited = new HashSet<>();
        visited.add(id);
        collectTransitiveDependents(id, invalidated, visited);
        return new ImpactReport(id, invalidated);
    }

    private void collectTransitiveDependents(SnippetId id,
            List<SnippetId> result, Set<SnippetId> visited) {
        for (SnippetId dep : dependentsOf(id)) {
            if (visited.add(dep)) {
                result.add(dep);
                collectTransitiveDependents(dep, result, visited);
            }
        }
    }

    public void remove(SnippetId id) {
        Set<SnippetId> deps = dependsOn.remove(id);
        if (deps != null) {
            for (SnippetId dep : deps) {
                Set<SnippetId> set = dependedBy.get(dep);
                if (set != null) {
                    set.remove(id);
                }
            }
        }
        Set<SnippetId> revDeps = dependedBy.remove(id);
        if (revDeps != null) {
            for (SnippetId dep : revDeps) {
                Set<SnippetId> set = dependsOn.get(dep);
                if (set != null) {
                    set.remove(id);
                }
            }
        }
    }

    public void clear() {
        dependsOn.clear();
        dependedBy.clear();
    }

    public int size() {
        return dependsOn.size() + dependedBy.size();
    }
}
