package org.mvel3.oopath;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteReturn;
import org.mvel.permuplate.PermuteTypeParam;
import org.mvel3.units.BaseTuple;
import org.mvel3.units.Function1;
import org.mvel3.units.Function2;
import org.mvel3.units.Predicate1;
import org.mvel3.units.Predicate2;

import java.util.ArrayList;
import java.util.List;

@Permute(varName = "i", from = "2", to = "8", className = "TypedPath${i}",
         inline = false, keepTemplate = false)
public class TypedPath<
        @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A> {

    final List<OOPathQuery.StepDef> steps;

    TypedPath(List<OOPathQuery.StepDef> steps) {
        this.steps = steps;
    }

    // --- path(): Iterable-returning traversal (erased) ---

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "TypedPath${i}",
                   typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    public TypedPath<A> path(Function1 traversal) {
        steps.add(PathBuilder1.makeStep(
                (a, ctx) -> (Iterable<?>) traversal.apply(a), null));
        return this;
    }

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "TypedPath${i}",
                   typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    public TypedPath<A> path(Function1 traversal, Predicate1 flt) {
        steps.add(PathBuilder1.makeStep(
                (a, ctx) -> (Iterable<?>) traversal.apply(a),
                (a, ctx) -> ((Predicate1) flt).test(a)));
        return this;
    }

    // --- pathArray(): array-returning traversal (erased) ---

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "TypedPath${i}",
                   typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    public TypedPath<A> pathArray(Function1 traversal) {
        steps.add(PathBuilder1.makeStep(
                (a, ctx) -> {
                    Object[] arr = (Object[]) ((Function1) traversal).apply(a);
                    return arr != null ? java.util.Arrays.asList(arr) : List.of();
                }, null));
        return this;
    }

    // --- pathSingle(): single-object null-safe traversal (erased) ---

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "TypedPath${i}",
                   typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    public TypedPath<A> pathSingle(Function1 traversal) {
        steps.add(PathBuilder1.makeStep(
                (a, ctx) -> {
                    Object v = ((Function1) traversal).apply(a);
                    return v != null ? List.of(v) : List.of();
                }, null));
        return this;
    }

    // --- filter(): erased predicates ---

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "TypedPath${i}",
                   typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    public TypedPath<A> filter(java.util.function.Predicate predicate) {
        if (steps.isEmpty()) throw new IllegalStateException("No step to filter");
        int last = steps.size() - 1;
        OOPathQuery.StepDef prev = steps.get(last);
        Predicate2<Object, BaseTuple> pred2 = (a, ctx) -> predicate.test(a);
        Predicate2<Object, BaseTuple> composed = prev.filter() == null
                ? pred2
                : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx);
        steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed));
        return this;
    }

    @SuppressWarnings("unchecked")
    @PermuteReturn(className = "TypedPath${i}",
                   typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
    public TypedPath<A> filter(Predicate2 predicate) {
        if (steps.isEmpty()) throw new IllegalStateException("No step to filter");
        int last = steps.size() - 1;
        OOPathQuery.StepDef prev = steps.get(last);
        Predicate2<Object, BaseTuple> pred2 = (Predicate2<Object, BaseTuple>) predicate;
        Predicate2<Object, BaseTuple> composed = prev.filter() == null
                ? pred2
                : (a, ctx) -> prev.filter().test(a, ctx) && pred2.test(a, ctx);
        steps.set(last, new OOPathQuery.StepDef(prev.traversal(), composed));
        return this;
    }

    // --- Terminal: fn() — typed with FunctionN, bridges via TupleN.map() ---

    @SuppressWarnings("unchecked")
    @PermuteBody(body = "{ return new OOPathQuery<>(new java.util.ArrayList<>(steps), null, (org.mvel3.units.Function2<Object, org.mvel3.units.BaseTuple, R>) (_leaf, tuple) -> (R) ((org.mvel3.units.BaseTuple.Tuple${i}) tuple).map(mapper)); }")
    public <R> OOPathQuery<R> fn(
            @PermuteDeclr(type = "org.mvel3.units.Function${i}<${typeArgList(1, i, 'alpha')}, R>",
                          name = "mapper")
            Function1<A, R> mapper) {return null;}

    // --- Terminal: select() ---

    @SuppressWarnings({"unchecked", "varargs"})
    public <T> OOPathQuery<T> select(T... v) {
        Class<T> clazz = (Class<T>) v.getClass().getComponentType();
        return new OOPathQuery<>(new ArrayList<>(steps), clazz);
    }
}
