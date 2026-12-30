package org.mvel3.runner;

import javax.script.ScriptEngine;
import javax.script.ScriptEngineFactory;
import java.util.List;

public class MvelScriptEngineFactory implements ScriptEngineFactory {

    @Override
    public String getEngineName() {
        return "mvel3";
    }

    @Override
    public String getEngineVersion() {
        return "3.0.0";
    }

    @Override
    public List<String> getExtensions() {
        return List.of("mvel");
    }

    @Override
    public List<String> getMimeTypes() {
        return List.of("text/x-mvel");
    }

    @Override
    public List<String> getNames() {
        return List.of("mvel3", "mvel", "MVEL");
    }

    @Override
    public String getLanguageName() {
        return "MVEL";
    }

    @Override
    public String getLanguageVersion() {
        return "3.0";
    }

    @Override
    public Object getParameter(String key) {
        return switch (key) {
            case ScriptEngine.ENGINE -> getEngineName();
            case ScriptEngine.ENGINE_VERSION -> getEngineVersion();
            case ScriptEngine.LANGUAGE -> getLanguageName();
            case ScriptEngine.LANGUAGE_VERSION -> getLanguageVersion();
            case ScriptEngine.NAME -> "mvel3";
            default -> null;
        };
    }

    @Override
    public String getMethodCallSyntax(String obj, String method, String... args) {
        var sb = new StringBuilder(obj).append('.').append(method).append('(');
        for (int i = 0; i < args.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(args[i]);
        }
        return sb.append(')').toString();
    }

    @Override
    public String getOutputStatement(String toDisplay) {
        return "System.out.println(" + toDisplay + ")";
    }

    @Override
    public String getProgram(String... statements) {
        var sb = new StringBuilder();
        for (String stmt : statements) {
            sb.append(stmt);
            if (!stmt.endsWith(";")) sb.append(';');
            sb.append('\n');
        }
        return sb.toString();
    }

    @Override
    public ScriptEngine getScriptEngine() {
        return new MvelScriptEngine(this);
    }
}
