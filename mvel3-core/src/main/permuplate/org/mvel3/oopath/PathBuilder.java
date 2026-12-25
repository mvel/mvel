package org.mvel3.oopath;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteOmit;
import org.mvel.permuplate.PermuteReturn;
import org.mvel.permuplate.PermuteTypeParam;
import org.mvel3.units.BaseTuple;
import org.mvel3.units.Function1;
import org.mvel3.units.Function2;
import org.mvel3.units.Predicate1;
import org.mvel3.units.Predicate2;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

@Permute(varName = "i", from = "2", to = "8", className = "PathBuilder${i}",
         inline = false, keepTemplate = true)
public class PathBuilder1<
        @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A> {

    final List<OOPathQuery.StepDef> steps;

    PathBuilder1(List<OOPathQuery.StepDef> steps) {
        this.steps = steps;
    }

    @SuppressWarnings("unchecked")
    static OOPathQuery.StepDef makeStep(Function2<Object, BaseTuple, Iterable<?>> traversal, Predicate2<Object, BaseTuple> filter) {
        return new OOPathQuery.StepDef(traversal, filter);
    }

    // --- path(): Iterable-returning traversal ---

    @SuppressWarnings("unchecked")
    @PermuteOmit(when = "i == 8")
    @PermuteReturn(when = "i < 8", className = "PathBuilder${i+1}", typeArgs = "typeArgList(1, i, 'alpha') + ', Z'", alwaysEmit = true)
    @PermuteBody(when = "i < 8", body = "{ steps.add(PathBuilder1.makeStep((a, ctx) -> (Iterable<?>) ((org.mvel3.units.Function1) traversal).apply(a), null)); return new PathBuilder${i+1}<>(steps); }")
    public <Z> PathBuilder2<A, Z> path(
            @PermuteDeclr(type = "org.mvel3.units.Function1<${alpha(i)}, ? extends Iterable<Z>>", name = "traversal")
            Function1<A, ? extends Iterable<Z>> traversal) {
        steps.add(PathBuilder1.makeStep((a, ctx) -> (Iterable<?>) ((Function1) traversal).apply(a), null));
        return new PathBuilder2<>(steps);
    }

    // path() with inline filter
    @SuppressWarnings("unchecked")
    @PermuteOmit(when = "i == 8")
    @PermuteReturn(when = "i < 8", className = "PathBuilder${i+1}", typeArgs = "typeArgList(1, i, 'alpha') + ', Z'", alwaysEmit = true)
    @PermuteBody(when = "i < 8", body = "{ steps.add(PathBuilder1.makeStep((a, ctx) -> (Iterable<?>) ((org.mvel3.units.Function1) traversal).apply(a), (a, ctx) -> ((org.mvel3.units.Predicate1) flt).test(a))); return new PathBuilder${i+1}<>(steps); }")
    public <Z> PathBuilder2<A, Z> path(
            @PermuteDeclr(type = "org.mvel3.units.Function1<${alpha(i)}, ? extends Iterable<Z>>", name = "traversal")
            Function1<A, ? extends Iterable<Z>> traversal,
            @PermuteDeclr(type = "org.mvel3.units.Predicate1<Z>", name = "flt")
            Predicate1<Z> flt) {
        steps.add(PathBuilder1.makeStep((a, ctx) -> (Iterable<?>) ((Function1) traversal).apply(a), (a, ctx) -> ((Predicate1) flt).test(a)));
        return new PathBuilder2<>(steps);
    }

    // --- pathArray(): array-returning traversal ---

    @SuppressWarnings("unchecked")
    @PermuteOmit(when = "i == 8")
    @PermuteReturn(when = "i < 8", className = "PathBuilder${i+1}", typeArgs = "typeArgList(1, i, 'alpha') + ', Z'", alwaysEmit = true)
    @PermuteBody(when = "i < 8", body = "{ steps.add(PathBuilder1.makeStep((a, ctx) -> { Object[] arr = (Object[]) ((org.mvel3.units.Function1) traversal).apply(a); return arr != null ? java.util.Arrays.asList(arr) : java.util.List.of(); }, null)); return new PathBuilder${i+1}<>(steps); }")
    public <Z> PathBuilder2<A, Z> pathArray(
            @PermuteDeclr(type = "org.mvel3.units.Function1<${alpha(i)}, Z[]>", name = "traversal")
            Function1<A, Z[]> traversal) {
        steps.add(PathBuilder1.makeStep((a, ctx) -> { Object[] arr = (Object[]) ((Function1) traversal).apply(a); return arr != null ? Arrays.asList(arr) : List.of(); }, null));
        return new PathBuilder2<>(steps);
    }

    // --- pathSingle(): single-object null-safe traversal ---

    @SuppressWarnings("unchecked")
    @PermuteOmit(when = "i == 8")
    @PermuteReturn(when = "i < 8", className = "PathBuilder${i+1}", typeArgs = "typeArgList(1, i, 'alpha') + ', Z'", alwaysEmit = true)
    @PermuteBody(when = "i < 8", body = "{ steps.add(PathBuilder1.makeStep((a, ctx) -> { Object v = ((org.mvel3.units.Function1) traversal).apply(a); return v != null ? java.util.List.of(v) : java.util.List.of(); }, null)); return new PathBuilder${i+1}<>(steps); }")
    public <Z> PathBuilder2<A, Z> pathSingle(
            @PermuteDeclr(type = "org.mvel3.units.Function1<${alpha(i)}, Z>", name = "traversal")
            Function1<A, Z> traversal) {
        steps.add(PathBuilder1.makeStep((a, ctx) -> { Object v = ((Function1) traversal).apply(a); return v != null ? List.of(v) : List.of(); }, null));
        return new PathBuilder2<>(steps);
    }

    // --- filter(): element-only and context-aware ---

    @PermuteReturn(className = "PathBuilder${i}", typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    @PermuteBody(body = "{ if (steps.isEmpty()) throw new IllegalStateException(\"No step to filter\"); int last = steps.size() - 1; OOPathQuery.StepDef prev = steps.get(last); org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple> pred2 = (a, ctx) -> ((java.util.function.Predicate) predicate).test(a); org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple> composed = prev.filter() == null ? pred2 : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx); steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed)); return this; }")
    public PathBuilder1<A> filter(
            @PermuteDeclr(type = "java.util.function.Predicate<${alpha(i)}>", name = "predicate")
            Predicate<A> predicate) {
        if (steps.isEmpty()) throw new IllegalStateException("No step to filter");
        int last = steps.size() - 1;
        OOPathQuery.StepDef prev = steps.get(last);
        @SuppressWarnings("unchecked")
        Predicate2<Object, BaseTuple> pred2 = (a, ctx) -> ((Predicate<Object>) predicate).test(a);
        Predicate2<Object, BaseTuple> composed = prev.filter() == null ? pred2 : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx);
        steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed));
        return this;
    }

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "PathBuilder${i}", typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    @PermuteBody(body = "{ if (steps.isEmpty()) throw new IllegalStateException(\"No step to filter\"); int last = steps.size() - 1; OOPathQuery.StepDef prev = steps.get(last); org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple> pred2 = (org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple>) (org.mvel3.units.Predicate2<?, ?>) predicate; org.mvel3.units.Predicate2<Object, org.mvel3.units.BaseTuple> composed = prev.filter() == null ? pred2 : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx); steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed)); return this; }")
    public PathBuilder1<A> filter(
            @PermuteDeclr(type = "org.mvel3.units.Predicate2<${alpha(i)}, org.mvel3.units.BaseTuple>", name = "predicate")
            Predicate2<A, BaseTuple> predicate) {
        if (steps.isEmpty()) throw new IllegalStateException("No step to filter");
        int last = steps.size() - 1;
        OOPathQuery.StepDef prev = steps.get(last);
        Predicate2<Object, BaseTuple> pred2 = (Predicate2<Object, BaseTuple>) (Predicate2<?, ?>) predicate;
        Predicate2<Object, BaseTuple> composed = prev.filter() == null ? pred2 : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx);
        steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed));
        return this;
    }

    // --- Terminal operations ---

    @SuppressWarnings({"unchecked", "varargs"})
    public <T> OOPathQuery<T> select(T... v) {
        Class<T> clazz = (Class<T>) v.getClass().getComponentType();
        return new OOPathQuery<>(new ArrayList<>(steps), clazz);
    }

    @SuppressWarnings("unchecked")
    public <R> OOPathQuery<R> fn(
            @PermuteDeclr(type = "org.mvel3.units.Function2<${alpha(i)}, org.mvel3.units.BaseTuple, R>", name = "mapper")
            Function2<A, BaseTuple, R> mapper) {
        return new OOPathQuery<>(new ArrayList<>(steps), null, (Function2<Object, BaseTuple, R>) (Function2<?, ?, ?>) mapper);
    }
