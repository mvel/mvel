package org.mvel3.parser.antlr4;

import org.antlr.v4.runtime.tree.ParseTree;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReplSnippetParserTest {

    @Test
    void parseExpression() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet("1 + 2");
        assertThat(tree).isNotNull();
        assertThat(tree.toStringTree()).contains("1", "2");
    }

    @Test
    void parseVariableDeclaration() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet("var x = 10;");
        assertThat(tree).isNotNull();
        assertThat(tree.toStringTree()).contains("x", "10");
    }

    @Test
    void parseImport() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet("import java.util.List;");
        assertThat(tree).isNotNull();
        assertThat(tree.toStringTree()).contains("java", "util", "List");
    }

    @Test
    void parseClassDeclaration() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet(
            "class Point { int x; int y; }");
        assertThat(tree).isNotNull();
        assertThat(tree.toStringTree()).contains("Point");
    }

    @Test
    void parseMethodDeclaration() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet(
            "int add(int a, int b) { return a + b; }");
        assertThat(tree).isNotNull();
        assertThat(tree.toStringTree()).contains("add");
    }

    @Test
    void parseStatement() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet(
            "System.out.println(\"hello\");");
        assertThat(tree).isNotNull();
    }

    @Test
    void parseMultiStatement() {
        ParseTree tree = Antlr4MvelParser.parseReplSnippet(
            "var x = 1; var y = 2;");
        assertThat(tree).isNotNull();
        assertThat(tree.toStringTree()).contains("x", "y");
    }

    @Test
    void parseError_meaningfulMessage() {
        assertThatThrownBy(() ->
            Antlr4MvelParser.parseReplSnippet("class {"))
            .hasMessageContaining("Parse error");
    }
}
