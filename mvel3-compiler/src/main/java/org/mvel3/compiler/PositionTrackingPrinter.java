package org.mvel3.compiler;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.printer.TrackingSourcePrinter;
import com.github.javaparser.printer.configuration.DefaultPrinterConfiguration;
import com.github.javaparser.printer.configuration.PrinterConfiguration;
import org.mvel3.parser.printer.MVELPrintVisitor;

public class PositionTrackingPrinter {

    public Result print(CompilationUnit cu, String mvelFile) {
        PrinterConfiguration config = new DefaultPrinterConfiguration();
        TrackingSourcePrinter trackingPrinter = new TrackingSourcePrinter(config);
        PositionTrackingVisitor visitor = new PositionTrackingVisitor(config, trackingPrinter);

        cu.accept(visitor, null);

        String javaSource = trackingPrinter.toString();
        int[] mapping = trackingPrinter.buildMapping();
        SourcePositionMap sourceMap = new SourcePositionMap(mvelFile, mapping);

        return new Result(javaSource, sourceMap);
    }

    public record Result(String javaSource, SourcePositionMap sourceMap) {}

    private static class PositionTrackingVisitor extends MVELPrintVisitor {

        private final TrackingSourcePrinter trackingPrinter;

        PositionTrackingVisitor(PrinterConfiguration config, TrackingSourcePrinter printer) {
            super(config, printer);
            this.trackingPrinter = printer;
        }

        private void recordPosition(Node n) {
            if (n.getRange().isPresent()) {
                trackingPrinter.setCurrentMvelLine(n.getRange().get().begin.line);
            } else {
                int outputLine     = trackingPrinter.getCursor().line;
                int descendantLine = findFirstChildLine(n);
                if (descendantLine > 0 && descendantLine <= outputLine) {
                    trackingPrinter.setCurrentMvelLine(descendantLine);
                } else {
                    trackingPrinter.setCurrentMvelLine(outputLine);
                }
            }
        }

        private int findFirstChildLine(Node n) {
            for (Node child : n.getChildNodes()) {
                if (child.getRange().isPresent()) {
                    return child.getRange().get().begin.line;
                }
            }
            for (Node child : n.getChildNodes()) {
                int line = findFirstChildLine(child);
                if (line > 0) {
                    return line;
                }
            }
            return -1;
        }


        @Override
        public void visit(CompilationUnit n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(ClassOrInterfaceDeclaration n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(MethodDeclaration n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(ConstructorDeclaration n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(FieldDeclaration n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.ExpressionStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.ReturnStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.IfStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.ForStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.ForEachStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.WhileStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.ThrowStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.TryStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.SwitchStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.expr.VariableDeclarationExpr n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }

        @Override
        public void visit(com.github.javaparser.ast.stmt.BlockStmt n, Void arg) {
            recordPosition(n);
            super.visit(n, arg);
        }
    }
}
