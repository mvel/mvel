/*
 * Copyright 2025 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.parser.antlr4;

import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.stmt.BlockStmt;
import org.antlr.v4.runtime.tree.ParseTree;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mvel3.parser.antlr4.ParserTestUtil.assertParsedExpressionRoundTrip;
import static org.mvel3.parser.antlr4.ParserTestUtil.getBinaryOperatorExpressionContext;
import static org.mvel3.parser.printer.PrintUtil.printNode;

/**
 * Tests for the MVEL parser using ANTLR4.
 * Assertions are based on the generated Antlr AST.
 */
class Antlr4MvelParserTest {

    private static String newLine() {
        return System.lineSeparator();
    }

    @Test
    void testParseSimpleExpr() {
        String expr = "name == \"Mark\"";
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expr);

        Mvel3Parser.BinaryOperatorExpressionContext binary = getBinaryOperatorExpressionContext((Mvel3Parser.MvelStartContext) tree);

        // Assert on the actual AST nodes
        assertThat(binary.EQUAL()).isNotNull();
        assertThat(binary.EQUAL().getText()).isEqualTo("==");

        // Should have relational expression on the right (for "Mark")
        assertThat(binary.expression(0).getText()).isEqualTo("name");
        assertThat(binary.expression(1).getText()).isEqualTo("\"Mark\"");

