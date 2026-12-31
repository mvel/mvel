package org.mvel3.repl.kernel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mvel3.repl.MvelShell;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KernelServerTest {

    private MvelShell shell;
    private List<String> output;
    private KernelServer server;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        shell = new MvelShell();
        output = new ArrayList<>();
        server = new KernelServer(shell, output::add);
    }

    @Test
    void executeReturnsResultForAssignment() throws Exception {
        send(1, "execute", mapper.createObjectNode().put("code", "var x = 42;"));

        var response = parseResponse(0);
        assertThat(response.get("jsonrpc").asText()).isEqualTo("2.0");
        assertThat(response.get("id").asInt()).isEqualTo(1);
        assertThat(response.get("result").get("value").asText()).isEqualTo("42");
        assertThat(response.get("result").get("type").asText()).isEqualTo("Integer");
        assertThat(response.get("result").get("snippetId").asText()).isEqualTo("x");
        assertThat(response.get("result").get("kind").asText()).isEqualTo("VARIABLE");
    }

    @Test
    void executeReturnsResultForExpression() throws Exception {
        shell.submit("var x = 10;");
        send(1, "execute", mapper.createObjectNode().put("code", "x + 5"));

        var response = parseResponse(0);
        assertThat(response.get("result").get("value").asText()).isEqualTo("15");
        assertThat(response.get("result").get("type").asText()).isEqualTo("Integer");
    }

    @Test
    void executeReturnsErrorForBadExpression() throws Exception {
        send(1, "execute", mapper.createObjectNode().put("code", "+++invalid"));

        var response = parseResponse(0);
        assertThat(response.has("error")).isTrue();
        assertThat(response.get("error").get("code").asInt()).isEqualTo(KernelProtocol.EXECUTION_ERROR);
        assertThat(response.get("error").get("message").asText()).isNotEmpty();
    }

    @Test
    void stateUpdatePushedAfterExecution() throws Exception {
        send(1, "execute", mapper.createObjectNode().put("code", "var temp = 98.6;"));

        assertThat(output).hasSizeGreaterThanOrEqualTo(2);
        var notification = parseResponse(1);
        assertThat(notification.has("id")).isFalse();
        assertThat(notification.get("method").asText()).isEqualTo("stateUpdate");
        var vars = notification.get("params").get("variables");
        assertThat(vars.isArray()).isTrue();
        assertThat(vars.size()).isGreaterThanOrEqualTo(1);
        boolean foundTemp = false;
        for (JsonNode v : vars) {
            if ("temp".equals(v.get("name").asText())) {
                assertThat(v.get("value").asText()).isEqualTo("98.6");
                assertThat(v.get("type").asText()).isEqualTo("Double");
                foundTemp = true;
            }
        }
        assertThat(foundTemp).isTrue();
    }

    @Test
    void variablesRequestReturnsCurrentState() throws Exception {
        shell.submit("var city = \"London\";");
        shell.submit("var population = 9000000;");
        send(1, "variables", mapper.createObjectNode());

        var response = parseResponse(0);
        var vars = response.get("result").get("variables");
        assertThat(vars.isArray()).isTrue();
        assertThat(vars.size()).isEqualTo(2);
    }

    @Test
    void contextCreateCreatesNewContext() throws Exception {
        send(1, "contextCreate", mapper.createObjectNode().put("name", "analytics"));

        var response = parseResponse(0);
        assertThat(response.get("result").get("name").asText()).isEqualTo("analytics");
        assertThat(shell.contextNames()).contains("analytics");
    }

    @Test
    void contextSwitchChangesActiveContext() throws Exception {
        shell.createContext("staging");
        send(1, "contextSwitch", mapper.createObjectNode().put("name", "staging"));

        var response = parseResponse(0);
        assertThat(response.get("result").get("name").asText()).isEqualTo("staging");
        assertThat(shell.activeContext().name()).isEqualTo("staging");
    }

    @Test
    void contextListReturnsAllContexts() throws Exception {
        shell.createContext("dev");
        shell.createContext("prod");
        send(1, "contextList", mapper.createObjectNode());

        var response = parseResponse(0);
        var contexts = response.get("result").get("contexts");
        assertThat(contexts.isArray()).isTrue();
        assertThat(contexts.size()).isEqualTo(3);
        boolean foundActive = false;
        for (JsonNode c : contexts) {
            if ("default".equals(c.get("name").asText())) {
                assertThat(c.get("active").asBoolean()).isTrue();
                foundActive = true;
            } else {
                assertThat(c.get("active").asBoolean()).isFalse();
            }
        }
        assertThat(foundActive).isTrue();
    }

    @Test
    void loadFileLoadsJsonVariables() throws Exception {
        Path tempJson = Files.createTempFile("kernel-test-", ".json");
        try {
            Files.writeString(tempJson, "{\"warehouse\": \"north\", \"capacity\": 500}");
            send(1, "loadFile", mapper.createObjectNode().put("path", tempJson.toString()));

            var response = parseResponse(0);
            assertThat(response.get("result").get("loaded").asInt()).isEqualTo(2);
            assertThat(shell.activeContext().variables()).containsKey("warehouse");
        } finally {
            Files.deleteIfExists(tempJson);
        }
    }

    @Test
    void shutdownSetsStoppedFlag() throws Exception {
        send(1, "shutdown", mapper.createObjectNode());

        var response = parseResponse(0);
        assertThat(response.get("result")).isNotNull();
        assertThat(server.isRunning()).isFalse();
    }

    @Test
    void unknownMethodReturnsError() throws Exception {
        send(1, "nonexistentMethod", mapper.createObjectNode());

        var response = parseResponse(0);
        assertThat(response.has("error")).isTrue();
        assertThat(response.get("error").get("code").asInt()).isEqualTo(KernelProtocol.METHOD_NOT_FOUND);
    }

    @Test
    void malformedJsonReturnsParseError() throws Exception {
        server.handleRequest("not valid json {{{");

        var response = parseResponse(0);
        assertThat(response.has("error")).isTrue();
        assertThat(response.get("error").get("code").asInt()).isEqualTo(KernelProtocol.PARSE_ERROR);
    }

    @Test
    void executeReportsInvalidatedSnippets() throws Exception {
        shell.submit("var base = 100;");
        shell.submit("var derived = base * 2;");
        output.clear();
        send(1, "execute", mapper.createObjectNode().put("code", "var base = 200;"));

        var response = parseResponse(0);
        var invalidated = response.get("result").get("invalidated");
        assertThat(invalidated.isArray()).isTrue();
        assertThat(invalidated.size()).isEqualTo(1);
        assertThat(invalidated.get(0).asText()).isEqualTo("derived");
    }

    @Test
    void runProcessesMultipleRequestsFromReader() throws Exception {
        String requests = request(1, "execute", mapper.createObjectNode().put("code", "var n = 7;")) + "\n"
                + request(2, "variables", mapper.createObjectNode()) + "\n"
                + request(3, "shutdown", mapper.createObjectNode()) + "\n";
        var reader = new BufferedReader(new StringReader(requests));
        var runOutput = new ArrayList<String>();
        var runServer = new KernelServer(new MvelShell(), runOutput::add);
        runServer.run(reader);

        assertThat(runOutput).hasSizeGreaterThanOrEqualTo(3);
        var firstResponse = mapper.readTree(runOutput.get(0));
        assertThat(firstResponse.get("id").asInt()).isEqualTo(1);
        assertThat(firstResponse.get("result").get("value").asText()).isEqualTo("7");
    }

    private void send(int id, String method, ObjectNode params) throws Exception {
        server.handleRequest(request(id, method, params));
    }

    private String request(int id, String method, ObjectNode params) {
        ObjectNode req = mapper.createObjectNode();
        req.put("jsonrpc", "2.0");
        req.put("id", id);
        req.put("method", method);
        req.set("params", params);
        return req.toString();
    }

    private JsonNode parseResponse(int index) throws Exception {
        assertThat(output.size()).isGreaterThan(index);
        return mapper.readTree(output.get(index));
    }
}
