package org.mvel3.oopath;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteReturn;
import org.mvel.permuplate.PermuteTypeParam;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

public class PathBuilders {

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
                     body = "{ steps.add(new OOPathQuery.StepDef((java.util.function.Function<Object, Object>) (java.util.function.Function<?, ?>) traversal, null)); return new PathBuilder${i+1}<>(steps); }")
        @PermuteBody(when = "i == 8",
                     body = "{ throw new UnsupportedOperationException(\"Maximum path depth of 8 reached\"); }")
        public <Z> PathBuilder2<A, Z> path(
                @PermuteDeclr(type = "java.util.function.Function<${alpha(i)}, ? extends Iterable<Z>>", name = "traversal")
                Function<A, ? extends Iterable<Z>> traversal) {
            steps.add(new OOPathQuery.StepDef((Function<Object, Object>) (Function<?, ?>) traversal, null));
            return new PathBuilder2<>(steps);
        }

        @PermuteReturn(className = "PathBuilders.PathBuilder${i}",
                       typeArgs = "typeArgList(1, i, 'alpha')",
                       alwaysEmit = true)
        @PermuteBody(body = "{ if (steps.isEmpty()) throw new IllegalStateException(\"No step to filter\"); int last = steps.size() - 1; OOPathQuery.StepDef prev = steps.get(last); steps.set(last, new OOPathQuery.StepDef(prev.traversal(), predicate)); return this; }")
        public PathBuilder1<A> filter(
                @PermuteDeclr(type = "java.util.function.Predicate<${alpha(i)}>", name = "predicate")
                Predicate<A> predicate) {
            if (steps.isEmpty()) throw new IllegalStateException("No step to filter");
            int last = steps.size() - 1;
            OOPathQuery.StepDef prev = steps.get(last);
            steps.set(last, new OOPathQuery.StepDef(prev.traversal(), predicate));
            return this;
        }

        @SuppressWarnings({"unchecked", "varargs"})
        public <T> OOPathQuery<T> select(T... v) {
            Class<T> clazz = (Class<T>) v.getClass().getComponentType();
            return new OOPathQuery<>(new ArrayList<>(steps), clazz);
        }
    }
}
