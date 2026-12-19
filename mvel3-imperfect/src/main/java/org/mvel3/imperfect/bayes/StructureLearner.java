package org.mvel3.imperfect.bayes;

import java.util.List;
import java.util.Map;

public final class StructureLearner {

    private StructureLearner() {}

    public static final StructureLearnerSpi SPI = new StructureLearnerSpi() {
        @Override
        public StructureResult pc(List<Map<String, String>> data, double alpha) {
            return StructureLearner.pc(data, alpha);
        }
        @Override
        public StructureResult pc(List<Map<String, String>> data, IndependenceTest test, StructuralConstraints constraints) {
            return StructureLearner.pc(data, test, constraints);
        }
        @Override
        public StructureResult hillClimbing(List<Map<String, String>> data) {
            return StructureLearner.hillClimbing(data);
        }
        @Override
        public StructureResult hillClimbing(List<Map<String, String>> data, StructuralConstraints constraints, int restarts, long seed) {
            return StructureLearner.hillClimbing(data, constraints, restarts, seed);
        }
    };

    public static StructureResult pc(List<Map<String, String>> data,
                                      IndependenceTest test,
                                      StructuralConstraints constraints) {
        return PcAlgorithm.learn(data, test, constraints);
    }

    public static StructureResult pc(List<Map<String, String>> data,
                                      double alpha) {
        return PcAlgorithm.learn(data, IndependenceTest.adaptive(alpha),
            StructuralConstraints.none());
    }

    public static StructureResult hillClimbing(
            List<Map<String, String>> data,
            StructuralConstraints constraints,
            int restarts, long seed) {
        return HillClimbingSearch.learn(data, constraints, restarts, seed);
    }

    public static StructureResult hillClimbing(List<Map<String, String>> data) {
        return HillClimbingSearch.learn(data, StructuralConstraints.none(),
            5, System.nanoTime());
    }
}
