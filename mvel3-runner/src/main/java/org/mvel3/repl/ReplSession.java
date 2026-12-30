package org.mvel3.repl;

import org.antlr.v4.runtime.tree.ParseTree;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.interpreter.MapPropertyResolver;
import org.mvel3.interpreter.Mvel3InterpreterVisitor;
import org.mvel3.interpreter.ReflectivePropertyResolver;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReplSession {

    private final SnippetStore store = new SnippetStore();
    private final DependencyGraph graph = new DependencyGraph();
    private final Set<String> imports = new LinkedHashSet<>(
        List.of("java.util.*", "java.lang.*"));
    private EvalContext rootContext;

    public ReplSession() {
        this.rootContext = buildContext(new HashMap<>());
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
                // not a method — fall through to expression/statement check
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
            SnippetStatus.VALID, null, void.class);
        store.add(snippet);
        return new SnippetResult(snippet, List.of());
    }

    private SnippetResult handleEval(String input, ParseTree tree, SnippetKind kind) {
        boolean isExpression = kind == SnippetKind.EXPRESSION;
        EvalContext evalCtx = isExpression
            ? EvalContext.transparent(rootContext)
            : rootContext;

        Object result;
        try {
            result = new Mvel3InterpreterVisitor(input).evaluate(tree, evalCtx);
        } catch (Exception e) {
            throw new ReplException(e.getMessage(), input, e);
        }

        Class<?> type = result != null ? result.getClass() : void.class;

        SnippetId id;
        List<Snippet> invalidated = List.of();

        if (kind == SnippetKind.VARIABLE) {
            String varName = extractVariableNameFromMvelStart(input);
            id = new SnippetId(varName);
            var existing = store.get(id);
            if (existing != null) {
                invalidated = invalidateAndCollect(id);
            }
        } else if (kind == SnippetKind.TYPE) {
            String typeName = extractTypeNameFromMvelStart(input);
            id = new SnippetId(typeName);
            var existing = store.get(id);
            if (existing != null) {
                invalidated = invalidateAndCollect(id);
            }
        } else {
            id = store.allocateAutoId();
        }

        var snippet = new Snippet(id, kind, input, SnippetStatus.VALID, result, type);
        store.add(snippet);
        return new SnippetResult(snippet, invalidated);
    }

    private SnippetResult handleMethod(String input, ParseTree classifyTree) {
        String methodName = extractMethodName(classifyTree);
        var id = new SnippetId(methodName);
        var existing = store.get(id);
        List<Snippet> invalidated = existing != null ? invalidateAndCollect(id) : List.of();
        var snippet = new Snippet(id, SnippetKind.METHOD, input,
            SnippetStatus.VALID, null, void.class);
        store.add(snippet);
        return new SnippetResult(snippet, invalidated);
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

    public void reset() {
        store.clear();
        graph.clear();
        imports.clear();
        imports.addAll(List.of("java.util.*", "java.lang.*"));
        rootContext = buildContext(new HashMap<>());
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
}
