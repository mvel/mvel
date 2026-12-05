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

class ExtensionAcceptGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesAcceptWithVisitExtensionNode() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeMinimalNodeSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionAcceptGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("visitExtensionNode(this, arg)");
        assertThat(result).contains("GenericVisitor");
        assertThat(result).contains("VoidVisitor");
        assertThat(result).doesNotContain("v.visit(this, arg)");
    }

    @Test
    void skipsAbstractNodes() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("AbstractContextStatement"))
                .findFirst().orElseThrow();

        Path pkg = tempDir.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path sourceFile = pkg.resolve(meta.getTypeName() + ".java");
        Files.writeString(sourceFile,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.stmt.Statement;\n" +
                "public abstract class AbstractContextStatement extends Statement {\n" +
                "}\n");

        SourceRoot sr = new SourceRoot(tempDir);
        new ExtensionAcceptGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).doesNotContain("visitExtensionNode");
    }

    private Path writeMinimalNodeSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path file = pkg.resolve(meta.getTypeName() + ".java");
        Files.writeString(file,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class " + meta.getTypeName() + " extends LiteralStringValueExpr {\n" +
                "    public " + meta.getTypeName() + "() { super(null); }\n" +
                "}\n");
        return file;
    }
}
