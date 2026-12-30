package org.mvel3.compiler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

public class IncrementalStateStore {

    private static final String STATE_FILE = "mvel-ic-state.json";
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    public static Optional<IncrementalState> load(Path cacheDir) {
        Path stateFile = cacheDir.resolve(STATE_FILE);
        if (!Files.exists(stateFile)) {
            return Optional.empty();
        }
        try {
            IncrementalState state = MAPPER.readValue(stateFile.toFile(), IncrementalState.class);
            if (state.version() < 1 || state.version() > IncrementalState.CURRENT_VERSION) {
                return Optional.empty();
            }
            return Optional.of(state);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public static void save(Path cacheDir, IncrementalState state) throws IOException {
        Files.createDirectories(cacheDir);
        Path stateFile = cacheDir.resolve(STATE_FILE);
        Path tempFile = cacheDir.resolve(STATE_FILE + ".tmp");
        MAPPER.writeValue(tempFile.toFile(), state);
        Files.move(tempFile, stateFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
