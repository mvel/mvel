package org.mvel3.graph.tinkerpop;

import org.apache.tinkerpop.gremlin.structure.Direction;
import org.apache.tinkerpop.gremlin.structure.Edge;
import org.apache.tinkerpop.gremlin.structure.Vertex;
import org.mvel3.trait.DataAccessor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class TinkerPopDataAccessor implements DataAccessor {

    @Override
    public String getTypeName(Object target) {
        return ((Vertex) target).label();
    }

    @Override
    public Object get(Object target, String property) {
        Vertex vertex = (Vertex) target;

        Iterator<Edge> edges = vertex.edges(Direction.OUT, property);
        if (edges.hasNext()) {
            List<Vertex> targets = new ArrayList<>();
            while (edges.hasNext()) {
                targets.add(edges.next().inVertex());
            }
            return targets;
        }

        var vp = vertex.property(property);
        return vp.isPresent() ? vp.value() : null;
    }

    @Override
    public void set(Object target, String property, Object value) {
        ((Vertex) target).property(property, value);
    }

    @Override
    public boolean has(Object target, String property) {
        Vertex vertex = (Vertex) target;
        if (vertex.property(property).isPresent()) return true;
        return vertex.edges(Direction.OUT, property).hasNext();
    }

    @Override
    public Set<String> propertyNames(Object target) {
        Vertex vertex = (Vertex) target;
        Set<String> names = new LinkedHashSet<>(vertex.keys());
        Iterator<Edge> edges = vertex.edges(Direction.OUT);
        while (edges.hasNext()) {
            names.add(edges.next().label());
        }
        return names;
    }
}
