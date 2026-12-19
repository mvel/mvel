package org.mvel3.imperfect.bayes;

public record EdgeResolution(
    String from,
    String to,
    EdgeProvenance provenance,
    String rationale
) {}
