package org.mvel3.oopath;

import org.mvel3.units.BaseTuple;
import org.mvel3.units.Function2;
import org.mvel3.units.Predicate2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

public final class OOPathQuery<T> {

    private final List<StepDef> steps;
    private final Class<T> selectType;
    private final Function2<Object, BaseTuple, T> mapper;
    private Predicate<T> filter;

    OOPathQuery(List<StepDef> steps, Class<T> selectType) {
        this(steps, selectType, null);
    }

    OOPathQuery(List<StepDef> steps, Class<T> selectType, Function2<Object, BaseTuple, T> mapper) {
        this.steps = steps;
        this.selectType = selectType;
        this.mapper = mapper;
    }

    public OOPathQuery<T> where(Predicate<T> predicate) {
        this.filter = predicate;
        return this;
    }

    @SuppressWarnings("unchecked")
    public List<T> toList(Object root) {
        List<Pair> current = List.of(new Pair(root, new BaseTuple.Tuple0()));

        for (StepDef step : steps) {
            List<Pair> next = new ArrayList<>();
            for (Pair pair : current) {
                Iterable<?> children = step.traversal().apply(pair.element, pair.tuple);
                if (children == null) continue;
                for (Object child : children) {
                    if (child != null) {
                        if (step.filter() == null || step.filter().test(child, pair.tuple)) {
                            BaseTuple extended = extendTuple(pair.tuple, child);
                            next.add(new Pair(child, extended));
                        }
                    }
                }
            }
            current = next;
        }

        List<T> result = new ArrayList<>();
        if (mapper != null) {
            for (Pair pair : current) {
                T mapped = mapper.apply(pair.element, pair.tuple);
                if (filter == null || filter.test(mapped)) {
                    result.add(mapped);
                }
            }
        } else {
            for (Pair pair : current) {
                if (selectType.isInstance(pair.element)) {
                    T typed = selectType.cast(pair.element);
                    if (filter == null || filter.test(typed)) {
                        result.add(typed);
                    }
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    private static BaseTuple extendTuple(BaseTuple tuple, Object child) {
        return switch (tuple.size()) {
            case 0 -> new BaseTuple.Tuple1<>(child);
            case 1 -> new BaseTuple.Tuple2<>(tuple.get(0), child);
            case 2 -> new BaseTuple.Tuple3<>(tuple.get(0), tuple.get(1), child);
            case 3 -> new BaseTuple.Tuple4<>(tuple.get(0), tuple.get(1), tuple.get(2), child);
            case 4 -> new BaseTuple.Tuple5<>(tuple.get(0), tuple.get(1), tuple.get(2), tuple.get(3), child);
            case 5 -> new BaseTuple.Tuple6<>(tuple.get(0), tuple.get(1), tuple.get(2), tuple.get(3), tuple.get(4), child);
            case 6 -> new BaseTuple.Tuple7<>(tuple.get(0), tuple.get(1), tuple.get(2), tuple.get(3), tuple.get(4), tuple.get(5), child);
            case 7 -> new BaseTuple.Tuple8<>(tuple.get(0), tuple.get(1), tuple.get(2), tuple.get(3), tuple.get(4), tuple.get(5), tuple.get(6), child);
            default -> throw new IllegalStateException("Max path depth (8) exceeded");
        };
    }

    private record Pair(Object element, BaseTuple tuple) {}

    record StepDef(Function2<Object, BaseTuple, Iterable<?>> traversal, Predicate2<Object, BaseTuple> filter) {}
}
