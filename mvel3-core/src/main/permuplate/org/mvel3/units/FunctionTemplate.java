package org.mvel3.units;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteAnnotation;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteOmit;
import org.mvel.permuplate.PermuteParam;
import org.mvel.permuplate.PermuteReturn;
import org.mvel.permuplate.PermuteTypeParam;

@Permute(varName = "i", from = "1", to = "8", className = "Function${i}",
         inline = false, keepTemplate = false)
@PermuteAnnotation("@FunctionalInterface")
public interface FunctionTemplate<
        @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A,
        R> {

    @PermuteDeclr(type = "R", name = "apply")
    R apply(@PermuteParam(varName = "k", from = "1", to = "${i}",
                           type = "${alpha(k)}", name = "${lower(k)}") A a);

    @PermuteReturn(className = "Function${i}", typeArgs = "typeArgList(1, i, 'alpha') + ', V'")
    @PermuteBody(body = "{ return (${typeArgList(1, i, 'lower')}) -> after.apply(this.apply(${typeArgList(1, i, 'lower')})); }")
    default <V> Function1<A, V> andThen(Function1<? super R, ? extends V> after) {
        return (a) -> after.apply(this.apply(a));
    }

    @PermuteOmit(when = "i > 1")
    default <V> Function1<V, R> compose(Function1<? super V, ? extends A> before) {
        return v -> this.apply(before.apply(v));
    }
}
