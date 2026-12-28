package org.mvel3.compiler;

import com.github.javaparser.printer.SourcePrinter;
import com.github.javaparser.printer.configuration.PrinterConfiguration;

import java.util.ArrayList;
import java.util.List;

class TrackingSourcePrinter extends SourcePrinter {

    private int currentMvelLine = -1;
    private final List<Integer> lineMapping = new ArrayList<>();

    TrackingSourcePrinter(PrinterConfiguration configuration) {
        super(configuration);
        lineMapping.add(0);
    }

    public void setCurrentMvelLine(int mvelLine) {
        this.currentMvelLine = mvelLine;
    }

    public int getCurrentMvelLine() {
        return currentMvelLine;
    }

    @Override
    public SourcePrinter println() {
        int javaLine = getCursor().line;
        while (lineMapping.size() <= javaLine) {
            lineMapping.add(currentMvelLine);
        }
        lineMapping.set(javaLine, currentMvelLine);
        return super.println();
    }

    @Override
    public SourcePrinter println(String arg) {
        print(arg);
        println();
        return this;
    }

    public int[] buildMapping() {
        int javaLine = getCursor().line;
        while (lineMapping.size() <= javaLine) {
            lineMapping.add(currentMvelLine);
        }
        return lineMapping.stream().mapToInt(Integer::intValue).toArray();
    }
}
