package org.mvel3.pattern;

import org.mvel3.MVELParseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PatternParser {

    public static StructuralPattern parse(String source) {
        return new Parser(source.trim()).parsePattern();
    }

    private static class Parser {
        private final String source;
        private int pos;

        Parser(String source) {
            this.source = source;
            this.pos = 0;
        }

        StructuralPattern parsePattern() {
            List<FieldPredicate> predicates = new ArrayList<>();
            skipWhitespace();
            expect('{');
            parseFields("", predicates);
            expect('}');
            skipWhitespace();

            if (predicates.isEmpty()) {
                throw new MVELParseException("Empty pattern — no field predicates", source, 1, 0);
            }

            Optional<WhereGuard> guard = Optional.empty();
            if (lookingAt("where")) {
                pos += 5;
                skipWhitespace();
                guard = Optional.of(new WhereGuard(remaining().trim()));
            }

            return new StructuralPattern(predicates, guard);
        }

        private void parseFields(String prefix, List<FieldPredicate> predicates) {
            skipWhitespace();
            if (peek() == '}') return;

            parseField(prefix, predicates);
            while (true) {
                skipWhitespace();
                if (peek() == '}') break;
                if (peek() == ',') {
                    pos++;
                    skipWhitespace();
                    if (peek() == '}') break;
                    parseField(prefix, predicates);
                } else {
                    break;
                }
            }
        }

        private void parseField(String prefix, List<FieldPredicate> predicates) {
            skipWhitespace();
            String fieldName = parseIdentifier();
            String fullPath = prefix.isEmpty() ? fieldName : prefix + "." + fieldName;
            skipWhitespace();
            expect(':');
            skipWhitespace();

            if (peek() == '{') {
                pos++;
                parseFields(fullPath, predicates);
                expect('}');
            } else {
                FieldPredicate pred = parsePredicateValue(fullPath);
                predicates.add(pred);
            }
        }

        private FieldPredicate parsePredicateValue(String fieldPath) {
            skipWhitespace();

            if (lookingAt("prefix(")) {
                pos += 7;
                String arg = parseStringArg();
                expect(')');
                return new FieldPredicate(fieldPath, PredicateType.PREFIX, arg);
            }

            if (lookingAt("matches(")) {
                pos += 8;
                String arg = parseStringArg();
                expect(')');
                return new FieldPredicate(fieldPath, PredicateType.REGEX, arg);
            }

            if (peek() == '"') {
                String firstValue = parseStringLiteral();
                skipWhitespace();
                if (peek() == '|') {
                    List<String> alternatives = new ArrayList<>();
                    alternatives.add(firstValue);
                    while (peek() == '|') {
                        pos++;
                        skipWhitespace();
                        alternatives.add(parseStringLiteral());
                        skipWhitespace();
                    }
                    return new FieldPredicate(fieldPath, PredicateType.EXACT_OR, alternatives);
                }
                return new FieldPredicate(fieldPath, PredicateType.EXACT, firstValue);
            }

            String expr = parseExpressionUntilFieldEnd();
            return new FieldPredicate(fieldPath, PredicateType.EXPRESSION, expr);
        }

        private String parseStringArg() {
            skipWhitespace();
            return parseStringLiteral();
        }

        private String parseStringLiteral() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < source.length() && source.charAt(pos) != '"') {
                if (source.charAt(pos) == '\\') {
                    pos++;
                    if (pos < source.length()) {
                        sb.append(source.charAt(pos));
                    }
                } else {
                    sb.append(source.charAt(pos));
                }
                pos++;
            }
            expect('"');
            return sb.toString();
        }

        private String parseExpressionUntilFieldEnd() {
            int start = pos;
            int braceDepth = 0;
            int parenDepth = 0;
            while (pos < source.length()) {
                char c = source.charAt(pos);
                if (c == '{') braceDepth++;
                else if (c == '}') {
                    if (braceDepth == 0) break;
                    braceDepth--;
                }
                else if (c == '(') parenDepth++;
                else if (c == ')') parenDepth--;
                else if (c == ',' && braceDepth == 0 && parenDepth == 0) break;
                pos++;
            }
            return source.substring(start, pos).trim();
        }

        private String parseIdentifier() {
            int start = pos;
            while (pos < source.length() && isIdentChar(source.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new MVELParseException("Expected identifier", source, 1, pos);
            }
            return source.substring(start, pos);
        }

        private boolean isIdentChar(char c) {
            return Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.';
        }

        private void skipWhitespace() {
            while (pos < source.length() && Character.isWhitespace(source.charAt(pos))) {
                pos++;
            }
        }

        private char peek() {
            return pos < source.length() ? source.charAt(pos) : '\0';
        }

        private void expect(char c) {
            skipWhitespace();
            if (pos >= source.length() || source.charAt(pos) != c) {
                throw new MVELParseException("Expected '" + c + "'", source, 1, pos);
            }
            pos++;
        }

        private boolean lookingAt(String s) {
            return pos + s.length() <= source.length()
                && source.substring(pos, pos + s.length()).equals(s);
        }

        private String remaining() {
            return pos < source.length() ? source.substring(pos) : "";
        }
    }
}
