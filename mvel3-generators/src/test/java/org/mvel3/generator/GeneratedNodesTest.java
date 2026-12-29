package org.mvel3.generator;

import com.github.javaparser.utils.SourceRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The generators, run on the nodes of {@code mvel3-ast}, must not change them. Otherwise the next person who adds a
 * node loses what was edited by hand in the others.
 */
class GeneratedNodesTest {

    private static final Path NODES = Path.of("..", "mvel3-ast", "src", "main", "java");

    @TempDir
    Path tempDir;

    @Test
    void generatorsDoNotChangeTheNodes() throws Exception {
        Path regenerated = tempDir.resolve("nodes");
        Path visitors = Files.createDirectories(tempDir.resolve("visitors"));
        List<Path> files = javaFiles(NODES);
        for (Path file : files) {
            Path copy = regenerated.resolve(file);
            Files.createDirectories(copy.getParent());
            Files.copy(NODES.resolve(file), copy);
        }

        ExtensionGeneratorRunner.run(new SourceRoot(regenerated), new SourceRoot(visitors));

        assertThat(javaFiles(regenerated)).isEqualTo(files);
        for (Path file : files) {
            assertThat(text(regenerated.resolve(file)))
                    .as("%s: what the generators write differs from what is in mvel3-ast. If a method was edited by "
                            + "hand, remove its @Generated; otherwise run ExtensionGeneratorRunner, see "
                            + "docs/updating-javaparser.md", file)
                    .isEqualTo(text(NODES.resolve(file)));
        }
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(f -> f.toString().endsWith(".java")).map(root::relativize).sorted().toList();
        }
    }

    private static String text(Path file) throws IOException {
        return Files.readString(file).replace("\r\n", "\n");
    }
}
