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

class ExtensionTypeCastingGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesTypeCastingUtilityClass() throws Exception {
        Path inputDir = tempDir.resolve("input");
        Path outputDir = tempDir.resolve("output");
        Files.createDirectories(inputDir);
        Files.createDirectories(outputDir);

        List<BaseNodeMetaModel> nodes = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .toList();

        SourceRoot inputSr = new SourceRoot(inputDir);
        SourceRoot outputSr = new SourceRoot(outputDir);

        new ExtensionTypeCastingGenerator(inputSr, outputSr, "org.mvel3.test", "TestExpressions", nodes).generate();
        outputSr.saveAll();

        Path outputFile = outputDir.resolve("org/mvel3/test/TestExpressions.java");
        assertThat(outputFile).exists();
        String result = Files.readString(outputFile);

        assertThat(result).contains("public static boolean isBigDecimalLiteralExpr(Expression e)");
        assertThat(result).contains("public static BigDecimalLiteralExpr asBigDecimalLiteralExpr(Expression e)");
        assertThat(result).contains("public static Optional<BigDecimalLiteralExpr> toBigDecimalLiteralExpr(Expression e)");
        assertThat(result).contains("public static void ifBigDecimalLiteralExpr(Expression e, Consumer<BigDecimalLiteralExpr> action)");
    }

    @Test
    void skipsAbstractNodes() throws Exception {
        Path inputDir = tempDir.resolve("input");
        Path outputDir = tempDir.resolve("output");
        Files.createDirectories(inputDir);
        Files.createDirectories(outputDir);

        List<BaseNodeMetaModel> nodes = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("AbstractContextStatement"))
                .toList();

        SourceRoot inputSr = new SourceRoot(inputDir);
        SourceRoot outputSr = new SourceRoot(outputDir);

        new ExtensionTypeCastingGenerator(inputSr, outputSr, "org.mvel3.test", "TestExpressions", nodes).generate();
        outputSr.saveAll();

        Path outputFile = outputDir.resolve("org/mvel3/test/TestExpressions.java");
        assertThat(outputFile).exists();
        String result = Files.readString(outputFile);
        assertThat(result).doesNotContain("AbstractContextStatement");
    }
}
