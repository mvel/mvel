package org.mvel3.units;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteAnnotation;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteParam;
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
}
