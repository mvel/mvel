package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for splitStatements awareness of comments and text blocks.
 *
 * Theme: a hospital shift-scheduling script with documentation comments,
 * inline annotations, and multi-line text blocks.
 */
class SplitStatementsTest {

    private ReplSession session;

    @BeforeEach
    void setUp() {
        session = new ReplSession();
    }

    @Test
    void lineCommentSemicolonDoesNotSplitStatement(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("shifts.mvel");
        Files.writeString(script, """
            var shift = "night"; // default; may change
            var hours = 12;
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsEntry("shift", "night");
        assertThat(session.variables()).containsEntry("hours", 12);
    }

    @Test
    void blockCommentSemicolonDoesNotSplitStatement(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("rooms.mvel");
        Files.writeString(script, """
            var capacity = 30; /* max; subject to review */
            var floor = 2;
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsEntry("capacity", 30);
        assertThat(session.variables()).containsEntry("floor", 2);
    }

    @Test
    void blockCommentBracesDoNotAffectDepth(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("wards.mvel");
        Files.writeString(script, """
            /* { opening brace in comment } */
            var ward = "ICU";
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(1);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsEntry("ward", "ICU");
    }

    @Test
    void multiLineBlockCommentPreservesStatement(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("staff.mvel");
        Files.writeString(script, """
            /*
             * Staff allocation rules:
             * - minimum 3 nurses per ward;
             * - 1 doctor per 10 patients;
             */
            var nursesPerWard = 3;
            var doctorRatio = 10;
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsEntry("nursesPerWard", 3);
        assertThat(session.variables()).containsEntry("doctorRatio", 10);
    }

    @Test
    void textBlockQuotesDoNotToggleStringState(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("report.mvel");
        Files.writeString(script,
                "var template = \"\"\"\n"
                + "    Patient: %s\n"
                + "    Room: %d\n"
                + "    Status: \"active\"\n"
                + "    \"\"\";\n"
                + "var count = 1;\n");
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsKey("template");
        assertThat(session.variables()).containsEntry("count", 1);
    }

    @Test
    void lineCommentAtEndOfLineFollowedByNextStatement(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("meds.mvel");
        Files.writeString(script, """
            var dose = 500; // milligrams
            var frequency = 3; // times per day
            var daily = dose * frequency;
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(3);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsEntry("daily", 1500);
    }

    @Test
    void standaloneLineComment_notTreatedAsStatement(@TempDir Path dir) throws IOException {
        Path script = dir.resolve("notes.mvel");
        Files.writeString(script, """
            // This is a scheduling script
            var beds = 100;
            // Another comment
            var occupied = 85;
            """);
        LoadResult result = session.loadMvel(script);

        assertThat(result.loaded()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();
        assertThat(session.variables()).containsEntry("beds", 100);
        assertThat(session.variables()).containsEntry("occupied", 85);
    }
}
