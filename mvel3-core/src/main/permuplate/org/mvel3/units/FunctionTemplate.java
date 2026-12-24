package org.mvel3.units;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteAnnotation;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteParam;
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
}
