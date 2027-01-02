package org.mvel3.parser.antlr4;

import com.github.javaparser.ast.expr.MethodCallExpr;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.tree.ParseTree;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MatchExpressionParseTest {

    private ParseTree parse(String input) {
        Mvel3Lexer lexer = new Mvel3Lexer(CharStreams.fromString(input));
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        Mvel3Parser parser = new Mvel3Parser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer,
                                    Object offendingSymbol, int line, int charPositionInLine,
                                    String msg, RecognitionException e) {
                throw new RuntimeException("Parse error at " + line + ":" + charPositionInLine + " — " + msg);
            }
        });
        return parser.mvelStart();
    }

    @Test
    void singleExactField_cloudSourceMatch() {
        ParseTree tree = parse("match(event) { { source: \"aws.ec2\" } }");
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void nestedObjectPattern_ec2DetailMatch() {
        ParseTree tree = parse("""
            match(event) { { source: "aws.ec2", detail: { state: "running" } } }
            """);
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void alternation_customerTierMatch() {
        ParseTree tree = parse("""
            match(order) { { tier: "platinum" | "gold" } }
            """);
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void prefixPredicate_awsServiceFamily() {
        ParseTree tree = parse("""
            match(event) { { source: prefix("aws.") } }
            """);
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void matchesPredicate_regexPattern() {
        ParseTree tree = parse("""
            match(event) { { id: matches("^[0-9]+$") } }
            """);
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void expressionPredicate_temperatureThreshold() {
        ParseTree tree = parse("""
            match(event) { { temperature: value > 85.0 } }
            """);
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void whereClause_crossFieldGuard() {
        ParseTree tree = parse("""
            match(event) {
              { heartRate: value > 120,
                systolic: value > 180
              } where heartRate + systolic > 310
            }
            """);
        assertThat(tree.toStringTree()).contains("where");
    }

    @Test
    void trailingComma_accepted() {
        ParseTree tree = parse("""
            match(event) { { source: "aws.ec2", status: "running", } }
            """);
        assertThat(tree.toStringTree()).contains("match");
    }

    @Test
    void conditionsWithWordOperators_keepTheirSpaces() {
        assertThat(patternOf("match(reading) { { temperature: value instanceof String } }"))
            .isEqualTo("{ temperature: value instanceof String }");

        assertThat(patternOf("match(ticket) { { subject: value contains \"refund request\" } }"))
            .isEqualTo("{ subject: value contains \"refund request\" }");

        assertThat(patternOf("match(visit) { { ward: \"cardiology\" } where patient.heartRate instanceof Integer }"))
            .isEqualTo("{ ward: \"cardiology\" } where patient.heartRate instanceof Integer");
    }

    private String patternOf(String input) {
        MethodCallExpr call = (MethodCallExpr) new Mvel3ToJavaParserVisitor().visit(parse(input));
        return call.getArgument(1).asStringLiteralExpr().asString();
    }
}
