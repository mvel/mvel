package org.mvel3.repl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.interpreter.MapPropertyResolver;
import org.mvel3.interpreter.Mvel3InterpreterVisitor;
import org.mvel3.interpreter.ReflectivePropertyResolver;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MvelContext {

    private final String name;
    private final List<ShellListener> listeners;
    private final SnippetStore store = new SnippetStore();
    private final DependencyGraph graph = new DependencyGraph();
    private final IdentifierCollector identifierCollector = new IdentifierCollector();
    private final Set<String> imports = new LinkedHashSet<>(
            List.of("java.util.*", "java.lang.*"));
    private EvalContext rootContext;

    public MvelContext(String name, List<ShellListener> listeners) {
        this.name = name;
        this.listeners = listeners;
        this.rootContext = buildContext(new HashMap<>());
    }

    public String name() {
        return name;
    }

    public SnippetResult submit(String input) {
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            throw new ReplException("Empty input", input, null);
        }
        try {
            SnippetKind kind = classifySnippet(trimmed);
            if (kind == SnippetKind.IMPORT) {
                ParseTree classifyTree = Antlr4MvelParser.parseReplSnippet(
                        trimmed.endsWith(";") ? trimmed : trimmed + ";");
                return handleImport(trimmed, classifyTree);
            }
            if (kind == SnippetKind.METHOD) {
                ParseTree classifyTree = Antlr4MvelParser.parseReplSnippet(trimmed);
                return handleMethod(trimmed, classifyTree);
            }
            String evalInput = trimmed;
            if ((kind == SnippetKind.VARIABLE || kind == SnippetKind.STATEMENT || kind == SnippetKind.TYPE)
                    && !evalInput.endsWith(";") && !evalInput.endsWith("}")) {
                evalInput = evalInput + ";";
            }
            ParseTree evalTree = Antlr4MvelParser.parseExpressionAsAntlrAST(evalInput);
            return handleEval(trimmed, evalTree, kind);
        } catch (ReplException e) {
            throw e;
        } catch (Exception e) {
            throw new ReplException(e.getMessage(), input, e);
        }
    }

    private SnippetKind classifySnippet(String input) {
        String stripped = input.replaceAll(";$", "").trim();
        if (stripped.startsWith("import ")) return SnippetKind.IMPORT;
        if (stripped.matches("(?s)\\b(class|enum|record|interface)\\s+\\w+.*")) return SnippetKind.TYPE;
        if (stripped.startsWith("var ") || stripped.matches("(?s)(int|long|double|float|boolean|char|byte|short|String|[A-Z]\\w*)\\s+\\w+\\s*=.*")) return SnippetKind.VARIABLE;
        if (stripped.matches("(?s)(int|long|double|float|boolean|char|byte|short|void|String|[A-Z]\\w*)\\s+\\w+\\s*\\(.*\\)\\s*\\{.*")) {
            try {
                String methodInput = stripped.endsWith("}") ? stripped : stripped + "}";
                Antlr4MvelParser.parseReplSnippet(methodInput);
                return SnippetKind.METHOD;
            } catch (Exception e) {
                // not a method — fall through
            }
        }
        try {
            ParseTree exprTree = Antlr4MvelParser.parseExpressionAsAntlrAST(stripped);
            if (exprTree instanceof Mvel3Parser.MvelStartContext ctx && ctx.mvelExpression() != null) {
                return SnippetKind.EXPRESSION;
            }
        } catch (Exception ignored) {}
        return SnippetKind.STATEMENT;
    }

    private SnippetResult handleImport(String input, ParseTree tree) {
        String importPath = input;
        if (importPath.startsWith("import ")) {
            importPath = importPath.substring(7).replace(";", "").trim();
            if (importPath.startsWith("static ")) {
                importPath = importPath.substring(7).trim();
            }
        }
        imports.add(importPath);
        rebuildContext();

        var id = new SnippetId(input);
        var snippet = new Snippet(id, SnippetKind.IMPORT, input,
                SnippetStatus.VALID, Instant.now(), null, void.class);
        store.add(snippet);
        fireSnippetAdded(snippet);
        fireImportAdded(importPath);
        return new SnippetResult(snippet, List.of());
    }

    private SnippetResult handleEval(String input, ParseTree tree, SnippetKind kind) {
        boolean isExpression = kind == SnippetKind.EXPRESSION;
        EvalContext evalCtx = isExpression
                ? EvalContext.transparent(rootContext)
                : rootContext;

        Map<String, Object> varsBefore = new HashMap<>(rootContext.getVariables());

        Object result;
        try {
            result = new Mvel3InterpreterVisitor(input).evaluate(tree, evalCtx);
        } catch (Exception e) {
            throw new ReplException(e.getMessage(), input, e);
        }

        Class<?> type = result != null ? result.getClass() : void.class;

        SnippetId id;
        List<Snippet> invalidated = List.of();
        Snippet existing = null;

        if (kind == SnippetKind.VARIABLE) {
            String varName = extractVariableNameFromMvelStart(input);
            id = new SnippetId(varName);
            existing = store.get(id);
            if (existing != null) {
                invalidated = invalidateAndCollect(id);
            }
        } else if (kind == SnippetKind.TYPE) {
            String typeName = extractTypeNameFromMvelStart(input);
            id = new SnippetId(typeName);
            existing = store.get(id);
            if (existing != null) {
                invalidated = invalidateAndCollect(id);
            }
        } else {
            id = store.allocateAutoId();
        }

        var snippet = new Snippet(id, kind, input, SnippetStatus.VALID, Instant.now(), result, type);
        if (existing != null) {
            graph.remove(id);
            store.replace(id, snippet);
            fireSnippetRedefined(existing, snippet, invalidated);
        } else {
            store.add(snippet);
            fireSnippetAdded(snippet);
        }

        recordDependencies(id, input);

        // R1-09: fire onVariableChanged for any changed variables
        Map<String, Object> varsAfter = rootContext.getVariables();
        for (var entry : varsAfter.entrySet()) {
            Object before = varsBefore.get(entry.getKey());
            if (before == null || !before.equals(entry.getValue())) {
                Class<?> varType = entry.getValue() != null ? entry.getValue().getClass() : void.class;
                fireVariableChanged(entry.getKey(), entry.getValue(), varType);
            }
        }

        return new SnippetResult(snippet, invalidated);
    }

    private SnippetResult handleMethod(String input, ParseTree classifyTree) {
        String methodName = extractMethodName(classifyTree);
        var id = new SnippetId(methodName);
        var existing = store.get(id);
        List<Snippet> invalidated = existing != null ? invalidateAndCollect(id) : List.of();
        var snippet = new Snippet(id, SnippetKind.METHOD, input,
                SnippetStatus.VALID, Instant.now(), null, void.class);
        if (existing != null) {
            graph.remove(id);
            store.replace(id, snippet);
            fireSnippetRedefined(existing, snippet, invalidated);
        } else {
            store.add(snippet);
            fireSnippetAdded(snippet);
        }
        recordDependencies(id, input);
        return new SnippetResult(snippet, invalidated);
    }

    private void recordDependencies(SnippetId id, String input) {
        Set<String> knownNames = new LinkedHashSet<>();
        for (Snippet s : store.all()) {
            if (!s.id().equals(id)) {
                knownNames.add(s.id().name());
            }
        }
        Set<String> referenced = identifierCollector.collect(input, knownNames);
        for (String name : referenced) {
            graph.addDependency(id, new SnippetId(name));
        }
    }

    private String extractVariableNameFromMvelStart(String input) {
        String trimmed = input.trim().replaceAll(";$", "").trim();
        if (trimmed.startsWith("var ")) {
            String rest = trimmed.substring(4).trim();
            int eq = rest.indexOf('=');
            if (eq > 0) {
                return rest.substring(0, eq).trim();
            }
        }
        String[] tokens = trimmed.split("\\s+");
        if (tokens.length >= 2) {
            String candidate = tokens[1];
            int eq = candidate.indexOf('=');
            if (eq > 0) candidate = candidate.substring(0, eq);
            if (candidate.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                return candidate;
            }
        }
        return store.allocateAutoId().name();
    }

    private String extractTypeNameFromMvelStart(String input) {
        String trimmed = input.trim();
        String[] keywords = {"class ", "enum ", "record ", "interface "};
        for (String kw : keywords) {
            int idx = trimmed.indexOf(kw);
            if (idx >= 0) {
                String rest = trimmed.substring(idx + kw.length()).trim();
                String[] tokens = rest.split("[^a-zA-Z0-9_]", 2);
                if (tokens.length > 0 && !tokens[0].isEmpty()) {
                    return tokens[0];
                }
            }
        }
        return store.allocateAutoId().name();
    }

    private String extractMethodName(ParseTree tree) {
        if (tree instanceof Mvel3Parser.ReplSnippetContext ctx
                && ctx.methodDeclaration() != null) {
            return ctx.methodDeclaration().identifier().getText();
        }
        return store.allocateAutoId().name();
    }

    private List<Snippet> invalidateAndCollect(SnippetId id) {
        var impact = graph.impactOf(id);
        List<Snippet> invalidated = new ArrayList<>();
        for (SnippetId depId : impact.invalidated()) {
            Snippet dep = store.get(depId);
            if (dep != null) {
                store.replace(depId, dep.withStatus(SnippetStatus.INVALIDATED));
                invalidated.add(dep);
            }
        }
        return invalidated;
    }

    public ImpactReport remove(SnippetId id) {
        var impact = graph.impactOf(id);
        for (SnippetId depId : impact.invalidated()) {
            Snippet dep = store.get(depId);
            if (dep != null) {
                store.replace(depId, dep.withStatus(SnippetStatus.INVALIDATED));
            }
        }
        store.remove(id);
        graph.remove(id);
        fireSnippetRemoved(impact);
        return impact;
    }

    public Map<String, Object> variables() {
        return Collections.unmodifiableMap(rootContext.getVariables());
    }

    public List<Snippet> snippets() {
        return store.all();
    }

    public Set<String> imports() {
        return Collections.unmodifiableSet(imports);
    }

    public Set<SnippetId> dependentsOf(SnippetId id) {
        return graph.dependentsOf(id);
    }

    public Set<SnippetId> dependenciesOf(SnippetId id) {
        return graph.dependenciesOf(id);
    }

    public void reset() {
        store.clear();
        graph.clear();
        imports.clear();
        imports.addAll(List.of("java.util.*", "java.lang.*"));
        rootContext = buildContext(new HashMap<>());
        fireReset();
    }

    public LoadResult loadFile(Path path) {
        String fileName = path.getFileName().toString().toLowerCase();
        if (fileName.endsWith(".json")) {
            return loadJson(path);
        } else if (fileName.endsWith(".mvel")) {
            return loadMvel(path);
        }
        throw new ReplException("Unsupported file type: " + path.getFileName()
                + " (expected .json or .mvel)", path.toString(), null);
    }

    public LoadResult loadJson(Path path) {
        String content;
        try {
            content = Files.readString(path);
        } catch (IOException e) {
            throw new ReplException("Cannot read file: " + path, path.toString(), e);
        }
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root;
        try {
            root = mapper.readTree(content);
        } catch (JsonProcessingException e) {
            throw new ReplException("Failed to parse JSON: " + e.getMessage(), path.toString(), e);
        }
        if (!root.isObject()) {
            throw new ReplException("JSON must be a root object, not " + root.getNodeType(), path.toString(), null);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> vars = mapper.convertValue(root, Map.class);
        for (var entry : vars.entrySet()) {
            rootContext.getVariables().put(entry.getKey(), entry.getValue());
        }
        return new LoadResult(vars.size(), List.of());
    }

    public LoadResult loadMvel(Path path) {
        String content;
        try {
            content = Files.readString(path);
        } catch (IOException e) {
            throw new ReplException("Cannot read file: " + path, path.toString(), e);
        }
        List<int[]> stmtRanges = new ArrayList<>();
        List<String> stmtTexts = new ArrayList<>();
        splitStatements(content, stmtTexts, stmtRanges);

        int loaded = 0;
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < stmtTexts.size(); i++) {
            int lineNumber = stmtRanges.get(i)[0];
            try {
                submit(stmtTexts.get(i));
                loaded++;
            } catch (ReplException e) {
                errors.add("line " + lineNumber + ": " + e.getMessage());
            }
        }
        return new LoadResult(loaded, errors);
    }

    public ContextSnapshot snapshot() {
        Set<String> varNames = new LinkedHashSet<>();
        Set<String> methodNames = new LinkedHashSet<>();
        Set<String> typeNames = new LinkedHashSet<>();
        for (Snippet s : store.all()) {
            switch (s.kind()) {
                case VARIABLE -> varNames.add(s.id().name());
                case METHOD -> methodNames.add(s.id().name());
                case TYPE -> typeNames.add(s.id().name());
                default -> {}
            }
        }
        return new ContextSnapshot(varNames, methodNames, typeNames, Set.copyOf(imports));
    }

    private void splitStatements(String content, List<String> texts, List<int[]> ranges) {
        StringBuilder current        = new StringBuilder();
        int           braceDepth     = 0;
        boolean       inString       = false;
        boolean       inTextBlock    = false;
        boolean       inLineComment  = false;
        boolean       inBlockComment = false;
        char          stringChar     = 0;
        int           currentLine    = 1;
        int           stmtStartLine  = 1;
        boolean       stmtStarted    = false;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);

            if (c == '\n') {
                currentLine++;
                if (inLineComment) {
                    inLineComment = false;
                    current.append(c);
                    continue;
                }
            }

            if (inLineComment) {
                current.append(c);
                continue;
            }

            if (inBlockComment) {
                current.append(c);
                if (c == '*' && i + 1 < content.length() && content.charAt(i + 1) == '/') {
                    current.append('/');
                    i++;
                    inBlockComment = false;
                }
                continue;
            }

            if (inTextBlock) {
                current.append(c);
                if (c == '"' && i + 2 < content.length()
                    && content.charAt(i + 1) == '"' && content.charAt(i + 2) == '"') {
                    current.append('"');
                    current.append('"');
                    i += 2;
                    inTextBlock = false;
                }
                continue;
            }

            if (inString) {
                current.append(c);
                if (c == '\\' && i + 1 < content.length()) {
                    char next = content.charAt(++i);
                    if (next == '\n') {currentLine++;}
                    current.append(next);
                } else if (c == stringChar) {
                    inString = false;
                }
                continue;
            }

            if (c == '/' && i + 1 < content.length()) {
                char next = content.charAt(i + 1);
                if (next == '/') {
                    if (!stmtStarted) {
                        stmtStartLine = currentLine;
                        stmtStarted   = true;
                    }
                    inLineComment = true;
                    current.append(c);
                    current.append(next);
                    i++;
                    continue;
                }
                if (next == '*') {
                    if (!stmtStarted) {
                        stmtStartLine = currentLine;
                        stmtStarted   = true;
                    }
                    inBlockComment = true;
                    current.append(c);
                    current.append(next);
                    i++;
                    continue;
                }
            }

            if (c == '"' && i + 2 < content.length()
                && content.charAt(i + 1) == '"' && content.charAt(i + 2) == '"') {
                if (!stmtStarted) {
                    stmtStartLine = currentLine;
                    stmtStarted   = true;
                }
                inTextBlock = true;
                current.append('"');
                current.append('"');
                current.append('"');
                i += 2;
                continue;
            }

            if (c == '"' || c == '\'') {
                if (!stmtStarted) {
                    stmtStartLine = currentLine;
                    stmtStarted   = true;
                }
                inString   = true;
                stringChar = c;
                current.append(c);
                continue;
            }

            if (c == '{') {
                if (!stmtStarted) {
                    stmtStartLine = currentLine;
                    stmtStarted   = true;
                }
                braceDepth++;
                current.append(c);
                continue;
            }

            if (c == '}') {
                braceDepth--;
                current.append(c);
                if (braceDepth == 0) {
                    String stmt = current.toString().trim();
                    if (!stmt.isEmpty()) {
                        texts.add(stmt);
                        ranges.add(new int[]{stmtStartLine});
                    }
                    current.setLength(0);
                    stmtStarted = false;
                }
                continue;
            }

            if (c == ';' && braceDepth == 0) {
                current.append(c);
                String stmt = current.toString().trim();
                if (!stmt.isEmpty()) {
                    texts.add(stmt);
                    ranges.add(new int[]{stmtStartLine});
                }
                current.setLength(0);
                stmtStarted = false;
                continue;
            }

            if (!Character.isWhitespace(c) && !stmtStarted) {
                stmtStartLine = currentLine;
                stmtStarted   = true;
            }
            current.append(c);
        }

        String remaining = current.toString().trim();
        if (!remaining.isEmpty()) {
            texts.add(remaining);
            ranges.add(new int[]{stmtStartLine});
        }
    }

    private void rebuildContext() {
        Map<String, Object> vars = new HashMap<>(rootContext.getVariables());
        rootContext = buildContext(vars);
    }

    private EvalContext buildContext(Map<String, Object> vars) {
        return new EvalContext(vars,
                List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()),
                imports);
    }

    // --- Listener firing ---

    private void fireSnippetAdded(Snippet snippet) {
        for (ShellListener l : listeners) { l.onSnippetAdded(name, snippet); }
    }

    private void fireSnippetRemoved(ImpactReport impact) {
        for (ShellListener l : listeners) { l.onSnippetRemoved(name, impact); }
    }

    private void fireSnippetRedefined(Snippet old, Snippet replacement, List<Snippet> invalidated) {
        for (ShellListener l : listeners) { l.onSnippetRedefined(name, old, replacement, invalidated); }
    }

    private void fireVariableChanged(String varName, Object value, Class<?> type) {
        for (ShellListener l : listeners) { l.onVariableChanged(name, varName, value, type); }
    }

    private void fireImportAdded(String importDecl) {
        for (ShellListener l : listeners) { l.onImportAdded(name, importDecl); }
    }

    private void fireReset() {
        for (ShellListener l : listeners) { l.onReset(name); }
    }
}
