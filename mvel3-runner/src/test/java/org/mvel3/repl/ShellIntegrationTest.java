package org.mvel3.repl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.mvel3.repl.kernel.KernelServer;

import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end integration tests for the MVEL Shell across all layers:
 * MvelShell, ShellPresenter, syntax highlighting, dependency graph,
 * and kernel protocol. Each test exercises the full pipeline from
 * user input through to observable output.
 *
 * Theme: a hospital scheduling system — patients, appointments,
 * departments, and resource allocation.
 */
class ShellIntegrationTest {

    private final ObjectMapper mapper = new ObjectMapper();

    // --- MvelShell + ShellPresenter pipeline ---

    @Test
    void shellSubmitThroughPresenterShowsEntries() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);
        shell.addListener(presenter);

        shell.submit("var patientName = \"Sarah Chen\";");
        shell.submit("var roomNumber = 204;");
        shell.submit("var priority = \"urgent\";");

        var entries = presenter.entries();
        assertThat(entries).hasSize(3);
        assertThat(entries.get(0).displayName()).isEqualTo("patientName");
        assertThat(entries.get(0).displayValue()).isEqualTo("\"Sarah Chen\"");
        assertThat(entries.get(1).displayName()).isEqualTo("roomNumber");
        assertThat(entries.get(1).displayValue()).isEqualTo("204");
        assertThat(entries.get(2).displayName()).isEqualTo("priority");
    }

    @Test
    void multiContextIsolationAndCrossReference() {
        var shell = new MvelShell();

        shell.submit("var hospital = \"St. Mary's\";");
        shell.submit("var beds = 500;");

        shell.switchContext("emergency");
        shell.submit("var capacity = 50;");

        assertThat(shell.activeContext().variables()).containsKey("capacity");
        assertThat(shell.activeContext().variables()).doesNotContainKey("beds");

        shell.switchContext("default");
        assertThat(shell.activeContext().variables()).containsKey("beds");
        assertThat(shell.activeContext().variables()).doesNotContainKey("capacity");

        shell.switchContext("emergency");
        var result = shell.submit("default::beds");
        assertThat(result.snippet().value()).isEqualTo(500);
    }

    @Test
    void presenterAccumulatesEntriesAcrossContexts() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);
        shell.addListener(presenter);

        shell.submit("var ward = \"cardiology\";");
        assertThat(presenter.entries()).hasSize(1);

        shell.switchContext("radiology");
        shell.submit("var scanner = \"MRI-3\";");

        assertThat(presenter.entries()).hasSize(2);
        assertThat(presenter.entries()).extracting(FormattedEntry::displayName)
                .containsExactly("ward", "scanner");
    }

    @Test
    void filteringCombinesAcrossKinds() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);
        shell.addListener(presenter);

        shell.submit("var temperature = 98.6;");
        shell.submit("import java.time.LocalDate;");
        shell.submit("1 + 2");

        assertThat(presenter.entries()).hasSize(3);

        presenter.toggleFilter(SnippetKind.IMPORT);
        assertThat(presenter.entries()).hasSize(2);

        presenter.toggleFilter(SnippetKind.EXPRESSION);
        assertThat(presenter.entries()).hasSize(1);
        assertThat(presenter.entries().get(0).kind()).isEqualTo(SnippetKind.VARIABLE);
    }

    // --- Dependency graph through the full pipeline ---

    @Test
    void dependencyGraphPopulatedOnSubmit() {
        var shell = new MvelShell();

        shell.submit("var hourlyRate = 75;");
        shell.submit("var hoursWorked = 8;");
        shell.submit("var dailyPay = hourlyRate * hoursWorked;");

        Set<SnippetId> deps = shell.activeContext().dependenciesOf(new SnippetId("dailyPay"));
        Set<String> depNames = deps.stream().map(SnippetId::name).collect(Collectors.toSet());
        assertThat(depNames).containsExactlyInAnyOrder("hourlyRate", "hoursWorked");
    }

    @Test
    void dependencyHighlightingThroughPresenter() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);
        shell.addListener(presenter);

        shell.submit("var systolic = 120;");
        shell.submit("var diastolic = 80;");
        shell.submit("var bloodPressure = systolic + \"/\" + diastolic;");

        presenter.select(new SnippetId("bloodPressure"));

        var entries = presenter.entries();
        var systolicEntry = entries.stream()
                .filter(e -> "systolic".equals(e.displayName())).findFirst().orElseThrow();
        var diastolicEntry = entries.stream()
                .filter(e -> "diastolic".equals(e.displayName())).findFirst().orElseThrow();
        var bpEntry = entries.stream()
                .filter(e -> "bloodPressure".equals(e.displayName())).findFirst().orElseThrow();

        assertThat(systolicEntry.isDependency()).isTrue();
        assertThat(diastolicEntry.isDependency()).isTrue();
        assertThat(bpEntry.isDependency()).isFalse();
    }

    @Test
    void redefinitionInvalidatesDependentsAndUpdatesPresenter() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);
        shell.addListener(presenter);

        shell.submit("var dosage = 500;");
        shell.submit("var frequency = 3;");
        shell.submit("var dailyDose = dosage * frequency;");

        var result = shell.submit("var dosage = 250;");
        assertThat(result.invalidated()).hasSize(1);
        assertThat(result.invalidated().get(0).id().name()).isEqualTo("dailyDose");

        var entries = presenter.entries();
        var dailyDoseEntry = entries.stream()
                .filter(e -> "dailyDose".equals(e.displayName())).findFirst().orElseThrow();
        assertThat(dailyDoseEntry.kind()).isEqualTo(SnippetKind.VARIABLE);
    }

    // --- Syntax highlighting ---

    @Test
    void highlighterCategorizesAllTokenTypes() {
        var highlighter = new MvelHighlighter();

        var tokens = highlighter.highlight("var x = 42 + \"hello\"; // comment");
        assertThat(tokens).isNotEmpty();

        boolean foundKeyword = tokens.stream().anyMatch(t -> t.category() == HighlightCategory.KEYWORD);
        boolean foundNumber = tokens.stream().anyMatch(t -> t.category() == HighlightCategory.NUMBER);
        boolean foundString = tokens.stream().anyMatch(t -> t.category() == HighlightCategory.STRING);
        boolean foundComment = tokens.stream().anyMatch(t -> t.category() == HighlightCategory.COMMENT);
        boolean foundOperator = tokens.stream().anyMatch(t -> t.category() == HighlightCategory.OPERATOR);

        assertThat(foundKeyword).as("keyword token").isTrue();
        assertThat(foundNumber).as("number token").isTrue();
        assertThat(foundString).as("string token").isTrue();
        assertThat(foundComment).as("comment token").isTrue();
        assertThat(foundOperator).as("operator token").isTrue();
    }

    @Test
    void highlighterCoversFullInputWithNoGaps() {
        var highlighter = new MvelHighlighter();
        String input = "if (x > 0) { return x * 2; }";

        var tokens = highlighter.highlight(input);
        assertThat(tokens).isNotEmpty();
        assertThat(tokens.get(0).start()).isEqualTo(0);

        for (int i = 1; i < tokens.size(); i++) {
            assertThat(tokens.get(i).start())
                    .as("token %d starts where token %d ends", i, i - 1)
                    .isEqualTo(tokens.get(i - 1).end());
        }

        assertThat(tokens.get(tokens.size() - 1).end()).isEqualTo(input.length());
    }

    // --- Kernel protocol end-to-end ---

    @Test
    void kernelExecuteAndVariablesRoundTrip() throws Exception {
        var output = new ArrayList<String>();
        var server = new KernelServer(new MvelShell(), output::add);

        server.handleRequest(request(1, "execute",
                mapper.createObjectNode().put("code", "var nurse = \"Maria\";")).toString());

        server.handleRequest(request(2, "execute",
                mapper.createObjectNode().put("code", "var shift = \"night\";")).toString());

        output.clear();
        server.handleRequest(request(3, "variables",
                mapper.createObjectNode()).toString());

        var response = mapper.readTree(output.get(0));
        var vars = response.get("result").get("variables");
        assertThat(vars.size()).isEqualTo(2);

        Set<String> names = new java.util.HashSet<>();
        for (JsonNode v : vars) {
            names.add(v.get("name").asText());
        }
        assertThat(names).containsExactlyInAnyOrder("nurse", "shift");
    }

    @Test
    void kernelContextManagementRoundTrip() throws Exception {
        var output = new ArrayList<String>();
        var server = new KernelServer(new MvelShell(), output::add);

        server.handleRequest(request(1, "contextCreate",
                mapper.createObjectNode().put("name", "icu")).toString());
        server.handleRequest(request(2, "contextSwitch",
                mapper.createObjectNode().put("name", "icu")).toString());
        server.handleRequest(request(3, "execute",
                mapper.createObjectNode().put("code", "var ventilators = 12;")).toString());

        output.clear();
        server.handleRequest(request(4, "contextList",
                mapper.createObjectNode()).toString());

        var response = mapper.readTree(output.get(0));
        var contexts = response.get("result").get("contexts");
        assertThat(contexts.size()).isEqualTo(2);

        boolean icuActive = false;
        for (JsonNode c : contexts) {
            if ("icu".equals(c.get("name").asText())) {
                assertThat(c.get("active").asBoolean()).isTrue();
                icuActive = true;
            }
        }
        assertThat(icuActive).isTrue();
    }

    @Test
    void kernelLoadFileAndExecuteAgainstLoadedData() throws Exception {
        Path tempJson = Files.createTempFile("hospital-data-", ".json");
        try {
            Files.writeString(tempJson,
                    "{\"department\": \"Oncology\", \"floor\": 3, \"staffCount\": 45}");

            var output = new ArrayList<String>();
            var server = new KernelServer(new MvelShell(), output::add);

            server.handleRequest(request(1, "loadFile",
                    mapper.createObjectNode().put("path", tempJson.toString())).toString());
            var loadResponse = mapper.readTree(output.get(0));
            assertThat(loadResponse.get("result").get("loaded").asInt()).isEqualTo(3);

            output.clear();
            server.handleRequest(request(2, "execute",
                    mapper.createObjectNode().put("code", "department")).toString());
            var execResponse = mapper.readTree(output.get(0));
            assertThat(execResponse.get("result").get("value").asText()).isEqualTo("Oncology");
        } finally {
            Files.deleteIfExists(tempJson);
        }
    }

    @Test
    void kernelMultiRequestSessionViaReader() throws Exception {
        String requests = request(1, "execute",
                mapper.createObjectNode().put("code", "var surgeon = \"Dr. Patel\";")) + "\n"
                + request(2, "execute",
                mapper.createObjectNode().put("code", "var specialty = \"neurosurgery\";")) + "\n"
                + request(3, "variables", mapper.createObjectNode()) + "\n"
                + request(4, "shutdown", mapper.createObjectNode()) + "\n";

        var output = new ArrayList<String>();
        var server = new KernelServer(new MvelShell(), output::add);
        server.run(new BufferedReader(new StringReader(requests)));

        assertThat(server.isRunning()).isFalse();

        List<JsonNode> responses = new ArrayList<>();
        for (String line : output) {
            responses.add(mapper.readTree(line));
        }

        long responseCount = responses.stream()
                .filter(r -> r.has("id"))
                .count();
        assertThat(responseCount).isEqualTo(4);

        long notificationCount = responses.stream()
                .filter(r -> !r.has("id") && "stateUpdate".equals(r.path("method").asText()))
                .count();
        assertThat(notificationCount).isEqualTo(2);
    }

    // --- Full pipeline: shell + presenter + events ---

    @Test
    void fullPipeline_submitEvaluateObserveReset() {
        var shell = new MvelShell();
        var presenter = new ShellPresenter(shell);
        var viewUpdates = new AtomicInteger();
        shell.addListener(presenter);
        presenter.addView(viewUpdates::incrementAndGet);

        shell.submit("var appointmentId = \"APT-2024-001\";");
        shell.submit("var patientAge = 67;");
        shell.submit("var isEmergency = patientAge > 65;");

        assertThat(presenter.entries()).hasSize(3);
        assertThat(viewUpdates.get()).isGreaterThanOrEqualTo(3);

        var emergencyResult = shell.activeContext().variables().get("isEmergency");
        assertThat(emergencyResult).isEqualTo(true);

        shell.reset();
        assertThat(presenter.entries()).isEmpty();
        assertThat(shell.activeContext().variables()).isEmpty();
    }

    private ObjectNode request(int id, String method, ObjectNode params) {
        ObjectNode req = mapper.createObjectNode();
        req.put("jsonrpc", "2.0");
        req.put("id", id);
        req.put("method", method);
        req.set("params", params);
        return req;
    }

