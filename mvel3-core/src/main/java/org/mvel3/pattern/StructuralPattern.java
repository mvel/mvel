package org.mvel3.pattern;

import java.util.List;
import java.util.Optional;

public record StructuralPattern(
    List<FieldPredicate> fieldPredicates,
    Optional<WhereGuard> whereGuard
) {}