// --- pathN() type-safe countdown entry points ---

    @PermuteOmit(when = "true")
    public <B, C> TypedPath2<B, C> path2() {
        return new TypedPath2<>(new java.util.ArrayList<>(steps));
    }

    @PermuteOmit(when = "true")
    public <B, C, D> TypedPath3<B, C, D> path3() {
        return new TypedPath3<>(new java.util.ArrayList<>(steps));
    }

    @PermuteOmit(when = "true")
    public <B, C, D, E> TypedPath4<B, C, D, E> path4() {
        return new TypedPath4<>(new java.util.ArrayList<>(steps));
    }

    @PermuteOmit(when = "true")
    public <B, C, D, E, F> TypedPath5<B, C, D, E, F> path5() {
        return new TypedPath5<>(new java.util.ArrayList<>(steps));
    }

    @PermuteOmit(when = "true")
    public <B, C, D, E, F, G> TypedPath6<B, C, D, E, F, G> path6() {
        return new TypedPath6<>(new java.util.ArrayList<>(steps));
    }

    @PermuteOmit(when = "true")
    public <B, C, D, E, F, G, H> TypedPath7<B, C, D, E, F, G, H> path7() {
        return new TypedPath7<>(new java.util.ArrayList<>(steps));
    }

    @PermuteOmit(when = "true")
    public <B, C, D, E, F, G, H, I> TypedPath8<B, C, D, E, F, G, H, I> path8() {
        return new TypedPath8<>(new java.util.ArrayList<>(steps));
    }

}
