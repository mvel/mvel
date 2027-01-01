package org.mvel3.runner;

import org.mvel3.ClassManager;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.compiler.backend.BytecodeBackend;
import org.mvel3.repl.JLineView;
import org.mvel3.repl.kernel.KernelServer;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

public class MvelRunner {

    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println("Usage: mvel3 <script.mvel> [args...] | mvel3 repl");
            System.err.println();
            System.err.println("Supported syntax includes match expressions:");
            System.err.println("  match(event) { { source: \"aws.ec2\" } }");
            System.err.println("  match(event) { { source: prefix(\"aws.\") } }");
            System.err.println("  match(event) { { id: matches(\"^[0-9]+$\") } }");
            System.err.println("  match(event) { { temp: value > 85.0 } }");
            System.exit(1);
        }

        if ("repl".equals(args[0])) {
            try {
                String ui = parseUiFlag(args, "jline");
                var shell = new org.mvel3.repl.MvelShell();
                var extMgr = new org.mvel3.shell.spi.ExtensionManager(shell);
                extMgr.discoverAndStart();

                var presenter = new org.mvel3.repl.ShellPresenter(shell);
                shell.addListener(presenter);

                var cmdHandler = new org.mvel3.repl.ShellCommandHandler(shell, extMgr);

                extMgr.addExtensionListener(presenter);

                org.mvel3.repl.ShellFrontend frontend = switch (ui) {
                    case "jline" -> {
                        var view = new JLineView(shell, cmdHandler);
                        extMgr.addExtensionListener(view);
                        yield view;
                    }
                    case "tamboui" -> new org.mvel3.repl.tamboui.TambouiView(shell, cmdHandler, presenter);
                    case "kernel" -> {
                        var kernel = new KernelServer(shell);
                        kernel.setExtensionManager(extMgr);
                        extMgr.addExtensionListener(kernel);
                        yield kernel;
                    }
                    default -> throw new IllegalArgumentException("Unknown UI: " + ui);
                };
                frontend.run();
                extMgr.stopAll();
            } catch (Exception e) {
                System.err.println("REPL error: " + e.getMessage());
                System.exit(1);
            }
            return;
        }

        Path scriptPath = Path.of(args[0]).toAbsolutePath();
        if (!Files.exists(scriptPath)) {
            System.err.println("File not found: " + scriptPath);
            System.exit(1);
        }

        String[] scriptArgs = args.length > 1 ? Arrays.copyOfRange(args, 1, args.length) : new String[0];

        try {
            int exitCode = run(scriptPath, scriptArgs);
            if (exitCode != 0) {
                System.exit(exitCode);
            }
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static String parseUiFlag(String[] args, String defaultUi) {
        for (int i = 1; i < args.length; i++) {
            if ("--ui".equals(args[i]) && i + 1 < args.length) {
                return args[i + 1];
            }
        }
        return defaultUi;
    }


    static int run(Path scriptPath, String[] args) throws Exception {
        Path sourceRoot = prepareSourceRoot(scriptPath);
        try {
            ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                    .sourceRoot(sourceRoot)
                    .build()
                    .compile();

            if (frontEnd.diagnostics().stream().anyMatch(d -> d.severity() == org.mvel3.compiler.MvelDiagnostic.Severity.ERROR)) {
                for (var diag : frontEnd.diagnostics()) {
                    System.err.println(diag);
                }
                return 1;
            }

            BytecodeBackend.Result backEnd = new BytecodeBackend().compile(frontEnd);

            if (backEnd.bytecode().isEmpty()) {
                System.err.println("No classes generated from " + scriptPath.getFileName());
                return 1;
            }

            ClassManager classManager = new ClassManager();
            Map<String, Class<?>> classes = classManager.defineNamedClasses(backEnd.bytecode());

            Method mainMethod = findMainMethod(classes);
            if (mainMethod == null) {
                System.err.println("No main(String[]) method found in " + scriptPath.getFileName());
                return 1;
            }

            mainMethod.setAccessible(true);
            mainMethod.invoke(null, (Object) args);
            return 0;
        } finally {
            cleanupTempDir(sourceRoot, scriptPath);
        }
    }

    private static Path prepareSourceRoot(Path scriptPath) throws IOException {
        String content = Files.readString(scriptPath);
        if (containsClassDeclaration(content)) {
            return scriptPath.getParent();
        }

        Path tempDir = Files.createTempDirectory("mvel3-runner-");
        String className = deriveClassName(scriptPath.getFileName().toString());
        String wrapped = wrapInClass(className, content);
        Files.writeString(tempDir.resolve(className + ".mvel"), wrapped);
        return tempDir;
    }

    static boolean containsClassDeclaration(String content) {
        return content.matches("(?s).*\\b(class|enum|record|interface)\\s+\\w+.*");
    }

    static String deriveClassName(String filename) {
        String name = filename;
        if (name.endsWith(".mvel")) {
            name = name.substring(0, name.length() - 5);
        }
        if (name.isEmpty()) {
            return "MvelScript";
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static String wrapInClass(String className, String body) {
        return "class " + className + " {\n" +
                "    public static void main(String[] args) {\n" +
                "        " + body + "\n" +
                "    }\n" +
                "}\n";
    }

    private static Method findMainMethod(Map<String, Class<?>> classes) {
        for (Class<?> cls : classes.values()) {
            try {
                Method m = cls.getMethod("main", String[].class);
                if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                    return m;
                }
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static void cleanupTempDir(Path sourceRoot, Path originalScript) {
        if (!sourceRoot.equals(originalScript.getParent())) {
            try {
                try (var stream = Files.walk(sourceRoot)) {
                    stream.sorted(java.util.Comparator.reverseOrder())
                            .forEach(p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                }
                            });
                }
            } catch (IOException ignored) {
            }
        }
    }
}
