package org.mvel3.compiler.backend;

import org.mvel3.compiler.SourcePositionMap;

import java.nio.file.Path;

public class SmapGenerator {

    public String generate(SourcePositionMap map, String outputClassName) {
        String mvelFileName = Path.of(map.mvelFile()).getFileName().toString();
        String javaFileName = outputClassName.substring(
                outputClassName.lastIndexOf('.') + 1) + ".java";

        StringBuilder sb = new StringBuilder();
        sb.append("SMAP\n");
        sb.append(javaFileName).append("\n");
        sb.append("MVEL\n");

        sb.append("*S MVEL\n");

        sb.append("*F\n");
        sb.append("+ 1 ").append(mvelFileName).append("\n");
        sb.append(map.mvelFile()).append("\n");

        sb.append("*L\n");
        appendLineMappings(sb, map);

        sb.append("*E\n");
        return sb.toString();
    }

    private void appendLineMappings(StringBuilder sb, SourcePositionMap map) {
        int javaLine = 1;
        while (javaLine <= map.javaLineCount()) {
            int mvelLine = map.mapJavaLineToMvel(javaLine);
            if (mvelLine < 0) {
                javaLine++;
                continue;
            }

            int runStart = javaLine;
            int runLength = 1;
            while (javaLine + runLength <= map.javaLineCount()
                    && map.mapJavaLineToMvel(javaLine + runLength) == mvelLine) {
                runLength++;
            }

            if (runLength == 1) {
                sb.append(mvelLine).append("#1:").append(runStart).append("\n");
            } else {
                sb.append(mvelLine).append("#1,").append(runLength)
                        .append(":").append(runStart).append("\n");
            }

            javaLine = runStart + runLength;
        }
    }
}
