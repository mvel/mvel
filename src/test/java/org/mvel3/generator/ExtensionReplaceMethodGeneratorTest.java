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

class ExtensionReplaceMethodGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesReplaceForInfixOperatorExpr() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionReplaceMethodGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(tempDir.resolve(
                meta.getPackageName().replace('.', '/') + "/InfixOperatorExpr.java"));
        assertThat(result).contains("boolean replace(Node node, Node replacementNode)");
        assertThat(result).contains("setLeft(");
        assertThat(result).contains("setRight(");
        assertThat(result).contains("arguments");
        assertThat(result).contains("super.replace(node, replacementNode)");
    }

    @Test
    void skipsReplaceForNodeWithoutNodeProperties() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path pkg = tempDir.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Files.writeString(pkg.resolve("BigDecimalLiteralExpr.java"),
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class BigDecimalLiteralExpr extends LiteralStringValueExpr {\n" +
                "    public BigDecimalLiteralExpr() { super(null); }\n" +
                "}\n");

        SourceRoot sr = new SourceRoot(tempDir);
        new ExtensionReplaceMethodGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(tempDir.resolve(
                meta.getPackageName().replace('.', '/') + "/BigDecimalLiteralExpr.java"));
        assertThat(result).doesNotContain("boolean replace(");
    }

    private void writeInfixOperatorExprSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Files.writeString(pkg.resolve("InfixOperatorExpr.java"),
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.Expression;\n" +
                "import com.github.javaparser.ast.NodeList;\n" +
                "public class InfixOperatorExpr extends Expression {\n" +
                "    private Expression left;\n" +
                "    private Expression right;\n" +
                "    private Operator operator;\n" +
                "    private NodeList<Expression> arguments;\n" +
                "    private boolean imperfect;\n" +
                "    public enum Operator { AFTER, BEFORE }\n" +
                "}\n");
    }
}
