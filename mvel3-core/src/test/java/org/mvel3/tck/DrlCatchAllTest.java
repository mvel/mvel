package org.mvel3.tck;

import com.github.javaparser.ast.expr.Expression;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.ast.expr.BareSuffixExpr;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Catch-all for DRL/MVEL parser features not yet implemented in MVEL3.
 * Ported from MvelParserTest (JavaCC-based). Each {@code @Disabled} test
 * documents a feature that MVEL3 plans to support — it moves out of this
 * class into a proper TCK test once the feature is implemented.
 *
 * <p>Feature tracking:
 * <ul>
 *   <li>Temporal operators (#576 operator work, #577 units)</li>
 *   <li>in/matches/str[op] operators (pluggable infix operators)</li>
 *   <li>OOPath (#545)</li>
 *   <li>HalfBinaryExpr (potential future syntax)</li>
 *   <li>modify statement (with-block + action hook)</li>
 *   <li>with statement (DRL-specific forms)</li>
 * </ul>
 */
class DrlCatchAllTest {

    // ---- Temporal operators: after, before, includes ----
    // Basic after, before, after-with-args, after-with-or, negated after
    // ported to OperatorTest as pluggable operators (#579)
    // Full compile+execute with unit args: OperatorTest#temporalAfterWithUnitArgs (#577)

    @Test
    void testTemporalUnitArgParsing_5s() {
        Expression e = parseExpr("5s");
        assertThat(e).isInstanceOf(BareSuffixExpr.class);
        assertThat(((BareSuffixExpr) e).getUnitName().asString()).isEqualTo("s");
    }

    @Test
    void testTemporalUnitArgParsing_5ms() {
        Expression e = parseExpr("5ms");
        assertThat(e).isInstanceOf(BareSuffixExpr.class);
        assertThat(((BareSuffixExpr) e).getUnitName().asString()).isEqualTo("ms");
    }

    @Test
    void testTemporalUnitArgParsing_8d() {
        Expression e = parseExpr("8d");
        assertThat(e).isNotInstanceOf(BareSuffixExpr.class);
    }

    // includes operator ported to OperatorTest (#579)

    @Test
    void testFloatLiteralNotParsedAsUnit_8f() {
        Expression e = parseExpr("8f");
        assertThat(e).isNotInstanceOf(BareSuffixExpr.class);
    }

    private static Expression parseExpr(String expr) {
        return new Antlr4MvelParser().parseExpression(expr).getResult().orElseThrow();
    }

    // ---- in / matches / str[op] operators ----

    // Basic in and matches operators ported to OperatorTest (#579)

    @Disabled("future: matches operator — name matches ... || matches ... (implicit)")
    @Test
    void testImplicitMatchesOperator() {
        String expr = "name matches \"[a-z]*\" || matches \"pippo\"";
    }

    @Disabled("future: matches operator — matches \"[A-Z]*\" (half)")
    @Test
    void testHalfMatchesOperator() {
        String expr = "matches \"[A-Z]*\"";
        // HalfPointFreeExpr
    }

    @Disabled("future: matches operator — not matches \"[A-Z]*\" (half, negated)")
    @Test
    void testHalfMatchesOperatorNegated() {
        String expr = "not matches \"[A-Z]*\"";
        // HalfPointFreeExpr with isNegated()=true
    }

    @Disabled("future: in/matches — regression test for half point-free expressions")
    @Test
    void testRegressionHalfPointFree() {
        // These should parse as their expected types:
        String expr1 = "getAddress().getAddressName().length() == 5"; // BinaryExpr
        String expr2 = "isFortyYearsOld(this, true)";                // MethodCallExpr
        String expr3 = "getName().startsWith(\"M\")";                // MethodCallExpr
        String expr4 = "isPositive($i.intValue())";                  // MethodCallExpr
        String expr5 = "someEntity.someString in (\"1.500\")";       // PointFreeExpr
    }

    // str[op] operators ported to OperatorTest as startsWith/endsWith/strLength (#579)

    // ---- OOPath (#545) ----

    @Disabled("future: OOPath #545 — /wife/children[age > 10]/toys")
    @Test
    void testOOPathExpr() {
        String expr = "/wife/children[age > 10]/toys";
        // OOPathExpr with 3 chunks
    }

    @Disabled("future: OOPath #545 — /wife.children/toys (dot navigation)")
    @Test
    void testOOPathExprWithDot() {
        String expr = "/wife.children/toys";
    }

    @Disabled("future: OOPath #545 — $address : /address[street == \"Elm\",city == \"Big City\"]")
    @Test
    void testOOPathExprWithMultipleCondition() {
        String expr = "$address : /address[street == \"Elm\",city == \"Big City\"]";
    }

    @Disabled("future: OOPath #545 — $toy : /wife/children[age > 10]/toys (with declaration)")
    @Test
    void testOOPathExprWithDeclaration() {
        String expr = "$toy : /wife/children[age > 10]/toys";
    }

    @Disabled("future: OOPath #545 — back-reference ../../name.length")
    @Test
    void testOOPathExprWithBackReference() {
        String expr = "$toy : /wife/children/toys[name.length == ../../name.length]";
        // DrlNameExpr with backReferencesCount=2
    }

    // ---- HalfBinaryExpr ----

    @Disabled("future: HalfBinaryExpr — == \"Mark\" (implicit parameter)")
    @Test
    void testImplicitParameter() {
        String expr = "== \"Mark\"";
        // HalfBinaryExpr with operator EQUALS
    }

    @Disabled("future: HalfBinaryExpr — value > -2 && < -1 (negative)")
    @Test
    void testAndWithImplicitNegativeParameter() {
        String expr = "value > -2 && < -1";
        // BinaryExpr(AND) where right is HalfBinaryExpr(LESS)
    }

    @Disabled("future: HalfBinaryExpr — value (> 1 && < 2)")
    @Test
    void testAndWithImplicitParameterAndParenthesis() {
        String expr = "value (> 1 && < 2)";
    }

    @Disabled("future: HalfBinaryExpr — this (> 1 && < 2)")
    @Test
    void testAndWithImplicitParameterAndParenthesisOnThis() {
        String expr = "this (> 1 && < 2)";
    }

    @Disabled("future: HalfBinaryExpr — value ((> 1 && < 2) || (> 3 && < 4)) (complex)")
    @Test
    void testAndWithImplicitParameterAndParenthesisComplex() {
        String expr = "value ((> 1 && < 2) || (> 3 && < 4))";
    }

    @Disabled("future: HalfBinaryExpr — value.length ((> 1 && < 2) || (> 3 && < 4)) (field)")
    @Test
    void testAndWithImplicitParameterOnField() {
        String expr = "value.length ((> 1 && < 2) || (> 3 && < 4))";
    }

    @Disabled("future: HalfBinaryExpr — value!.length (...) (null-safe field)")
    @Test
    void testAndWithImplicitParameterOnNullSafeField() {
        String expr = "value!.length ((> 1 && < 2) || (> 3 && < 4))";
        // NullSafeFieldAccessExpr on the left side
    }

    @Disabled("future: HalfBinaryExpr — value ((> 1 && < 2) || > 3) (mixed left)")
    @Test
    void testAndWithImplicitParameterMixedLeft() {
        String expr = "value ((> 1 && < 2) || > 3)";
    }

    @Disabled("future: HalfBinaryExpr — value (< 1 || (> 2 && < 3)) (mixed right)")
    @Test
    void testAndWithImplicitParameterMixedRight() {
        String expr = "value (< 1 || (> 2 && < 3))";
    }

    @Disabled("future: HalfBinaryExpr — name == \"Mark\" || == \"Mario\" || == \"Luca\"")
    @Test
    void testOrWithImplicitParameter() {
        String expr = "name == \"Mark\" || == \"Mario\" || == \"Luca\"";
    }

    @Disabled("future: HalfBinaryExpr — name == \"Mark\" && == \"Mario\" && == \"Luca\"")
    @Test
    void testAndWithImplicitParameter() {
        String expr = "name == \"Mark\" && == \"Mario\" && == \"Luca\"";
    }

    @Disabled("future: HalfBinaryExpr — name == \"Mark\" && == \"Mario\" || == \"Luca\"")
    @Test
    void testAndOrWithImplicitParameter() {
        String expr = "name == \"Mark\" && == \"Mario\" || == \"Luca\"";
    }

    @Disabled("future: HalfBinaryExpr — age == 2 && == 3 || == 4")
    @Test
    void testAndOrWithImplicitParameterNumeric() {
        String expr = "age == 2 && == 3 || == 4";
    }

    // ---- modify statement ----

    @Disabled("future: modify — { modify ($p) { name = \"Luca\"; age = \"35\"; } }")
    @Test
    void testModifyStatement() {
        String expr = "{ modify ( $p )  { name = \"Luca\"; age = \"35\"; } }";
    }

    @Disabled("future: modify — { modify { ... } } should fail (no target)")
    @Test
    void testModifyFailing() {
        String expr = "{ modify  { name = \"Luca\", age = \"35\" }; }";
        // Should throw ParseProblemException
    }

    @Disabled("future: modify — trailing semicolon after modify block")
    @Test
    void testModifyStatementSemicolon() {
        String expr = "{ modify ( $p )  { name = \"Luca\"; }; }";
    }

    @Disabled("future: modify — { modify($p) { setAge(1); } }")
    @Test
    void testModifySemiColon() {
        String expr = "{ modify($p) { setAge(1); } }";
    }

    @Disabled("future: modify — multiple statements in modify block")
    @Test
    void testModifyMultiple() {
        String expr = "{ modify($p) { setAge(1); setAge(2); setAge(3); setAge(4); } }";
    }

    @Disabled("future: modify — empty modify block")
    @Test
    void testModifyEmptyBlock() {
        String expr = "{ modify( $s ) { } }";
    }

    @Disabled("future: modify — no semicolon inside modify block")
    @Test
    void testModifyWithoutSemicolon() {
        String expr = "{modify($p) { setAge($p.getAge()+1); } }";
    }

    @Disabled("future: modify — cast expression as modify target")
    @Test
    void testModifyWithCast() {
        String expr = "{modify( (BooleanEvent)$toEdit.get(0) ){  }}";
    }

    @Disabled("future: modify — method expression as modify target (cast + method call)")
    @Test
    void testUncompiledMethod() {
        String expr = "modify( (List)$toEdit.get(0) ){ setEnabled( true ) }";
    }


    @Disabled("future: modify — lambda inside modify block")
    @Test
    void testModifyLambda() {
        String expr = "{  modify($p) {  setCanDrinkLambda(() -> true); } }";
    }

    @Disabled("future: modify — comments inside modify block")
    @Test
    void testModifyWithComments() {
        String expr = "{"
                + "  globalA.add(\"A\");\n"
                + "  modify( $p ) {\n"
                + "    // modify ; something\n"
                + "    /* modify ; something */\n"
                + "    setAge(47);\n"
                + "  }\n"
                + "  globalB.add(\"B\");\n"
                + "  // modify ; something\n"
                + "  /* modify ; something */"
                + "}";
    }

    // ---- with statement (DRL-specific forms) ----

    @Disabled("future: with — { with ($p) { name = \"Luca\"; age = \"35\"; }; }")
    @Test
    void testWithStatement() {
        String expr = "{ with ( $p )  { name = \"Luca\"; age = \"35\"; }; }";
    }

    @Disabled("future: with — { with { ... } } should fail (no target)")
    @Test
    void testWithFailing() {
        String expr = "{ with  { name = \"Luca\", age = \"35\" }; }";
        // Should throw ParseProblemException
    }

    @Disabled("future: with — trailing semicolon after with block")
    @Test
    void testWithStatementSemicolon() {
        String expr = "{ with ( $p )  { name = \"Luca\"; }; }";
    }

    @Disabled("future: with — { with($p) { setAge(1); }; }")
    @Test
    void testWithSemiColon() {
        String expr = "{ with($p) { setAge(1); }; }";
    }

    @Disabled("future: with — empty with block")
    @Test
    void testWithEmptyBlock() {
        String expr = "{ with( $s ) { } }";
    }

    @Disabled("future: with — no semicolon inside with block")
    @Test
    void testWithWithoutSemicolon() {
        String expr = "{with($p) { setAge($p.getAge()+1); } }";
    }

    @Disabled("future: with — cast expression as with target")
    @Test
    void testWithWithCast() {
        String expr = "{with( (BooleanEvent)$toEdit.get(0) ){  }}";
    }

    @Disabled("future: with — constructor assignment as with target")
    @Test
    void testWithConstructor() {
        String expr = "{ with(s1 = new Some()) { }; }";
    }
}
