package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// Test cases for #790 dirty set computation:
// 1. noPreviousStateMeansFullBuild — boundary  [x]
// 2. unchangedFileNotDirty — correctness  [x]
// 3. modifiedFileWithDifferentContentIsDirty — correctness  [x]
// 4. modifiedTimestampSameContentNotDirty — correctness  [x]
// 5. deletedFileDetected — correctness  [x]
// 6. addedFileIsDirty — correctness  [x]
// 7. abiChangePropagatesToDependents — fixpoint  [x]
// 8. noAbiChangeMeansDependentsClean — fixpoint  [x]
// 9. chainPropagationReachesTransitiveDeps — fixpoint  [x]
// 10. circularDepsTerminate — fixpoint  [x]
// 11. safetyThresholdTriggersFull — robustness  [x]

class DirtySetComputerTest {

    @Test
    void noPreviousStateMeansFullBuild(@TempDir Path sourceRoot) throws IOException {
        Files.writeString(sourceRoot.resolve("A.mvel"), "class A {}");
        Files.writeString(sourceRoot.resolve("B.mvel"), "class B {}");
        List<Path> files = List.of(
                sourceRoot.resolve("A.mvel"),
                sourceRoot.resolve("B.mvel"));

        DirtySetComputer.ChangeResult result = DirtySetComputer.detectChanges(
                null, files, sourceRoot);

        assertThat(result.dirty()).containsExactlyInAnyOrderElementsOf(files);
        assertThat(result.deleted()).isEmpty();
    }

    @Test
    void unchangedFileNotDirty(@TempDir Path sourceRoot) throws IOException {
        Path file = sourceRoot.resolve("A.mvel");
        Files.writeString(file, "class A {}");
        long timestamp = Files.getLastModifiedTime(file).toMillis();

        IncrementalState previous = new IncrementalState(1, Map.of(
                "A.mvel", new FileState("A.mvel", timestamp,
                        sha256("class A {}"), "abi1",
                        Set.of("A"), Set.of())), Set.of());

        DirtySetComputer.ChangeResult result = DirtySetComputer.detectChanges(
                previous, List.of(file), sourceRoot);

        assertThat(result.dirty()).isEmpty();
        assertThat(result.deleted()).isEmpty();
    }

    @Test
    void modifiedFileWithDifferentContentIsDirty(@TempDir Path sourceRoot) throws IOException {
        Path file = sourceRoot.resolve("A.mvel");
        Files.writeString(file, "class A { int x; }");

        IncrementalState previous = new IncrementalState(1, Map.of(
                "A.mvel", new FileState("A.mvel", 0L,
                        sha256("class A {}"), "abi1",
                        Set.of("A"), Set.of())), Set.of());

        DirtySetComputer.ChangeResult result = DirtySetComputer.detectChanges(
                previous, List.of(file), sourceRoot);

        assertThat(result.dirty()).containsExactly(file);
    }

    @Test
    void modifiedTimestampSameContentNotDirty(@TempDir Path sourceRoot) throws IOException {
        Path file = sourceRoot.resolve("A.mvel");
        Files.writeString(file, "class A {}");

        IncrementalState previous = new IncrementalState(1, Map.of(
                "A.mvel", new FileState("A.mvel", 0L,
                        sha256("class A {}"), "abi1",
                        Set.of("A"), Set.of())), Set.of());

        DirtySetComputer.ChangeResult result = DirtySetComputer.detectChanges(
                previous, List.of(file), sourceRoot);

        assertThat(result.dirty()).isEmpty();
    }

    @Test
    void deletedFileDetected(@TempDir Path sourceRoot) throws IOException {
        IncrementalState previous = new IncrementalState(1, Map.of(
                "A.mvel", new FileState("A.mvel", 1000L,
                        "hash1", "abi1", Set.of("A"), Set.of())), Set.of());

        DirtySetComputer.ChangeResult result = DirtySetComputer.detectChanges(
                previous, List.of(), sourceRoot);

        assertThat(result.deleted()).containsExactly("A.mvel");
        assertThat(result.dirty()).isEmpty();
    }

