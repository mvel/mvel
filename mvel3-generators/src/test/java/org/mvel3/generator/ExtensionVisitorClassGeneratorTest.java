package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import com.github.javaparser.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExtensionVisitorClassGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesAllTenVisitorClasses() throws Exception {
        Path inputDir = tempDir.resolve("input");
        Path outputDir = tempDir.resolve("output");
        Files.createDirectories(inputDir);
        Files.createDirectories(outputDir);

        List<BaseNodeMetaModel> nodes = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .toList();

        SourceRoot inputSr = new SourceRoot(inputDir);
        SourceRoot outputSr = new SourceRoot(outputDir);
        String pkg = "org.mvel3.test.visitor";

        new ExtensionVisitorClassGenerator(inputSr, outputSr, pkg, "Mvel", "", nodes).generate();
        outputSr.saveAll();

        Path pkgDir = outputDir.resolve("org/mvel3/test/visitor");
        assertThat(pkgDir.resolve("MvelGenericVisitor.java")).exists();
        assertThat(pkgDir.resolve("MvelVoidVisitor.java")).exists();
        assertThat(pkgDir.resolve("MvelCloneVisitor.java")).exists();
        assertThat(pkgDir.resolve("MvelVoidVisitorAdapter.java")).exists();
        assertThat(pkgDir.resolve("MvelGenericVisitorAdapter.java")).exists();
        assertThat(pkgDir.resolve("MvelGenericVisitorWithDefaults.java")).exists();
        assertThat(pkgDir.resolve("MvelVoidVisitorWithDefaults.java")).exists();
        assertThat(pkgDir.resolve("MvelEqualsVisitor.java")).exists();
        assertThat(pkgDir.resolve("MvelHashCodeVisitor.java")).exists();
        assertThat(pkgDir.resolve("MvelModifierVisitor.java")).exists();
    }

    @Test
    void genericVisitorInterfaceContainsVisitMethod() throws Exception {
        Path inputDir = tempDir.resolve("input");
        Path outputDir = tempDir.resolve("output");
        Files.createDirectories(inputDir);
        Files.createDirectories(outputDir);

        List<BaseNodeMetaModel> nodes = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .toList();

        SourceRoot inputSr = new SourceRoot(inputDir);
        SourceRoot outputSr = new SourceRoot(outputDir);

        new ExtensionVisitorClassGenerator(inputSr, outputSr, "org.mvel3.test.visitor", "Mvel", "", nodes).generate();
        outputSr.saveAll();

        String result = Files.readString(outputDir.resolve("org/mvel3/test/visitor/MvelGenericVisitor.java"));
        assertThat(result).contains("extends GenericVisitor<R, A>");
        assertThat(result).contains("R visit(BigDecimalLiteralExpr n, A arg)");
    }

    @Test
    void layeredPrefixResolvesParentImport() throws Exception {
        Path inputDir = tempDir.resolve("input");
        Path outputDir = tempDir.resolve("output");
        Files.createDirectories(inputDir);
        Files.createDirectories(outputDir);

        List<BaseNodeMetaModel> nodes = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .toList();

        SourceRoot inputSr = new SourceRoot(inputDir);
        SourceRoot outputSr = new SourceRoot(outputDir);

        new ExtensionVisitorClassGenerator(inputSr, outputSr, "org.mvel3.test.visitor", "Drl", "Mvel", nodes).generate();
        outputSr.saveAll();

        String result = Files.readString(outputDir.resolve("org/mvel3/test/visitor/DrlGenericVisitor.java"));
        assertThat(result).contains("extends MvelGenericVisitor<R, A>");
        assertThat(result).contains("import org.mvel3.test.visitor.MvelGenericVisitor");
    }

    @Test
    void cloneVisitorContainsFieldCloning() throws Exception {
        Path inputDir = tempDir.resolve("input");
        Path outputDir = tempDir.resolve("output");
        Files.createDirectories(inputDir);
        Files.createDirectories(outputDir);

        List<BaseNodeMetaModel> nodes = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("NullSafeMethodCallExpr"))
                .toList();

        SourceRoot inputSr = new SourceRoot(inputDir);
        SourceRoot outputSr = new SourceRoot(outputDir);

        new ExtensionVisitorClassGenerator(inputSr, outputSr, "org.mvel3.test.visitor", "Mvel", "", nodes).generate();
        outputSr.saveAll();

        String result = Files.readString(outputDir.resolve("org/mvel3/test/visitor/MvelCloneVisitor.java"));
        assertThat(result).contains("visit(NullSafeMethodCallExpr n, Object arg)");
        assertThat(result).contains("cloneNode");
        assertThat(result).contains("copyData(n, r)");
    }
}
