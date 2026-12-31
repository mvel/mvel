package org.mvel3.repl.kernel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ReplException;
import org.mvel3.repl.ShellFrontend;
import org.mvel3.repl.SnippetResult;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;

public class KernelServer implements ShellFrontend, org.mvel3.shell.spi.ExtensionListener {

    private final    MvelShell        shell;
    private final    ObjectMapper     mapper  = new ObjectMapper();
    private final    Consumer<String> output;
    private volatile boolean          running = true;
    private          org.mvel3.shell.spi.ExtensionManager extensionManager;

    public KernelServer(MvelShell shell, Consumer<String> output) {
        this.shell  = shell;
        this.output = output;
    }

    public KernelServer(MvelShell shell) {
        this(shell, line -> {
            System.out.println(line);
            System.out.flush();
        });
    }

    public void setExtensionManager(org.mvel3.shell.spi.ExtensionManager mgr) {
        this.extensionManager = mgr;
    }


    private static String formatValue(Object value) {
        if (value == null) {return "null";}
        if (value instanceof String s) {return s;}
        return String.valueOf(value);
    }

    @Override
    public void run() throws Exception {
        run(new BufferedReader(new InputStreamReader(System.in)));
    }

    public void run(BufferedReader reader) throws Exception {
        running = true;
        String line;
        while (running && (line = reader.readLine()) != null) {
            handleRequest(line);
        }
    }

    public void handleRequest(String requestLine) {
        JsonNode request;
        try {
            request = mapper.readTree(requestLine);
        } catch (Exception e) {
            sendError(0, KernelProtocol.PARSE_ERROR, "Parse error: " + e.getMessage());
            return;
        }

        int      id     = request.has("id") ? request.get("id").asInt() : 0;
        String   method = request.has("method") ? request.get("method").asText() : "";
        JsonNode params = request.has("params") ? request.get("params") : mapper.createObjectNode();

        try {
            switch (method) {
                case "execute" -> handleExecute(id, params);
                case "variables" -> handleVariables(id);
                case "contextCreate" -> handleContextCreate(id, params);
                case "contextSwitch" -> handleContextSwitch(id, params);
                case "contextList" -> handleContextList(id);
                case "loadFile" -> handleLoadFile(id, params);
                case "extensionCommand" -> handleExtensionCommand(id, params);
                case "shutdown" -> handleShutdown(id);
                default -> sendError(id, KernelProtocol.METHOD_NOT_FOUND,
                                     "Unknown method: " + method);
            }
        } catch (Exception e) {
            sendError(id, KernelProtocol.EXECUTION_ERROR, e.getMessage());
        }
    }

    private void handleExecute(int id, JsonNode params) {
        String code = params.get("code").asText();
        try {
            SnippetResult result     = shell.submit(code);
            ObjectNode    resultNode = mapper.createObjectNode();
            resultNode.put("value", formatValue(result.snippet().value()));
            resultNode.put("type", result.snippet().type() != null && result.snippet().type() != void.class
                                   ? result.snippet().type().getSimpleName() : "void");
            resultNode.put("snippetId", result.snippet().id().name());
            resultNode.put("kind", result.snippet().kind().name());

            ArrayNode invalidated = mapper.createArrayNode();
            for (var inv : result.invalidated()) {
                invalidated.add(inv.id().name());
            }
            resultNode.set("invalidated", invalidated);

            sendResult(id, resultNode);
            pushStateUpdate();
        } catch (ReplException e) {
            sendError(id, KernelProtocol.EXECUTION_ERROR, e.getMessage());
        }
    }

    private void handleVariables(int id) {
        ObjectNode result = mapper.createObjectNode();
        result.set("variables", buildVariablesArray());
        sendResult(id, result);
    }

    private void handleContextCreate(int id, JsonNode params) {
        String name = params.get("name").asText();
        shell.createContext(name);
        ObjectNode result = mapper.createObjectNode();
        result.put("name", name);
        sendResult(id, result);
    }

    private void handleContextSwitch(int id, JsonNode params) {
        String name = params.get("name").asText();
        shell.switchContext(name);
        ObjectNode result = mapper.createObjectNode();
        result.put("name", name);
        sendResult(id, result);
    }

    private void handleContextList(int id) {
        ObjectNode result     = mapper.createObjectNode();
        ArrayNode  contexts   = mapper.createArrayNode();
        String     activeName = shell.activeContext().name();
        for (String name : shell.contextNames()) {
            ObjectNode ctx = mapper.createObjectNode();
            ctx.put("name", name);
            ctx.put("active", name.equals(activeName));
            contexts.add(ctx);
        }
        result.set("contexts", contexts);
        sendResult(id, result);
    }

