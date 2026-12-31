package org.mvel3.shell.spi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ShellPresenter;
import org.mvel3.repl.kernel.KernelServer;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExtensionFrontendTest {

    private final ObjectMapper mapper = new ObjectMapper();

    // --- ShellPresenter as ExtensionListener ---

    @Test
    void presenterAggregatesExtensionEvents() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);

        presenter.onExtensionEvent(new ExtensionEvent.Suggestion(
                "static-analysis", null,
                "Did you mean 'patient'?", "patient", false, true));

        assertThat(presenter.advisoryEvents()).hasSize(1);
        assertThat(presenter.advisoryEvents().get(0))
                .isInstanceOf(ExtensionEvent.Suggestion.class);
    }

    @Test
    void presenterAssemblesStreamingEvents() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);

        presenter.onExtensionEvent(new ExtensionEvent.Suggestion(
                "llm", "s1", "pati", null, true, false));
        assertThat(presenter.streamContent("s1")).isEqualTo("pati");

        presenter.onExtensionEvent(new ExtensionEvent.Suggestion(
                "llm", "s1", "ent.name", null, true, true));

        assertThat(presenter.advisoryEvents()).hasSize(1);
        var assembled = (ExtensionEvent.Suggestion) presenter.advisoryEvents().get(0);
        assertThat(assembled.content()).isEqualTo("patient.name");
    }

    @Test
    void presenterTracksAttachedExtensions() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);

        presenter.onExtensionAttached("static-analysis", "Static Analysis");

        assertThat(presenter.hasExtensions()).isTrue();
    }

    // --- KernelServer as ExtensionListener ---

    @Test
    void kernelSerializesExtensionEventAsNotification() throws Exception {
        var shell = new MvelShell();
        var messages = new ArrayList<String>();
        var kernel = new KernelServer(shell, messages::add);

        kernel.onExtensionEvent(new ExtensionEvent.Suggestion(
                "static-analysis", null,
                "Did you mean 'temperature'?",
                "temperature", false, true));

        assertThat(messages).hasSize(1);
        JsonNode msg = mapper.readTree(messages.get(0));
        assertThat(msg.get("method").asText()).isEqualTo("extensionEvent");
        assertThat(msg.get("params").get("type").asText()).isEqualTo("suggestion");
        assertThat(msg.get("params").get("content").asText())
                .isEqualTo("Did you mean 'temperature'?");
    }

    @Test
    void kernelHandlesExtensionCommandRequest() throws Exception {
        var shell = new MvelShell();
        var messages = new ArrayList<String>();
        var kernel = new KernelServer(shell, messages::add);
        var mgr = new ExtensionManager(shell);
        kernel.setExtensionManager(mgr);

        var ext = new ExtensionManagerTest.RecordingExtension("test");
        mgr.registerAndStart(ext);
        ext.host.registerCommand("vitals", "Show vitals",
                (arg, out) -> out.println("BP: 120/80"));

        String request = mapper.writeValueAsString(mapper.createObjectNode()
                .put("jsonrpc", "2.0").put("id", 1)
                .put("method", "extensionCommand")
                .set("params", mapper.createObjectNode()
                        .put("command", "vitals").put("argument", "")));
        kernel.handleRequest(request);

        assertThat(messages).anyMatch(m -> m.contains("\"id\":1") && m.contains("BP: 120/80"));
    }

    @Test
    void kernelStreamingEventIncludesStreamId() throws Exception {
        var shell = new MvelShell();
        var messages = new ArrayList<String>();
        var kernel = new KernelServer(shell, messages::add);

        kernel.onExtensionEvent(new ExtensionEvent.Suggestion(
                "casehub", "stream-42", "partial content",
                null, true, false));

        JsonNode msg = mapper.readTree(messages.get(0));
        assertThat(msg.get("params").get("streamId").asText()).isEqualTo("stream-42");
        assertThat(msg.get("params").get("streaming").asBoolean()).isTrue();
        assertThat(msg.get("params").get("complete").asBoolean()).isFalse();
    }

    @Test
    void kernelUnknownExtensionCommandReturnsError() throws Exception {
        var shell = new MvelShell();
        var messages = new ArrayList<String>();
        var kernel = new KernelServer(shell, messages::add);
        var mgr = new ExtensionManager(shell);
        kernel.setExtensionManager(mgr);

        String request = mapper.writeValueAsString(mapper.createObjectNode()
                .put("jsonrpc", "2.0").put("id", 2)
                .put("method", "extensionCommand")
                .set("params", mapper.createObjectNode()
                        .put("command", "nonexistent").put("argument", "")));
        kernel.handleRequest(request);

        assertThat(messages).anyMatch(m -> m.contains("\"error\"") && m.contains("Unknown extension command"));
    }
}
