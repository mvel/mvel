package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Theme: loading employee/payroll data from files into a REPL session.
 * Tests both JSON variable seeding and MVEL script execution.
 */
class ReplLoadTest {

    private ReplSession session;

    @BeforeEach
    void setUp() {
        session = new ReplSession();
    }

    // --- JSON loading: seed variables ---

    @Test
    void loadJson_seedsVariablesFromFile() throws IOException {
        Path json = resourcePath("repl/employees.json");
        LoadResult result = session.loadJson(json);

        assertThat(session.variables()).containsEntry("name", "Alice");
        assertThat(session.variables()).containsEntry("salary", 75000);
        assertThat(session.variables()).containsEntry("active", true);
        assertThat(session.variables()).containsEntry("rating", 4.5);
        assertThat(result.loaded()).isEqualTo(4);
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void loadJson_variablesUsableInExpressions() throws IOException {
        Path json = resourcePath("repl/employees.json");
        session.loadJson(json);

        var result = session.submit("salary * 2");
        assertThat(result.snippet().value()).isEqualTo(150000);
    }

    @Test
    void loadJson_nestedObjectsAndArrays() throws IOException {
        Path json = resourcePath("repl/nested.json");
        session.loadJson(json);

        assertThat(session.variables()).containsEntry("department", "Engineering");
        assertThat(session.variables()).containsEntry("headcount", 42);
        assertThat(session.variables().get("teams")).isInstanceOf(List.class);

        var result = session.submit("headcount + 8");
        assertThat(result.snippet().value()).isEqualTo(50);
    }

    @Test
    void loadJson_emptyObject_loadsNothing() throws IOException {
        Path json = resourcePath("repl/empty.json");
        LoadResult result = session.loadJson(json);

        assertThat(result.loaded()).isEqualTo(0);
        assertThat(session.variables()).isEmpty();
    }

    @Test
    void loadJson_mergesWithExistingVariables() throws IOException {
        session.submit("var existingVar = 999;");
        Path json = resourcePath("repl/employees.json");
        session.loadJson(json);

        assertThat(session.variables()).containsEntry("existingVar", 999);
        assertThat(session.variables()).containsEntry("name", "Alice");
    }

    @Test
    void loadJson_overwritesConflictingVariable() throws IOException {
        session.submit("var name = \"Bob\";");
        Path json = resourcePath("repl/employees.json");
        session.loadJson(json);

        assertThat(session.variables()).containsEntry("name", "Alice");
    }

    @Test
    void loadJson_nonExistentFile_throwsReplException() {
        assertThatThrownBy(() -> session.loadJson(Path.of("/nonexistent/data.json")))
            .isInstanceOf(ReplException.class)
            .hasMessageContaining("Cannot read");
    }

    @Test
    void loadJson_invalidJson_throwsReplException(@TempDir Path tempDir) throws IOException {
        Path bad = tempDir.resolve("bad.json");
        Files.writeString(bad, "not json at all {{{");

        assertThatThrownBy(() -> session.loadJson(bad))
            .isInstanceOf(ReplException.class)
            .hasMessageContaining("Failed to parse JSON");
    }

    @Test
    void loadJson_arrayAtRoot_throwsReplException(@TempDir Path tempDir) throws IOException {
        Path arrayJson = tempDir.resolve("array.json");
        Files.writeString(arrayJson, "[1, 2, 3]");

        assertThatThrownBy(() -> session.loadJson(arrayJson))
            .isInstanceOf(ReplException.class)
            .hasMessageContaining("root object");
    }

    // --- MVEL script loading ---

    @Test
    void loadMvel_executesStatementsSequentially() throws IOException {
        Path script = resourcePath("repl/payroll.mvel");
        LoadResult result = session.loadMvel(script);

        assertThat(session.variables()).containsEntry("baseSalary", 50000);
        assertThat(session.variables()).containsEntry("bonus", 10000);
        assertThat(session.variables()).containsEntry("taxRate", 0.3);
        assertThat(session.variables()).containsEntry("netPay", 42000.0);
        assertThat(result.loaded()).isEqualTo(4);
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void loadMvel_variablesAvailableAfterLoad() throws IOException {
        Path script = resourcePath("repl/payroll.mvel");
        session.loadMvel(script);

        var result = session.submit("netPay > 40000");
        assertThat(result.snippet().value()).isEqualTo(true);
    }

    @Test
    void loadMvel_errorInMiddle_continuesRemaining() throws IOException {
        Path script = resourcePath("repl/with-error.mvel");
        LoadResult result = session.loadMvel(script);

        assertThat(session.variables()).containsEntry("good", 100);
        assertThat(session.variables()).containsEntry("afterError", 200);
        assertThat(result.loaded()).isEqualTo(2);
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0)).containsIgnoringCase("line 2");
    }

    @Test
    void loadMvel_emptyFile_loadsNothing(@TempDir Path tempDir) throws IOException {
        Path empty = tempDir.resolve("empty.mvel");
        Files.writeString(empty, "");
        LoadResult result = session.loadMvel(empty);

        assertThat(result.loaded()).isEqualTo(0);
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void loadMvel_mergesWithExistingSession() throws IOException {
        session.submit("var existingVar = 999;");
        Path script = resourcePath("repl/payroll.mvel");
        session.loadMvel(script);

        assertThat(session.variables()).containsEntry("existingVar", 999);
        assertThat(session.variables()).containsEntry("baseSalary", 50000);
    }

    @Test
    void loadMvel_nonExistentFile_throwsReplException() {
        assertThatThrownBy(() -> session.loadMvel(Path.of("/nonexistent/script.mvel")))
            .isInstanceOf(ReplException.class)
            .hasMessageContaining("Cannot read");
    }

    @Test
    void loadMvel_blankLinesAndComments_skipped(@TempDir Path tempDir) throws IOException {
        Path script = tempDir.resolve("sparse.mvel");
        Files.writeString(script, """

            var x = 10;

            var y = 20;

            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(session.variables()).containsEntry("x", 10);
        assertThat(session.variables()).containsEntry("y", 20);
    }

    @Test
    void loadMvel_multiLineStatement(@TempDir Path tempDir) throws IOException {
        Path script = tempDir.resolve("multiline.mvel");
        Files.writeString(script, """
            var sum = 1
                + 2
                + 3;
            var doubled = sum * 2;
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(session.variables()).containsEntry("sum", 6);
        assertThat(session.variables()).containsEntry("doubled", 12);
    }

    // --- File type routing ---

    @Test
    void loadFile_routesToJsonByExtension() throws IOException {
        Path json = resourcePath("repl/employees.json");
        LoadResult result = session.loadFile(json);

        assertThat(session.variables()).containsEntry("name", "Alice");
        assertThat(result.loaded()).isEqualTo(4);
    }

    @Test
    void loadFile_routesToMvelByExtension() throws IOException {
        Path script = resourcePath("repl/payroll.mvel");
        LoadResult result = session.loadFile(script);

        assertThat(session.variables()).containsEntry("baseSalary", 50000);
        assertThat(result.loaded()).isEqualTo(4);
    }

    @Test
    void loadFile_unsupportedExtension_throwsReplException(@TempDir Path tempDir) throws IOException {
        Path txt = tempDir.resolve("data.txt");
        Files.writeString(txt, "some text");

        assertThatThrownBy(() -> session.loadFile(txt))
            .isInstanceOf(ReplException.class)
            .hasMessageContaining("Unsupported file type");
    }

    private Path resourcePath(String name) {
        return Path.of("src/test/resources", name);
    }
}