    private void handleLoadFile(int id, JsonNode params) {
        String path = params.get("path").asText();
        try {
            var        loadResult = shell.loadFile(Path.of(path));
            ObjectNode result     = mapper.createObjectNode();
            result.put("loaded", loadResult.loaded());
            ArrayNode errors = mapper.createArrayNode();
            for (String error : loadResult.errors()) {
                errors.add(error);
            }
            result.set("errors", errors);
            sendResult(id, result);
        } catch (ReplException e) {
            sendError(id, KernelProtocol.EXECUTION_ERROR, e.getMessage());
        }
    }

    private void handleShutdown(int id) {
        running = false;
        sendResult(id, mapper.createObjectNode());
    }

    private void handleExtensionCommand(int id, JsonNode params) {
        String command  = params.get("command").asText();
        String argument = params.has("argument") ? params.get("argument").asText() : null;

        if (extensionManager == null) {
            sendError(id, KernelProtocol.METHOD_NOT_FOUND, "No extension manager");
            return;
        }

        java.util.List<String> outputLines = new java.util.ArrayList<>();
        boolean handled = extensionManager.handleExtensionCommand(command, argument,
                                                                  new org.mvel3.repl.ShellCommandOutput() {
                                                                      @Override
                                                                      public void println(String text)    {outputLines.add(text);}

                                                                      @Override
                                                                      public void printError(String text) {outputLines.add("ERROR: " + text);}

                                                                      @Override
                                                                      public void reset()                 {}

                                                                      @Override
                                                                      public void exit()                  {}
                                                                  });

        if (handled) {
            ObjectNode result = mapper.createObjectNode();
            result.put("output", String.join("\n", outputLines));
            sendResult(id, result);
        } else {
            sendError(id, KernelProtocol.METHOD_NOT_FOUND, "Unknown extension command: " + command);
        }
    }

    @Override
    public void onExtensionEvent(org.mvel3.shell.spi.ExtensionEvent event) {
        ObjectNode params = mapper.createObjectNode();
        params.put("extensionId", event.extensionId());

        if (event instanceof org.mvel3.shell.spi.ExtensionEvent.Suggestion s) {
            params.put("type", "suggestion");
            params.put("content", s.content());
            if (s.codeSnippet() != null) {params.put("codeSnippet", s.codeSnippet());}
            if (s.streamId() != null) {params.put("streamId", s.streamId());}
            params.put("streaming", s.streaming());
            params.put("complete", s.complete());
        } else if (event instanceof org.mvel3.shell.spi.ExtensionEvent.Explanation e) {
            params.put("type", "explanation");
            params.put("content", e.content());
            if (e.streamId() != null) {params.put("streamId", e.streamId());}
            params.put("streaming", e.streaming());
            params.put("complete", e.complete());
        } else if (event instanceof org.mvel3.shell.spi.ExtensionEvent.CodeBlock cb) {
            params.put("type", "codeBlock");
            params.put("code", cb.code());
            if (cb.description() != null) {params.put("description", cb.description());}
        } else if (event instanceof org.mvel3.shell.spi.ExtensionEvent.Notification n) {
            params.put("type", "notification");
            params.put("message", n.message());
            params.put("severity", n.severity().name().toLowerCase());
        }

        ObjectNode notification = mapper.createObjectNode();
        notification.put("jsonrpc", KernelProtocol.JSONRPC);
        notification.put("method", "extensionEvent");
        notification.set("params", params);
        send(notification);
    }


    public boolean isRunning() {
        return running;
    }

    private void pushStateUpdate() {
        ObjectNode params = mapper.createObjectNode();
        params.put("context", shell.activeContext().name());
        params.set("variables", buildVariablesArray());

        ObjectNode notification = mapper.createObjectNode();
        notification.put("jsonrpc", KernelProtocol.JSONRPC);
        notification.put("method", "stateUpdate");
        notification.set("params", params);
        send(notification);
    }

    private ArrayNode buildVariablesArray() {
        ArrayNode           vars      = mapper.createArrayNode();
        Map<String, Object> variables = shell.activeContext().variables();
        for (var entry : variables.entrySet()) {
            ObjectNode v = mapper.createObjectNode();
            v.put("name", entry.getKey());
            v.put("value", formatValue(entry.getValue()));
            v.put("type", entry.getValue() != null
                          ? entry.getValue().getClass().getSimpleName() : "null");
            vars.add(v);
        }
        return vars;
    }

    private void sendResult(int id, JsonNode result) {
        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", KernelProtocol.JSONRPC);
        response.put("id", id);
        response.set("result", result);
        send(response);
    }

    private void sendError(int id, int code, String message) {
        ObjectNode error = mapper.createObjectNode();
        error.put("code", code);
        error.put("message", message);

        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", KernelProtocol.JSONRPC);
        response.put("id", id);
        response.set("error", error);
        send(response);
    }

    private void send(ObjectNode message) {
        try {
            output.accept(mapper.writeValueAsString(message));
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize kernel message", e);
        }
    }
}
