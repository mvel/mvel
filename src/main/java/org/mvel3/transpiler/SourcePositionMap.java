package org.mvel3.transpiler;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record SourcePositionMap(int expressionStartLine, String originalExpression) {

    private static final Pattern GENERATED_FILE_REF = Pattern.compile(
            "org/mvel3/GeneratorEvaluator__\\w*\\.java\\s*\\((\\d+):(\\d+)\\)\\s*:\\s*");

    private static final Pattern GENERATED_CLASS_REF = Pattern.compile(
            "\\bclass\\s+org\\.mvel3\\.GeneratorEvaluator___?\\w*");

    public int mapGeneratedLineToExpressionLine(int generatedLine) {
        int offset = generatedLine - expressionStartLine;
        return Math.max(1, offset + 1);
    }

    public static String cleanJavacErrors(String javacErrors) {
        if (javacErrors == null) return "";
        String cleaned = GENERATED_FILE_REF.matcher(javacErrors).replaceAll("");
        cleaned = GENERATED_CLASS_REF.matcher(cleaned).replaceAll("the generated evaluator");
        return cleaned;
    }
}
