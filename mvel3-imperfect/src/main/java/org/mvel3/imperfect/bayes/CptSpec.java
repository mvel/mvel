package org.mvel3.imperfect.bayes;

import java.util.List;

public sealed interface CptSpec {
    record DirectCpt(double[][] values) implements CptSpec {
        public DirectCpt {
            values = values.clone();
        }
    }

    record NoisyOr(List<ParentInfluence> parentInfluences, double leak) implements CptSpec {
        public NoisyOr {
            parentInfluences = List.copyOf(parentInfluences);
        }
    }

    record Uniform() implements CptSpec {}

    record NoisyMax(List<NoisyMaxParent> parents, double[] leak) implements CptSpec {
        public NoisyMax {
            parents = List.copyOf(parents);
            leak    = leak.clone();
        }
    }

}
