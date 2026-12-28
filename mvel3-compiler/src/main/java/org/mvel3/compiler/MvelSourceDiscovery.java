package org.mvel3.compiler;

import org.mvel3.trait.MetaModel;
import org.mvel3.trait.TypeDescriptor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

public class MvelSourceDiscovery {

    private final MetaModel metaModel;
    private final BiFunction<Path, String, TypeDescriptor> schemaParser;

    public MvelSourceDiscovery(MetaModel metaModel,
                               BiFunction<Path, String, TypeDescriptor> schemaParser) {
        this.metaModel = metaModel;
        this.schemaParser = schemaParser;
    }

    public Result discover(List<Path> sourceRoots) {
        List<Path> mvelFiles = new ArrayList<>();
        Map<String, SchemaFile> schemaFiles = new LinkedHashMap<>();
        Map<String, Path> mvelFqns = new LinkedHashMap<>();
        List<MvelDiagnostic> diagnostics = new ArrayList<>();

        for (Path root : sourceRoots) {
            scanRoot(root, mvelFiles, mvelFqns, schemaFiles, diagnostics);
        }

        checkMvelSchemaCollisions(mvelFqns, schemaFiles, diagnostics);

        List<TypeDescriptor> parsed = parseSchemas(schemaFiles, diagnostics);
        List<TypeDescriptor> sorted = topologicalSort(parsed, diagnostics);
        for (TypeDescriptor td : sorted) {
            metaModel.register(td);
        }

        return new Result(mvelFiles, diagnostics);
    }

    private void scanRoot(Path root, List<Path> mvelFiles,
                          Map<String, Path> mvelFqns,
                          Map<String, SchemaFile> schemaFiles,
                          List<MvelDiagnostic> diagnostics) {
        if (!Files.isDirectory(root)) return;
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String fileName = file.getFileName().toString();
                    if (fileName.endsWith(".mvel")) {
                        mvelFiles.add(file);
                        String fqn = deriveMvelFqn(root, file);
                        if (mvelFqns.containsKey(fqn)) {
                            diagnostics.add(new MvelDiagnostic(
                                    MvelDiagnostic.Severity.ERROR,
                                    MvelDiagnostic.Phase.SCHEMA_DISCOVERY,
                                    file.toString(), 0, 0, "TYPE_COLLISION",
                                    "Type '" + fqn + "' defined in multiple .mvel files: " +
                                            mvelFqns.get(fqn) + " and " + file));
                        } else {
                            mvelFqns.put(fqn, file);
                        }
                    } else if (fileName.endsWith(".schema.json") || fileName.endsWith(".schema.yaml")) {
                        String fqn = deriveFqn(root, file);
                        if (schemaFiles.containsKey(fqn)) {
                            diagnostics.add(new MvelDiagnostic(
                                    MvelDiagnostic.Severity.ERROR,
                                    MvelDiagnostic.Phase.SCHEMA_DISCOVERY,
                                    file.toString(), 0, 0, "SCHEMA_COLLISION",
                                    "Schema type '" + fqn + "' defined in multiple files: " +
                                            schemaFiles.get(fqn).path() + " and " + file));
                        } else {
                            schemaFiles.put(fqn, new SchemaFile(file, fqn));
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to scan source root: " + root, e);
        }
    }

    private void checkMvelSchemaCollisions(Map<String, Path> mvelFqns,
                                             Map<String, SchemaFile> schemaFiles,
                                             List<MvelDiagnostic> diagnostics) {
        for (Map.Entry<String, SchemaFile> entry : schemaFiles.entrySet()) {
            String fqn = entry.getKey();
            Path mvelFile = mvelFqns.get(fqn);
            if (mvelFile != null) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.SCHEMA_DISCOVERY,
                        mvelFile.toString(), 0, 0, "TYPE_COLLISION",
                        "Type '" + fqn + "' defined in both " +
                                mvelFile + " and " + entry.getValue().path()));
            }
        }
    }

    static String deriveMvelFqn(Path root, Path file) {
        Path relative = root.relativize(file);
        String path = relative.toString();
        if (path.endsWith(".mvel")) {
            path = path.substring(0, path.length() - 5);
        }
        return path.replace('/', '.').replace('\\', '.');
    }

    private List<TypeDescriptor> parseSchemas(Map<String, SchemaFile> schemaFiles,
                                              List<MvelDiagnostic> diagnostics) {
        List<TypeDescriptor> result = new ArrayList<>();
        for (SchemaFile sf : schemaFiles.values()) {
            try {
                TypeDescriptor td = schemaParser.apply(sf.path(), sf.fqn());
                result.add(td);
            } catch (Exception e) {
                diagnostics.add(new MvelDiagnostic(
                        MvelDiagnostic.Severity.ERROR,
                        MvelDiagnostic.Phase.SCHEMA_DISCOVERY,
                        sf.path().toString(), 0, 0, "SCHEMA_PARSE_ERROR",
                        "Failed to parse schema: " + e.getMessage()));
            }
        }
        return result;
    }

    static List<TypeDescriptor> topologicalSort(List<TypeDescriptor> types,
                                                List<MvelDiagnostic> diagnostics) {
        Map<String, TypeDescriptor> byName = new HashMap<>();
        for (TypeDescriptor td : types) {
            byName.put(td.name(), td);
        }

        List<TypeDescriptor> sorted = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Set<String> visiting = new HashSet<>();

        for (TypeDescriptor td : types) {
            if (!visited.contains(td.name())) {
                topoVisit(td, byName, sorted, visited, visiting, diagnostics);
            }
        }
        return sorted;
    }

    private static void topoVisit(TypeDescriptor td, Map<String, TypeDescriptor> byName,
                                  List<TypeDescriptor> sorted, Set<String> visited,
                                  Set<String> visiting, List<MvelDiagnostic> diagnostics) {
        if (visited.contains(td.name())) return;
        if (visiting.contains(td.name())) {
            diagnostics.add(new MvelDiagnostic(
                    MvelDiagnostic.Severity.ERROR,
                    MvelDiagnostic.Phase.SCHEMA_DISCOVERY,
                    td.name(), 0, 0, "SCHEMA_CYCLE",
                    "Circular supertype dependency involving: " + td.name()));
            return;
        }
        visiting.add(td.name());
        for (String supertype : td.supertypes()) {
            TypeDescriptor superTd = byName.get(supertype);
            if (superTd != null) {
                topoVisit(superTd, byName, sorted, visited, visiting, diagnostics);
            }
        }
        visiting.remove(td.name());
        visited.add(td.name());
        sorted.add(td);
    }

    static String deriveFqn(Path root, Path file) {
        Path relative = root.relativize(file);
        String path = relative.toString();
        int schemaExt = path.lastIndexOf(".schema.");
        if (schemaExt >= 0) {
            path = path.substring(0, schemaExt);
        }
        return path.replace('/', '.').replace('\\', '.');
    }

    private record SchemaFile(Path path, String fqn) {}

    public record Result(List<Path> mvelFiles, List<MvelDiagnostic> diagnostics) {}
}
