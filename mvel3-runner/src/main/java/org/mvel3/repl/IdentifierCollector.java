package org.mvel3.repl;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.mvel3.parser.antlr4.Mvel3Lexer;

import java.util.LinkedHashSet;
import java.util.Set;

public class IdentifierCollector {

    public Set<String> collect(String input, Set<String> knownNames) {
        Set<String> referenced = new LinkedHashSet<>();
        String declaredName = extractDeclaredName(input);

        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString(input));
        lexer.removeErrorListeners();

        for (Token token = lexer.nextToken(); token.getType() != Token.EOF; token = lexer.nextToken()) {
            if (token.getType() == Mvel3Lexer.IDENTIFIER) {
                String name = token.getText();
                if (!name.equals(declaredName) && knownNames.contains(name)) {
                    referenced.add(name);
                }
            }
        }
        return referenced;
    }

    private String extractDeclaredName(String input) {
        String trimmed = input.trim().replaceAll(";$", "").trim();
        if (trimmed.startsWith("var ")) {
            String rest = trimmed.substring(4).trim();
            int eq = rest.indexOf('=');
            if (eq > 0) {
                return rest.substring(0, eq).trim();
            }
        }
        String[] typePrefixes = {
                "int ", "long ", "double ", "float ", "boolean ",
                "char ", "byte ", "short ", "String "
        };
        for (String prefix : typePrefixes) {
            if (trimmed.startsWith(prefix)) {
                String rest = trimmed.substring(prefix.length()).trim();
                int eq = rest.indexOf('=');
                if (eq > 0) {
                    String candidate = rest.substring(0, eq).trim();
                    if (candidate.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                        return candidate;
                    }
                }
            }
        }
        if (trimmed.matches("[A-Z]\\w*\\s+\\w+\\s*=.*")) {
            String[] tokens = trimmed.split("\\s+", 3);
            if (tokens.length >= 2) {
                String candidate = tokens[1];
                int eq = candidate.indexOf('=');
                if (eq > 0) candidate = candidate.substring(0, eq);
                if (candidate.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                    return candidate;
                }
            }
        }
        return null;
    }
}
