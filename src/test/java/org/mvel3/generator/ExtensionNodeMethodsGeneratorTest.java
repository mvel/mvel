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

class ExtensionNodeMethodsGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesCloneAndGetMetaModelForBigDecimalLiteralExpr() throws Exception {
        BaseNodeMetaModel bigDecimalMeta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeMinimalNodeSource(tempDir, bigDecimalMeta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionNodeMethodsGenerator(sr, List.of(bigDecimalMeta), "MvelMetaModel").generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("getMetaModel()");
        assertThat(result).contains("clone()");
        assertThat(result).contains("MvelMetaModel");
        assertThat(result).contains("@Generated");
    }

    private Path writeMinimalNodeSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path file = pkg.resolve(meta.getTypeName() + ".java");
        Files.writeString(file,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class BigDecimalLiteralExpr extends LiteralStringValueExpr {\n" +
                "    public BigDecimalLiteralExpr() { super(null); }\n" +
                "}\n");
        return file;
    }
}
