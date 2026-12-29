package org.mvel3.generator;

import com.github.javaparser.metamodel.BaseNodeMetaModel;
import org.mvel3.parser.ast.metamodel.MvelMetaModel;
import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExtensionPropertyGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesGettersAndSettersForInfixOperatorExpr() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("getLeft()");
        assertThat(result).contains("setLeft(");
        assertThat(result).contains("getRight()");
        assertThat(result).contains("setRight(");
        assertThat(result).contains("getOperator()");
        assertThat(result).contains("setOperator(");
        assertThat(result).contains("getArguments()");
        assertThat(result).contains("setArguments(");
        assertThat(result).contains("isImperfect()");
        assertThat(result).contains("setImperfect(");
    }

    @Test
    void usesExistingObservablePropertyConstants() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).contains("ObservableProperty.LEFT");
        assertThat(result).contains("ObservableProperty.RIGHT");
        assertThat(result).contains("ObservableProperty.OPERATOR");
        assertThat(result).contains("ObservableProperty.ARGUMENTS");
        assertThat(result).doesNotContain("ObservableProperty.IMPERFECT");
    }

    @Test
    void notifiesThePropertiesThatJavaParserDoesNotKnow() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeInfixOperatorExprSource(tempDir, meta);
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        assertThat(Files.readString(sourceFile))
                .contains("notifyPropertyChange(ObservableProperty.OPERATOR, this.imperfect, imperfect);");
    }

    @Test
    void aPropertyWithoutAnythingToNotifyIsAnError() {
        ExtensionPropertyGenerator generator = new ExtensionPropertyGenerator(new SourceRoot(tempDir), List.of());

        assertThat(generator.observableProperty("Patient", "name")).isEqualTo("NAME");
        assertThatThrownBy(() -> generator.observableProperty("Patient", "bloodPressure"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Patient.bloodPressure")
                .hasMessageContaining("BLOOD_PRESSURE");
    }

    @Test
    void keepsWhatWasWrittenByHand() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("InfixOperatorExpr"))
                .findFirst().orElseThrow();

        Path sourceFile = writeInfixOperatorExprSource(tempDir, meta);
        String source = Files.readString(sourceFile);
        Files.writeString(sourceFile, source.substring(0, source.lastIndexOf('}'))
                + "    public Expression getLeft() { return byHand(left); }\n"
                + "    @Generated(\"before\") public Expression getRight() { return outdated(right); }\n}\n");
        SourceRoot sr = new SourceRoot(tempDir);

        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        assertThat(Files.readString(sourceFile)).contains("return byHand(left);").doesNotContain("outdated");
    }

    @Test
    void generatesNothingForNodeWithoutDeclaredProperties() throws Exception {
        BaseNodeMetaModel meta = MvelMetaModel.getNodeMetaModels().stream()
                .filter(m -> m.getTypeName().equals("BigDecimalLiteralExpr"))
                .findFirst().orElseThrow();

        Path pkg = tempDir.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path sourceFile = pkg.resolve("BigDecimalLiteralExpr.java");
        Files.writeString(sourceFile,
                "package " + meta.getPackageName() + ";\n" +
                "import com.github.javaparser.ast.expr.LiteralStringValueExpr;\n" +
                "public class BigDecimalLiteralExpr extends LiteralStringValueExpr {\n" +
                "    public BigDecimalLiteralExpr() { super(null); }\n" +
                "}\n");

        SourceRoot sr = new SourceRoot(tempDir);
        new ExtensionPropertyGenerator(sr, List.of(meta)).generate();
        sr.saveAll();

        String result = Files.readString(sourceFile);
        assertThat(result).doesNotContain("notifyPropertyChange");
    }

    private Path writeInfixOperatorExprSource(Path root, BaseNodeMetaModel meta) throws Exception {
        Path pkg = root.resolve(meta.getPackageName().replace('.', '/'));
        Files.createDirectories(pkg);
        Path file = pkg.resolve("InfixOperatorExpr.java");
        Files.writeString(file,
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
        return file;
    }
}