// --- Extension SPI end-to-end ---

    @Test
    void extensionPipelineTypoProducesSuggestion() {
        var shell = new MvelShell();
        var mgr   = new org.mvel3.shell.spi.ExtensionManager(shell);
        mgr.registerAndStart(new org.mvel3.shell.builtin.StaticAnalysisAdvisor());

        java.util.List<org.mvel3.shell.spi.ExtensionEvent> events =
                new java.util.concurrent.CopyOnWriteArrayList<>();
        mgr.addExtensionListener(new org.mvel3.shell.spi.ExtensionListener() {
            @Override
            public void onExtensionEvent(org.mvel3.shell.spi.ExtensionEvent event) {
                events.add(event);
            }
        });

        shell.submit("var appointmentDate = \"2026-01-15\";");
        try {shell.submit("apointmentDate.length()");} catch (Exception ignored) {}

        assertThat(events).hasSize(1);
        var suggestion = (org.mvel3.shell.spi.ExtensionEvent.Suggestion) events.get(0);
        assertThat(suggestion.extensionId()).isEqualTo("static-analysis");
        assertThat(suggestion.content()).contains("appointmentDate");
        assertThat(suggestion.codeSnippet()).contains("appointmentDate");
    }

    @Test
    void extensionErrorViaKernelProtocol() throws Exception {
        var shell    = new MvelShell();
        var messages = new java.util.ArrayList<String>();
        var kernel   = new KernelServer(shell, messages::add);
        var mgr      = new org.mvel3.shell.spi.ExtensionManager(shell);
        kernel.setExtensionManager(mgr);
        mgr.addExtensionListener(kernel);
        mgr.registerAndStart(new org.mvel3.shell.builtin.StaticAnalysisAdvisor());

        shell.submit("var dosage = 500;");
        messages.clear();

        String request = mapper.writeValueAsString(mapper.createObjectNode()
                                                         .put("jsonrpc", "2.0").put("id", 10)
                                                         .put("method", "execute")
                                                         .set("params", mapper.createObjectNode().put("code", "dosge + 1")));
        kernel.handleRequest(request);

        boolean hasErrorResponse = messages.stream().anyMatch(m -> m.contains("\"error\""));
        boolean hasExtensionEvent = messages.stream().anyMatch(m ->
                                                                       m.contains("extensionEvent") && m.contains("dosage"));

        assertThat(hasErrorResponse).isTrue();
        assertThat(hasExtensionEvent).isTrue();
    }

    @Test
    void serviceLoaderDiscoverAndAdvisorWorks() {
        var shell = new MvelShell();
        var mgr   = new org.mvel3.shell.spi.ExtensionManager(shell);
        mgr.discoverAndStart();

        shell.submit("var nurseStation = 3;");
        java.util.List<org.mvel3.shell.spi.ExtensionEvent> events =
                new java.util.concurrent.CopyOnWriteArrayList<>();
        mgr.addExtensionListener(events::add);
        try {shell.submit("nurseStaton + 1");} catch (Exception ignored) {}

        assertThat(events).anyMatch(e ->
                                            e instanceof org.mvel3.shell.spi.ExtensionEvent.Suggestion s
                                            && s.content().contains("nurseStation"));
    }


    @Test
    void importSuggestionPrefersExactClassName() {
        var shell = new MvelShell();
        var mgr   = new org.mvel3.shell.spi.ExtensionManager(shell);
        mgr.registerAndStart(new org.mvel3.shell.builtin.StaticAnalysisAdvisor());

        java.util.List<org.mvel3.shell.spi.ExtensionEvent> events =
                new java.util.concurrent.CopyOnWriteArrayList<>();
        mgr.addExtensionListener(events::add);

        try {shell.submit("Paths.get(\"/tmp\")");} catch (Exception ignored) {}

        assertThat(events).hasSize(1);
        var suggestion = (org.mvel3.shell.spi.ExtensionEvent.Suggestion) events.get(0);
        assertThat(suggestion.content()).contains("java.nio.file.Paths");
        assertThat(suggestion.codeSnippet()).isEqualTo("import java.nio.file.Paths");
    }


    @Test
    void stopAllFiresDetachNotifications() {
        var shell = new MvelShell();
        var mgr   = new org.mvel3.shell.spi.ExtensionManager(shell);

        java.util.List<String> detached = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.List<String> attached = new java.util.concurrent.CopyOnWriteArrayList<>();
        mgr.addExtensionListener(new org.mvel3.shell.spi.ExtensionListener() {
            @Override
            public void onExtensionEvent(org.mvel3.shell.spi.ExtensionEvent event) {}

            @Override
            public void onExtensionAttached(String extensionId, String displayName) {
                attached.add(extensionId);
            }

            @Override
            public void onExtensionDetached(String extensionId) {
                detached.add(extensionId);
            }
        });

        mgr.registerAndStart(new org.mvel3.shell.builtin.StaticAnalysisAdvisor());
        assertThat(attached).containsExactly("static-analysis");
        assertThat(detached).isEmpty();

        mgr.stopAll();
        assertThat(detached).containsExactly("static-analysis");
    }

    @Test
    void extensionDoesNotInterfereWithNormalEval() {
        var shell = new MvelShell();
        var mgr   = new org.mvel3.shell.spi.ExtensionManager(shell);
        mgr.discoverAndStart();

        var result = shell.submit("var roomCapacity = 4;");
        assertThat(result.snippet().value()).isEqualTo(4);

        result = shell.submit("roomCapacity * 3");
        assertThat(result.snippet().value()).isEqualTo(12);
    }
}
