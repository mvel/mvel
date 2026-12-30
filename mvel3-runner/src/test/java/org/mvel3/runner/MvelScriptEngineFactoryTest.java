package org.mvel3.runner;

import org.junit.jupiter.api.Test;

import javax.script.ScriptEngineFactory;
import javax.script.ScriptEngineManager;

import static org.assertj.core.api.Assertions.assertThat;

class MvelScriptEngineFactoryTest {

    private final MvelScriptEngineFactory factory = new MvelScriptEngineFactory();

    @Test
    void engineMetadata() {
        assertThat(factory.getEngineName()).isEqualTo("mvel3");
        assertThat(factory.getLanguageName()).isEqualTo("MVEL");
        assertThat(factory.getLanguageVersion()).isEqualTo("3.0");
    }

    @Test
    void extensionsAndMimeTypes() {
        assertThat(factory.getExtensions()).containsExactly("mvel");
        assertThat(factory.getMimeTypes()).containsExactly("text/x-mvel");
        assertThat(factory.getNames()).containsExactly("mvel3", "mvel", "MVEL");
    }

    @Test
    void parameterLookup() {
        assertThat(factory.getParameter("javax.script.engine")).isEqualTo("mvel3");
        assertThat(factory.getParameter("javax.script.language")).isEqualTo("MVEL");
        assertThat(factory.getParameter("nonexistent")).isNull();
    }

    @Test
    void methodCallSyntax() {
        assertThat(factory.getMethodCallSyntax("obj", "method", "a", "b"))
                .isEqualTo("obj.method(a, b)");
    }

    @Test
    void outputStatement() {
        assertThat(factory.getOutputStatement("\"hello\""))
                .isEqualTo("System.out.println(\"hello\")");
    }

    @Test
    void programConcatenation() {
        String program = factory.getProgram("var x = 1", "System.out.println(x)");
        assertThat(program).isEqualTo("var x = 1;\nSystem.out.println(x);\n");
    }

    @Test
    void getScriptEngineReturnsMvelEngine() {
        assertThat(factory.getScriptEngine()).isInstanceOf(MvelScriptEngine.class);
    }

    @Test
    void spiDiscoveryFindsMvelEngine() {
        ScriptEngineManager manager = new ScriptEngineManager();
        ScriptEngineFactory found = manager.getEngineFactories().stream()
                .filter(f -> f.getEngineName().equals("mvel3"))
                .findFirst()
                .orElse(null);
        assertThat(found).isNotNull();
        assertThat(found).isInstanceOf(MvelScriptEngineFactory.class);
    }

    @Test
    void spiDiscoveryByExtension() {
        ScriptEngineManager manager = new ScriptEngineManager();
        assertThat(manager.getEngineByExtension("mvel")).isNotNull();
    }

    @Test
    void spiDiscoveryByName() {
        ScriptEngineManager manager = new ScriptEngineManager();
        assertThat(manager.getEngineByName("mvel3")).isNotNull();
        assertThat(manager.getEngineByName("MVEL")).isNotNull();
    }
}
