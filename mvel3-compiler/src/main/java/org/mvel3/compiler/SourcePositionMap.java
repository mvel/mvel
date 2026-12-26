package org.mvel3.compiler;

public class SourcePositionMap {

    private final String mvelFile;
    private final int[] javaLineToMvelLine;

    public SourcePositionMap(String mvelFile, int[] javaLineToMvelLine) {
        this.mvelFile = mvelFile;
        this.javaLineToMvelLine = javaLineToMvelLine;
    }

    public String mvelFile() {
        return mvelFile;
    }

    public int mapJavaLineToMvel(int javaLine) {
        if (javaLine < 1 || javaLine >= javaLineToMvelLine.length) {
            return -1;
        }
        return javaLineToMvelLine[javaLine];
    }

    public int javaLineCount() {
        return javaLineToMvelLine.length - 1;
    }
}
