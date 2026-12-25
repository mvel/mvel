package org.mvel3.oopath;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteReturn;
import org.mvel.permuplate.PermuteTypeParam;
import org.mvel3.units.BaseTuple;
import org.mvel3.units.Function2;
import org.mvel3.units.Predicate2;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

public class PathBuilders {

    @SuppressWarnings("unchecked")
    private static OOPathQuery.StepDef wrapStep(Function<?, ?> traversal, Predicate<?> filter) {
        Function2<Object, BaseTuple, Iterable<?>> fn2 = (a, ctx) -> {
            Object result = ((Function<Object, Object>) traversal).apply(a);
            if (result instanceof Iterable<?> iter) return iter;
            if (result == null) return List.of();
            return List.of(result);
        };
        Predicate2<Object, BaseTuple> flt2 = filter != null
                ? (a, ctx) -> ((Predicate<Object>) filter).test(a)
                : null;
        return new OOPathQuery.StepDef(fn2, flt2);
    }

    @Permute(varName = "i", from = "2", to = "8", className = "PathBuilder${i}",
             inline = true, keepTemplate = true)
    public static class PathBuilder1<
            @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A> {

        final List<OOPathQuery.StepDef> steps;

        PathBuilder1(List<OOPathQuery.StepDef> steps) {
            this.steps = steps;
        }

        @SuppressWarnings("unchecked")
        @PermuteReturn(when = "i < 8", className = "PathBuilders.PathBuilder${i+1}",
                       typeArgs = "typeArgList(1, i, 'alpha') + ', Z'",
                       alwaysEmit = true)
        @PermuteReturn(when = "i == 8", className = "PathBuilders.PathBuilder8",
                       typeArgs = "typeArgList(1, 8, 'alpha')",
                       alwaysEmit = true)
        @PermuteBody(when = "i < 8",
                     body = "{ steps.add(PathBuilders.wrapStep((java.util.function.Function<?, ?>) traversal, null)); return new PathBuilder${i+1}<>(steps); }")
        @PermuteBody(when = "i == 8",
                     body = "{ throw new UnsupportedOperationException(\"Maximum path depth of 8 reached\"); }")
        public <Z> PathBuilder2<A, Z> path(
                @PermuteDeclr(type = "java.util.function.Function<${alpha(i)}, ? extends Iterable<Z>>", name = "traversal")
                Function<A, ? extends Iterable<Z>> traversal) {
            steps.add(PathBuilders.wrapStep((Function<?, ?>) traversal, null));
            return new PathBuilder2<>(steps);
        }

        @PermuteReturn(className = "PathBuilders.PathBuilder${i}",
                       typeArgs = "typeArgList(1, i, 'alpha')",
                       alwaysEmit = true)
        @PermuteBody(body = "{ if (steps.isEmpty()) throw new IllegalStateException(\"No step to filter\"); int last = steps.size() - 1; OOPathQuery.StepDef prev = steps.get(last); org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple> pred2 = (a, ctx) -> ((java.util.function.Predicate) predicate).test(a); org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple> composed = prev.filter() == null ? pred2 : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx); steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed)); return this; }")
        public PathBuilder1<A> filter(
                @PermuteDeclr(type = "java.util.function.Predicate<${alpha(i)}>", name = "predicate")
                Predicate<A> predicate) {
            if (steps.isEmpty()) throw new IllegalStateException("No step to filter");
            int last = steps.size() - 1;
            OOPathQuery.StepDef prev = steps.get(last);
            @SuppressWarnings("unchecked")
            Predicate2<Object, BaseTuple> pred2 = (a, ctx) -> ((Predicate<Object>) predicate).test(a);
            Predicate2<Object, BaseTuple> composed = prev.filter() == null
                    ? pred2
                    : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx);
            steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed));
            return this;
        }

        @SuppressWarnings({"unchecked", "varargs"})
        public <T> OOPathQuery<T> select(T... v) {
            Class<T> clazz = (Class<T>) v.getClass().getComponentType();
            return new OOPathQuery<>(new ArrayList<>(steps), clazz);
        }
    }
}
