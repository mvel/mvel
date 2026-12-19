package org.mvel3.imperfect.bayes;

import java.util.List;
import java.util.Map;

public interface StructureLearnerSpi {
    StructureResult pc(List<Map<String, String>> data, double alpha);
    StructureResult pc(List<Map<String, String>> data, IndependenceTest test, StructuralConstraints constraints);
    StructureResult hillClimbing(List<Map<String, String>> data);
    StructureResult hillClimbing(List<Map<String, String>> data, StructuralConstraints constraints, int restarts, long seed);
}