        // Verify the complete expression text
        assertThat(binary.getText()).isEqualTo("name==\"Mark\"");
    }

    @Test
    void testBinaryWithNewLine() {
        String orExpr = "(addresses == 2 ||\n" +
                "                   addresses == 3  )";
        assertParsedExpressionRoundTrip(orExpr);

        String andExpr = "(addresses == 2 &&\n addresses == 3  )";
        assertParsedExpressionRoundTrip(andExpr);
    }

    @Test
    void testBinaryWithWindowsNewLine() {
        String orExpr = "(addresses == 2 ||\r\n" +
                "                   addresses == 3  )";
        assertParsedExpressionRoundTrip(orExpr);

        String andExpr = "(addresses == 2 &&\r\n addresses == 3  )";
        assertParsedExpressionRoundTrip(andExpr);
    }

    @Test
    void testBinaryWithNewLineBeginning() {
        String orExpr = "(" + System.lineSeparator() + "addresses == 2 || addresses == 3  )";
        assertParsedExpressionRoundTrip(orExpr);

        String andExpr = "(" + System.lineSeparator() + "addresses == 2 && addresses == 3  )";
        assertParsedExpressionRoundTrip(andExpr);
    }

    @Test
    void testBinaryWithNewLineEnd() {
        String orExpr = "(addresses == 2 || addresses == 3 " + System.lineSeparator() + ")";
        assertParsedExpressionRoundTrip(orExpr);

        String andExpr = "(addresses == 2 && addresses == 3 " + System.lineSeparator() + ")";
        assertParsedExpressionRoundTrip(andExpr);
    }

    @Test
    void testBinaryWithNewLineBeforeOperator() {
        String andExpr = "(addresses == 2" + System.lineSeparator() + "&& addresses == 3  )";
        assertParsedExpressionRoundTrip(andExpr);

        String orExpr = "(addresses == 2" + System.lineSeparator() + "|| addresses == 3  )";
        assertParsedExpressionRoundTrip(andExpr);
    }

    @Test
    void testParseSafeCastExpr() {
        String expr = "this instanceof Person && ((Person) this).name == \"Mark\"";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testParseInlineCastExpr() {
        String expr = "this#Person#.name == \"Mark\"";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testParseInlineCastExpr2() {
        String expr = "address#com.pkg.InternationalAddress#.state.length == 5";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testParseInlineCastExpr3() {
        String expr = "address#org.mvel3.compiler.LongAddress#.country.substring(1)";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testParseInlineCastExpr4() {
        String expr = "address#com.pkg.InternationalAddress#.getState().length == 5";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testParseNullSafeFieldAccessExpr() {
        String expr = "person?.name == \"Mark\"";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testDotFreeExpr() {
        String expr = "this after $a";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testDotFreeEnclosed() {
        String expr = "(this after $a)";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testDotFreeEnclosedWithNameExpr() {
        String expr = "(something after $a)";
        assertParsedExpressionRoundTrip(expr);
    }

    @Test
    void testLiteral() {
        String bigDecimalLiteral = "bigDecimal < 50B";
        assertParsedExpressionRoundTrip(bigDecimalLiteral);

        String bigIntegerLiteral = "bigInteger == 50I";
        assertParsedExpressionRoundTrip(bigIntegerLiteral);
    }

    @Test
    void testBigDecimalLiteral() {
        String expr = "12.111B";
        assertParsedExpressionRoundTrip(expr);
    }


    @Test
    void testCompactWithExpression() {
        String expr = "{ t{status = RECEIVED, timestamp = new Date()}; }";
        Antlr4MvelParser parser = new Antlr4MvelParser();
        ParseResult<BlockStmt> result = parser.parseBlock(expr);
        assertThat(result.isSuccessful()).isTrue();
        BlockStmt block = result.getResult().get();
        assertThat(printNode(block)).isEqualToIgnoringWhitespace(
                "{" + newLine() +
                "    t{status = RECEIVED, timestamp = new Date()};" + newLine() +
                "}");
    }

    @Test
    void testCompactWithExpressionSingleAssignment() {
        String expr = "{ t{status = RECEIVED}; }";
        Antlr4MvelParser parser = new Antlr4MvelParser();
        ParseResult<BlockStmt> result = parser.parseBlock(expr);
        assertThat(result.isSuccessful()).isTrue();
        BlockStmt block = result.getResult().get();
        assertThat(printNode(block)).isEqualToIgnoringWhitespace(
                "{" + newLine() +
                "    t{status = RECEIVED};" + newLine() +
                "}");
    }

    @Test
    void testSyntaxErrorIsReportedBeforeAstConversion() {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        assertThatThrownBy(() -> parser.parseBlock("{ foreach (x : list) { } }"))
                .hasMessageContaining("Parse errors:")
                .hasMessageContaining("foreach");
    }

    @Test
    void testTrailingInputAfterExpressionIsRejected() {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        // "x + 1 garbage here" is now valid: infix operator expression (grammar accepts all identifier-based infix)
        assertThat(parser.parseExpression("x + 1 garbage here").isSuccessful()).isTrue();
        // "1 2 3" still fails: 2 is a numeric literal, not an identifier — can't be an infix operator
        assertThatThrownBy(() -> parser.parseExpression("1 2 3"))
                .hasMessageContaining("Parse errors:");
        assertThatThrownBy(() -> parser.parseExpression("x )"))
                .hasMessageContaining("Parse errors:")
                .hasMessageContaining("')'");
    }

    @Test
    void testTrailingInputAfterBlockIsRejected() {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        assertThatThrownBy(() -> parser.parseBlock("{ return 1; } return 2; }"))
                .hasMessageContaining("Parse errors:")
                .hasMessageContaining("'return'");
    }

    @Test
    void testSingleTrailingSemicolonIsAllowed() {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        assertThat(parser.parseExpression("x + 1;").isSuccessful()).isTrue();
        assertThat(parser.parseBlock("{ return 1; };").isSuccessful()).isTrue();
        assertThatThrownBy(() -> parser.parseExpression("x + 1;;"))
                .hasMessageContaining("Parse errors:")
                .hasMessageContaining("';'");
    }

    @Test
    void testLexerErrorIsReported() {
        Antlr4MvelParser parser = new Antlr4MvelParser();
        assertThatThrownBy(() -> parser.parseExpression("'abc'"))
                .hasMessageContaining("Parse errors:")
                .hasMessageContaining("token recognition error");
        assertThatThrownBy(() -> parser.parseBlock("{ return c + 'bar'; }"))
                .hasMessageContaining("Parse errors:")
                .hasMessageContaining("token recognition error");
    }

    @Test
    void ooPathExpressionParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("person./addresses/zipCode");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("person");
    }

    @Test
    void ooPathExpressionWithPredicateParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("person./addresses[city==\"London\"]/zipCode");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("person");
    }

    @Test
    void ooPathExpressionPredicateOnlySegmentParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("person./[age>25]/children");
        assertThat(tree).isNotNull();
    }

    @Test
    void graphPatternSelectionStepParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./<Employee>[salary > 50000]");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Employee");
    }

    @Test
    void graphPatternTypeWithQuantifierParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./Department*/Team/<Employee>[active]");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Department");
    }

    @Test
    void graphPatternAlternationParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(Department|Division)*/<Employee>");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Department");
        assertThat(tree.getText()).contains("Division");
    }

    @Test
    void graphPatternRecursiveDescentSugarParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./..<Employee>[salary > 50000]");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Employee");
    }

    @Test
    void graphPatternExactCardinalityParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./Department{2}/<Employee>");
        assertThat(tree).isNotNull();
    }

    @Test
    void graphPatternRangeCardinalityParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./Department{1,3}/<Employee>");
        assertThat(tree).isNotNull();
    }

    @Test
    void graphPatternWildcardStarParses() {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./*/*/<Employee>");
        assertThat(tree).isNotNull();
    }

    @Test
    void graphPatternSequenceGroupParses() {
        // (Department / Team)+ — sub-sequence with quantifier
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(Department/Team)+/<Employee>");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Department");
        assertThat(tree.getText()).contains("Team");
        assertThat(tree.getText()).contains("Employee");
    }

    @Test
    void graphPatternSequenceGroupStarParses() {
        // (Department / Team)* — zero or more sub-sequences
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(Department/Team)*/<Employee>");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Department");
    }

    @Test
    void graphPatternAlternationOfSequencesParses() {
        // (Department / Team | Division)+ — alternation where one branch is a sequence
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(Department/Team|Division)+/<Employee>");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Department");
        assertThat(tree.getText()).contains("Division");
    }

    @Test
    void graphPatternSequenceGroupWithPredicateParses() {
        // (Department[budget > 100000] / Team)+ — predicate inside sub-sequence
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(Department[budget > 100000]/Team)+/<Employee>");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("budget");
    }

    @Test
    void graphPatternSequenceGroupExactCardinalityParses() {
        // (Department / Team){2} — exact cardinality on sub-sequence
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(Department/Team){2}/<Employee>");
        assertThat(tree).isNotNull();
    }

    @Test
    void graphPatternNestedGroupParses() {
        // ((Department | Division) / Team)+ — nested group: alternation inside a sequence inside a group
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./((Department|Division)/Team)+/<Employee>");
        assertThat(tree).isNotNull();
        assertThat(tree.getText()).contains("Department");
        assertThat(tree.getText()).contains("Division");
        assertThat(tree.getText()).contains("Team");
    }

    @Test
    void graphPatternDeeplyNestedGroupParses() {
        // (((A | B) / C) / D)+ — three levels of nesting
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST("org./(((Department|Division)/Team)/Doctor)+/<Employee>");
        assertThat(tree).isNotNull();
    }

    /** (Integer) o + 1 is a sum, and (Integer) near + 1 calls an operator if there is one with the name near. */
    @Test
    void castBeforeAnOperatorIsNotANamedOperator() {
        assertThat(expressionOf("(Integer) o + 1", name -> false)).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
        assertThat(expressionOf("(java.lang.Integer) o - 1", name -> false)).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
        assertThat(expressionOf("(Foo) list[0]", name -> false)).isInstanceOf(Mvel3Parser.CastExpressionContext.class);
        assertThat(expressionOf("(Foo & Bar) o", name -> false)).isInstanceOf(Mvel3Parser.CastExpressionContext.class);

        assertThat(expressionOf("(MAX) near + 1", "near"::equals)).isInstanceOf(Mvel3Parser.InfixOperatorExpressionContext.class);
        assertThat(expressionOf("(price) near + 1", name -> false)).isInstanceOf(Mvel3Parser.InfixOperatorExpressionContext.class);
        assertThat(expressionOf("(MAX) in [1, 2]", name -> false)).isInstanceOf(Mvel3Parser.InfixOperatorExpressionContext.class);
        assertThat(expressionOf("(MAX) + 1", name -> false)).isInstanceOf(Mvel3Parser.BinaryOperatorExpressionContext.class);
    }

    @Test
    void emptyBracesAreTheBodyOfALambda() {
        assertThat(lambdaBody("() -> { }").block()).isNotNull();
        assertThat(lambdaBody("s -> { }").block()).isNotNull();
        assertThat(lambdaBody("() -> { 1, 2 }").expression())
                .isInstanceOf(Mvel3Parser.IterableCreationLiteralExpressionContext.class);
    }

    private static Mvel3Parser.LambdaBodyContext lambdaBody(String lambda) {
        var expression = (Mvel3Parser.ExpressionLambdaContext) expressionOf(lambda, name -> false);
        return expression.lambdaExpression().lambdaBody();
    }

    private static Mvel3Parser.ExpressionContext expressionOf(String text, java.util.function.Predicate<String> isOperator) {
        var start = (Mvel3Parser.MvelStartContext) Antlr4MvelParser.parseExpressionAsAntlrAST(text, isOperator);
        return start.mvelExpression().expression();
    }
}
