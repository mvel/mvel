package org.mvel3.imperfect.bayes;

public record StructuralConflict(
    String from,
    String to,
    ConflictType type,
    String priorRationale,
    String dataRationale,
    String resolution
) {}
