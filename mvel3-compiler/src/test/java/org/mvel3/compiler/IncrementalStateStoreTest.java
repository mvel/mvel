package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// Test cases for #789 incremental state model:
// 1. roundTripPreservesAllFields — correctness  [x]
// 2. missingCacheDirReturnsFallback — boundary (no dir)  [x]
// 3. missingStateFileReturnsFallback — boundary (no file)  [x]
// 4. corruptedJsonReturnsFallback — error handling  [x]
// 5. incompatibleVersionReturnsFallback — versioning  [x]
// 6. atomicWriteProducesCompleteFile — robustness  [x]
// 7. multipleFilesRoundTrip — correctness  [x]
// 8. emptyFilesMapRoundTrips — boundary (empty)  [x]

class IncrementalStateStoreTest {

    @Test
    void roundTripPreservesAllFields(@TempDir Path cacheDir) throws IOException {
        FileState fileState = new FileState(
                "com/example/Warehouse.mvel",
                1703901234000L,
                "abc123def456",
                "fedcba654321",
                Set.of("com.example.Warehouse"),
                Set.of("com.example.StockReport"));

        IncrementalState state = new IncrementalState(
                IncrementalState.CURRENT_VERSION,
                Map.of("com/example/Warehouse.mvel", fileState),
                Set.of());

        IncrementalStateStore.save(cacheDir, state);
        Optional<IncrementalState> loaded = IncrementalStateStore.load(cacheDir);

        assertThat(loaded).isPresent();
        IncrementalState result = loaded.get();
        assertThat(result.version()).isEqualTo(IncrementalState.CURRENT_VERSION);
        assertThat(result.files()).hasSize(1);

        FileState loadedFile = result.files().get("com/example/Warehouse.mvel");
        assertThat(loadedFile.relativePath()).isEqualTo("com/example/Warehouse.mvel");
        assertThat(loadedFile.lastModified()).isEqualTo(1703901234000L);
        assertThat(loadedFile.contentHash()).isEqualTo("abc123def456");
        assertThat(loadedFile.abiHash()).isEqualTo("fedcba654321");
        assertThat(loadedFile.outputClassNames()).containsExactly("com.example.Warehouse");
        assertThat(loadedFile.referencedFqns()).containsExactly("com.example.StockReport");
    }

    @Test
    void missingCacheDirReturnsFallback(@TempDir Path tempDir) {
        Path nonExistent = tempDir.resolve("does-not-exist");
        Optional<IncrementalState> loaded = IncrementalStateStore.load(nonExistent);
        assertThat(loaded).isEmpty();
    }

    @Test
    void missingStateFileReturnsFallback(@TempDir Path cacheDir) {
        Optional<IncrementalState> loaded = IncrementalStateStore.load(cacheDir);
        assertThat(loaded).isEmpty();
    }

    @Test
    void corruptedJsonReturnsFallback(@TempDir Path cacheDir) throws IOException {
        Files.writeString(cacheDir.resolve("mvel-ic-state.json"), "not valid json {{{");
        Optional<IncrementalState> loaded = IncrementalStateStore.load(cacheDir);
        assertThat(loaded).isEmpty();
    }

    @Test
    void incompatibleVersionReturnsFallback(@TempDir Path cacheDir) throws IOException {
        Files.writeString(cacheDir.resolve("mvel-ic-state.json"),
                "{\"version\":999,\"files\":{}}");
        Optional<IncrementalState> loaded = IncrementalStateStore.load(cacheDir);
        assertThat(loaded).isEmpty();
    }

    @Test
    void atomicWriteProducesCompleteFile(@TempDir Path cacheDir) throws IOException {
        IncrementalState state = new IncrementalState(
                IncrementalState.CURRENT_VERSION, Map.of(), Set.of());

        IncrementalStateStore.save(cacheDir, state);

        Path stateFile = cacheDir.resolve("mvel-ic-state.json");
        assertThat(stateFile).exists();
        String content = Files.readString(stateFile);
        assertThat(content).contains("\"version\"");
        assertThat(content).contains("\"files\"");

        // No temp file should remain
        try (var listing = Files.list(cacheDir)) {
            assertThat(listing.filter(p -> p.getFileName().toString().startsWith("mvel-ic-state"))
                    .count()).isEqualTo(1);
        }
    }

    @Test
    void multipleFilesRoundTrip(@TempDir Path cacheDir) throws IOException {
        FileState warehouse = new FileState(
                "com/example/Warehouse.mvel", 1000L, "hash1", "abi1",
                Set.of("com.example.Warehouse"),
                Set.of("com.example.StockReport"));
        FileState stockReport = new FileState(
                "com/example/StockReport.mvel", 2000L, "hash2", "abi2",
                Set.of("com.example.StockReport"),
                Set.of());

        IncrementalState state = new IncrementalState(
                IncrementalState.CURRENT_VERSION,
                Map.of("com/example/Warehouse.mvel", warehouse,
                        "com/example/StockReport.mvel", stockReport),
                Set.of());

        IncrementalStateStore.save(cacheDir, state);
        Optional<IncrementalState> loaded = IncrementalStateStore.load(cacheDir);

        assertThat(loaded).isPresent();
        assertThat(loaded.get().files()).hasSize(2);
        assertThat(loaded.get().files()).containsKeys(
                "com/example/Warehouse.mvel", "com/example/StockReport.mvel");
    }

    @Test
    void emptyFilesMapRoundTrips(@TempDir Path cacheDir) throws IOException {
        IncrementalState state = new IncrementalState(
                IncrementalState.CURRENT_VERSION, Map.of(), Set.of());

        IncrementalStateStore.save(cacheDir, state);
        Optional<IncrementalState> loaded = IncrementalStateStore.load(cacheDir);

        assertThat(loaded).isPresent();
        assertThat(loaded.get().files()).isEmpty();
    }
}
