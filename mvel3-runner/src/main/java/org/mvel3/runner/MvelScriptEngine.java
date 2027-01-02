package org.mvel3.runner;

import org.mvel3.ClassManager;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;
import org.mvel3.compiler.backend.BytecodeBackend;

import javax.script.AbstractScriptEngine;
import javax.script.Bindings;
import javax.script.ScriptContext;
import javax.script.ScriptEngineFactory;
import javax.script.ScriptException;
import javax.script.SimpleBindings;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

public class MvelScriptEngine extends AbstractScriptEngine {

    private final MvelScriptEngineFactory factory;

    MvelScriptEngine(MvelScriptEngineFactory factory) {
        this.factory = factory;
    }

    @Override
    public Object eval(String script, ScriptContext context) throws ScriptException {
        Map<String, Object> vars = extractBindings(context);
        try {
            MVELBuilder.WithBuilder<Map<String, Object>> builder = MVEL.map();
            for (Map.Entry<String, Object> entry : vars.entrySet()) {
                Class<?> type = entry.getValue() != null
                                ? org.mvel3.util.ClassUtils.publicType(entry.getValue().getClass())
                                : Object.class;
                builder = builder.var(entry.getKey(), type);
            }
            boolean isBlock = script.contains(";");
            @SuppressWarnings("unchecked")
            Evaluator<Map<String, Object>, Void, Object> evaluator =
                    (Evaluator<Map<String, Object>, Void, Object>) (isBlock
                                                                    ? builder.out(Object.class).block(script).compile()
                                                                    : builder.out(Object.class).expression(script).compile());
            return evaluator.eval(vars);
        } catch (Exception e) {
            throw new ScriptException(e);
        }
    }

    @Override
    public Object eval(Reader reader, ScriptContext context) throws ScriptException {
        String content;
        try {
            content = readFully(reader);
        } catch (IOException e) {
            throw new ScriptException(e);
        }
        if (MvelRunner.containsClassDeclaration(content)) {
            return compileAndExecuteFile(content);
        }
        return eval(content, context);
    }

    @Override
    public Bindings createBindings() {
        return new SimpleBindings();
    }

    @Override
    public ScriptEngineFactory getFactory() {
        return factory;
    }

    private Object compileAndExecuteFile(String content) throws ScriptException {
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("mvel-script-");
            Path scriptFile = tempDir.resolve("MvelScript.mvel");
            Files.writeString(scriptFile, content);

            ProjectCompilationResult result = MvelProjectCompiler.builder()
                    .sourceRoot(tempDir)
                    .build()
                    .compile();

            if (!result.diagnostics().isEmpty()) {
                var errors = result.diagnostics().stream()
                        .filter(d -> d.severity() == org.mvel3.compiler.MvelDiagnostic.Severity.ERROR)
                        .toList();
                if (!errors.isEmpty()) {
                    throw new ScriptException("Compilation failed: " + errors.get(0).message());
                }
            }

            BytecodeBackend.Result backendResult = new BytecodeBackend().compile(result);
            Map<String, byte[]> bytecode = backendResult.bytecode();

            if (bytecode.isEmpty()) {
                throw new ScriptException("No classes compiled from script");
            }

            ClassManager classManager = new ClassManager();
            Map<String, Class<?>> classes = classManager.defineNamedClasses(bytecode);

            Method mainMethod = findMainMethod(classes);
            if (mainMethod != null) {
                mainMethod.setAccessible(true);
                mainMethod.invoke(null, (Object) new String[0]);
            }

            return null;
        } catch (ScriptException e) {
            throw e;
        } catch (InvocationTargetException e) {
            throw new ScriptException(e.getCause() != null ? e.getCause().getMessage() : e.getMessage());
        } catch (Exception e) {
            throw new ScriptException(e);
        } finally {
            cleanupTempDir(tempDir);
        }
    }

    private Method findMainMethod(Map<String, Class<?>> classes) {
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

    private Map<String, Object> extractBindings(ScriptContext context) {
        Map<String, Object> vars = new HashMap<>();
        Bindings globalBindings = context.getBindings(ScriptContext.GLOBAL_SCOPE);
        if (globalBindings != null) {
            vars.putAll(globalBindings);
        }
        Bindings engineBindings = context.getBindings(ScriptContext.ENGINE_SCOPE);
        if (engineBindings != null) {
            vars.putAll(engineBindings);
        }
        return vars;
    }

    private static String readFully(Reader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = reader.read(buf)) != -1) {
            sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    private static void cleanupTempDir(Path dir) {
        if (dir == null) return;
        try {
            try (var stream = Files.walk(dir)) {
                stream.sorted(Comparator.reverseOrder())
                        .forEach(p -> {
                            try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                        });
            }
        } catch (IOException ignored) {
        }
    }
}
