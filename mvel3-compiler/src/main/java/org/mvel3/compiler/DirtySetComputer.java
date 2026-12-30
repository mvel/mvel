package org.mvel3.compiler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DirtySetComputer {

    public record ChangeResult(
            Set<Path> dirty,
            Set<String> deleted
    ) {}

    public static ChangeResult detectChanges(
            IncrementalState previousState,
            List<Path> currentFiles,
            Path sourceRoot) {

        Set<Path> dirty = new HashSet<>();
        Set<String> deleted = new HashSet<>();

        if (previousState == null) {
            dirty.addAll(currentFiles);
            return new ChangeResult(dirty, deleted);
        }

        Set<String> seenRelativePaths = new HashSet<>();

        for (Path file : currentFiles) {
            String relativePath = sourceRoot.relativize(file).toString();
            seenRelativePaths.add(relativePath);

            FileState cached = previousState.files().get(relativePath);
            if (cached == null) {
                dirty.add(file);
                continue;
            }

            try {
                long currentTimestamp = Files.getLastModifiedTime(file).toMillis();
                if (currentTimestamp == cached.lastModified()) {
                    continue;
                }
                String currentHash = sha256File(file);
                if (!currentHash.equals(cached.contentHash())) {
                    dirty.add(file);
                }
            } catch (IOException e) {
                dirty.add(file);
            }
        }

        for (String previousPath : previousState.files().keySet()) {
            if (!seenRelativePaths.contains(previousPath)) {
                deleted.add(previousPath);
            }
        }

        return new ChangeResult(dirty, deleted);
    }

    public static Set<Path> propagate(
            Set<Path> initialDirty,
            Map<Path, String> previousAbis,
            Map<Path, String> newAbis,
            Map<Path, Set<Path>> dependencyGraph) {

        Map<Path, Set<Path>> reverseDeps = buildReverseDependencyGraph(dependencyGraph);

        Set<Path> allDirty = new HashSet<>(initialDirty);
        Set<Path> wavefront = new HashSet<>(initialDirty);

        while (!wavefront.isEmpty()) {
            Set<Path> nextWave = new HashSet<>();

            for (Path file : wavefront) {
                String oldAbi = previousAbis.get(file);
                String newAbi = newAbis.get(file);

                if (newAbi != null && !newAbi.equals(oldAbi)) {
                    Set<Path> dependents = reverseDeps.getOrDefault(file, Set.of());
                    for (Path dependent : dependents) {
                        if (allDirty.add(dependent)) {
                            nextWave.add(dependent);
                        }
                    }
                }
            }

            wavefront = nextWave;
        }

        return allDirty;
    }

    public static boolean exceedsThreshold(
            Set<Path> dirty, List<Path> allFiles, double threshold) {
        if (allFiles.isEmpty()) return false;
        return (double) dirty.size() / allFiles.size() > threshold;
    }

    private static Map<Path, Set<Path>> buildReverseDependencyGraph(
            Map<Path, Set<Path>> forwardGraph) {
        Map<Path, Set<Path>> reverse = new HashMap<>();
        for (var entry : forwardGraph.entrySet()) {
            for (Path dep : entry.getValue()) {
                reverse.computeIfAbsent(dep, k -> new HashSet<>()).add(entry.getKey());
            }
        }
        return reverse;
    }

    static String sha256File(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(Files.readAllBytes(file));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
