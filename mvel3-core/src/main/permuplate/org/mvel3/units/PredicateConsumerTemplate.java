package org.mvel3.units;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteAnnotation;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteOmit;
import org.mvel.permuplate.PermuteParam;
import org.mvel.permuplate.PermuteReturn;
import org.mvel.permuplate.PermuteTypeParam;
import org.mvel.permuplate.PermuteVar;

@Permute(varName = "i", from = "1", to = "8", className = "${F}${i}",
         inline = false, keepTemplate = false,
         extraVars = {@PermuteVar(varName = "F", values = {"Consumer", "Predicate"})},
         macros = {"method=${F == 'Consumer' ? 'accept' : 'test'}",
                   "ret=${F == 'Consumer' ? 'void' : 'boolean'}"})
@PermuteAnnotation("@FunctionalInterface")
public interface PredicateConsumerTemplate<
        @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A> {

    @PermuteDeclr(type = "${ret}", name = "${method}")
    void accept(@PermuteParam(varName = "k", from = "1", to = "${i}",
                               type = "${alpha(k)}", name = "${lower(k)}") A a);

    @PermuteOmit(when = "F == 'Consumer'")
    @PermuteReturn(className = "${F}${i}", typeArgs = "typeArgList(1, i, 'alpha')")
    @PermuteBody(body = "{ return (${typeArgList(1, i, 'lower')}) -> this.test(${typeArgList(1, i, 'lower')}) && other.test(${typeArgList(1, i, 'lower')}); }")
    default PredicateConsumerTemplate<A> and(
            @PermuteDeclr(type = "${F}${i}<${typeArgList(1, i, 'alpha')}>", name = "other")
            PredicateConsumerTemplate<A> other) {
        return (a) -> this.test(a) && other.test(a);
    }

    @PermuteOmit(when = "F == 'Consumer'")
    @PermuteReturn(className = "${F}${i}", typeArgs = "typeArgList(1, i, 'alpha')")
    @PermuteBody(body = "{ return (${typeArgList(1, i, 'lower')}) -> this.test(${typeArgList(1, i, 'lower')}) || other.test(${typeArgList(1, i, 'lower')}); }")
    default PredicateConsumerTemplate<A> or(
            @PermuteDeclr(type = "${F}${i}<${typeArgList(1, i, 'alpha')}>", name = "other")
            PredicateConsumerTemplate<A> other) {
        return (a) -> this.test(a) || other.test(a);
    }

    @PermuteOmit(when = "F == 'Consumer'")
    @PermuteReturn(className = "${F}${i}", typeArgs = "typeArgList(1, i, 'alpha')")
    @PermuteBody(body = "{ return (${typeArgList(1, i, 'lower')}) -> !this.test(${typeArgList(1, i, 'lower')}); }")
    default PredicateConsumerTemplate<A> negate() {
        return (a) -> !this.test(a);
    }

    @PermuteOmit(when = "F == 'Predicate'")
    @PermuteReturn(className = "${F}${i}", typeArgs = "typeArgList(1, i, 'alpha')")
    @PermuteBody(body = "{ return (${typeArgList(1, i, 'lower')}) -> { this.accept(${typeArgList(1, i, 'lower')}); after.accept(${typeArgList(1, i, 'lower')}); }; }")
    default PredicateConsumerTemplate<A> andThen(
            @PermuteDeclr(type = "${F}${i}<${typeArgList(1, i, 'alpha')}>", name = "after")
            PredicateConsumerTemplate<A> after) {
        return (a) -> { this.accept(a); after.accept(a); };
    }
}
