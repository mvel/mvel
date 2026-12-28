package org.mvel3.compiler;

public record MvelDiagnostic(
        Severity severity, Phase phase, String file,
        int line, int column, String errorCode, String message
) {
    public enum Severity { ERROR, WARNING, INFO }
    public enum Phase { PARSE, SCHEMA_DISCOVERY, SIGNATURE_EXTRACTION,
                        SEMANTIC_ANALYSIS, CODEGEN, JAVAC, BYTECODE }
}