    @Test
    void addedFileIsDirty(@TempDir Path sourceRoot) throws IOException {
        Path file = sourceRoot.resolve("B.mvel");
        Files.writeString(file, "class B {}");

        IncrementalState previous = new IncrementalState(1, Map.of(), Set.of());

        DirtySetComputer.ChangeResult result = DirtySetComputer.detectChanges(
                previous, List.of(file), sourceRoot);

        assertThat(result.dirty()).containsExactly(file);
    }

    @Test
    void abiChangePropagatesToDependents() {
        Path a = Path.of("A.mvel");
        Path b = Path.of("B.mvel");
        // B depends on A
        Map<Path, Set<Path>> depGraph = Map.of(
                a, Set.of(),
                b, Set.of(a));

        Set<Path> initialDirty = Set.of(a);
        Map<Path, String> previousAbis = Map.of(
                a, "old-abi-a",
                b, "abi-b");
        Map<Path, String> newAbis = Map.of(
                a, "new-abi-a");

        Set<Path> propagated = DirtySetComputer.propagate(
                initialDirty, previousAbis, newAbis, depGraph);

        assertThat(propagated).containsExactlyInAnyOrder(a, b);
    }

    @Test
    void noAbiChangeMeansDependentsClean() {
        Path a = Path.of("A.mvel");
        Path b = Path.of("B.mvel");
        Map<Path, Set<Path>> depGraph = Map.of(
                a, Set.of(),
                b, Set.of(a));

        Set<Path> initialDirty = Set.of(a);
        Map<Path, String> previousAbis = Map.of(
                a, "same-abi",
                b, "abi-b");
        Map<Path, String> newAbis = Map.of(
                a, "same-abi");

        Set<Path> propagated = DirtySetComputer.propagate(
                initialDirty, previousAbis, newAbis, depGraph);

        assertThat(propagated).containsExactly(a);
    }

    @Test
    void chainPropagationReachesTransitiveDeps() {
        Path a = Path.of("A.mvel");
        Path b = Path.of("B.mvel");
        Path c = Path.of("C.mvel");
        // C depends on B, B depends on A
        Map<Path, Set<Path>> depGraph = Map.of(
                a, Set.of(),
                b, Set.of(a),
                c, Set.of(b));

        Set<Path> initialDirty = Set.of(a);
        Map<Path, String> previousAbis = Map.of(
                a, "old-abi-a",
                b, "old-abi-b",
                c, "abi-c");
        // A's ABI changed, and when B is recompiled its ABI also changes
        Map<Path, String> newAbis = Map.of(
                a, "new-abi-a",
                b, "new-abi-b");

        Set<Path> propagated = DirtySetComputer.propagate(
                initialDirty, previousAbis, newAbis, depGraph);

        assertThat(propagated).containsExactlyInAnyOrder(a, b, c);
    }

    @Test
    void circularDepsTerminate() {
        Path a = Path.of("A.mvel");
        Path b = Path.of("B.mvel");
        // A depends on B, B depends on A
        Map<Path, Set<Path>> depGraph = Map.of(
                a, Set.of(b),
                b, Set.of(a));

        Set<Path> initialDirty = Set.of(a);
        Map<Path, String> previousAbis = Map.of(
                a, "old-abi-a",
                b, "old-abi-b");
        // A's ABI changes, B gets dirty. B's ABI doesn't change → stops.
        Map<Path, String> newAbis = Map.of(
                a, "new-abi-a",
                b, "old-abi-b");

        Set<Path> propagated = DirtySetComputer.propagate(
                initialDirty, previousAbis, newAbis, depGraph);

        assertThat(propagated).containsExactlyInAnyOrder(a, b);
    }

    @Test
    void safetyThresholdTriggersFull() {
        Path a = Path.of("A.mvel");
        Path b = Path.of("B.mvel");
        Path c = Path.of("C.mvel");

        // 2 out of 3 dirty → 66% exceeds 50% threshold
        Set<Path> dirty = Set.of(a, b);
        List<Path> allFiles = List.of(a, b, c);

        assertThat(DirtySetComputer.exceedsThreshold(dirty, allFiles, 0.5))
                .isTrue();
        assertThat(DirtySetComputer.exceedsThreshold(Set.of(a), allFiles, 0.5))
                .isFalse();
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
