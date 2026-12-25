package org.mvel3.oopath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

public final class OOPathQuery<T> {

    private final List<StepDef> steps;
    private final Class<T> selectType;
    private Predicate<T> filter;

    OOPathQuery(List<StepDef> steps, Class<T> selectType) {
        this.steps = steps;
        this.selectType = selectType;
    }

    public OOPathQuery<T> where(Predicate<T> predicate) {
        this.filter = predicate;
        return this;
    }

    @SuppressWarnings("unchecked")
    public List<T> toList(Object root) {
        List<Object> current = List.of(root);
        for (StepDef step : steps) {
            List<Object> next = new ArrayList<>();
            for (Object item : current) {
                Object value = step.traversal().apply(item);
                if (value instanceof Iterable<?> iter) {
                    for (Object child : iter) {
                        if (child != null) {
                            if (step.filter() == null || ((Predicate<Object>) step.filter()).test(child)) {
                                next.add(child);
                            }
                        }
                    }
                } else if (value != null) {
                    if (step.filter() == null || ((Predicate<Object>) step.filter()).test(value)) {
                        next.add(value);
                    }
                }
            }
            current = next;
        }
        List<T> result = new ArrayList<>();
        for (Object item : current) {
            if (selectType.isInstance(item)) {
                T typed = selectType.cast(item);
                if (filter == null || filter.test(typed)) {
                    result.add(typed);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    record StepDef(Function<Object, Object> traversal, Predicate<?> filter) {}
}
