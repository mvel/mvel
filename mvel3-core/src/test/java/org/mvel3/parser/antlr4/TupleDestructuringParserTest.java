package org.mvel3.parser.antlr4;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.stmt.BlockStmt;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TupleDestructuringParserTest {

    private BlockStmt parseBlock(String block) {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        ParseResult<BlockStmt> result = parser.parseBlock("{" + block + "}");
        assertThat(result.getResult()).isPresent();
        return result.getResult().get();
    }

    @Test
    void parseDestructuring() {
        BlockStmt block = parseBlock("var (a, b) = (1, 2);");
        assertThat(block.getStatements()).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void parseDestructuringWithDiscard() {
        BlockStmt block = parseBlock("var (a, _, c) = (1, 2, 3);");
        assertThat(block.getStatements()).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void regularVarStillWorks() {
        BlockStmt block = parseBlock("var x = 42;");
        assertThat(block.getStatements()).hasSize(1);
    }
}
