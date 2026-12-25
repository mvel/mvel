package org.mvel3.transpiler;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.EpistemicState;
import org.mvel3.imperfect.EpistemicStateCombine;
import org.mvel3.imperfect.ImperfectDiscount;

class EpistemicStateTranspilerTest implements TranspilerTest {

    // -----------------------------------------------------------------------
    // Factory calls — static method invocations pass through unchanged
    // -----------------------------------------------------------------------

    @Test
    void of_fourComponentConstructor() {
        test(ctx -> ctx.addImport(EpistemicState.class.getCanonicalName()),
             "EpistemicState.of(0.7, 0.1, 0.15, 0.05)",
             "return EpistemicState.of(0.7, 0.1, 0.15, 0.05);");
    }

    @Test
    void known_convenienceFactory() {
        test(ctx -> ctx.addImport(EpistemicState.class.getCanonicalName()),
             "EpistemicState.known(0.8)",
             "return EpistemicState.known(0.8);");
    }

    @Test
    void vacuous_convenienceFactory() {
        test(ctx -> ctx.addImport(EpistemicState.class.getCanonicalName()),
             "EpistemicState.vacuous()",
             "return EpistemicState.vacuous();");
    }

    // -----------------------------------------------------------------------
    // ~combine — rewrites to EpistemicStateCombine.evaluate(left, right)
    // -----------------------------------------------------------------------

    @Test
    void combine_operatorRewritesToStaticCall() {
        test(ctx -> {
                 ctx.addImport(EpistemicState.class.getCanonicalName());
                 ctx.addImport(EpistemicStateCombine.class.getCanonicalName());
                 ctx.addDeclaration("diagnosis", EpistemicState.class);
                 ctx.addDeclaration("labResult", EpistemicState.class);
                 ctx.addOperator(EpistemicStateCombine.class);
             },
             "diagnosis ~combine labResult",
             "return EpistemicStateCombine.evaluate(diagnosis, labResult);");
    }

    @Test
    void combine_chainedRewritesNested() {
        test(ctx -> {
                 ctx.addImport(EpistemicState.class.getCanonicalName());
                 ctx.addImport(EpistemicStateCombine.class.getCanonicalName());
                 ctx.addDeclaration("a", EpistemicState.class);
                 ctx.addDeclaration("b", EpistemicState.class);
                 ctx.addDeclaration("c", EpistemicState.class);
                 ctx.addOperator(EpistemicStateCombine.class);
             },
             "(a ~combine b) ~combine c",
             "return EpistemicStateCombine.evaluate((EpistemicStateCombine.evaluate(a, b)), c);");
    }

    // -----------------------------------------------------------------------
    // ~discount — rewrites to ImperfectDiscount.evaluate(left, right)
    // -----------------------------------------------------------------------

    @Test
    void discount_operatorRewritesToStaticCall() {
        test(ctx -> {
                 ctx.addImport(EpistemicState.class.getCanonicalName());
                 ctx.addImport(ImperfectDiscount.class.getCanonicalName());
                 ctx.addDeclaration("nurseAssessment", EpistemicState.class);
                 ctx.addOperator(ImperfectDiscount.class);
             },
             "nurseAssessment ~discount 0.5",
             "return ImperfectDiscount.evaluate(nurseAssessment, 0.5);");
    }

    // -----------------------------------------------------------------------
    // Numeric comparison — toCrisp() insertion for relational operators
    // -----------------------------------------------------------------------

    @Test
    void greaterThan_insertsToCrisp() {
        test(ctx -> {
                 ctx.addImport(EpistemicState.class.getCanonicalName());
                 ctx.addDeclaration("diagnosis", EpistemicState.class);
             },
             "diagnosis > 0.5",
             "return diagnosis.toCrisp() > 0.5;");
    }

    @Test
    void lessThan_insertsToCrisp() {
        test(ctx -> {
                 ctx.addImport(EpistemicState.class.getCanonicalName());
                 ctx.addDeclaration("diagnosis", EpistemicState.class);
             },
             "diagnosis < 0.3",
             "return diagnosis.toCrisp() < 0.3;");
    }

    @Test
    void greaterThanOrEqual_insertsToCrisp() {
        test(ctx -> {
                 ctx.addImport(EpistemicState.class.getCanonicalName());
                 ctx.addDeclaration("diagnosis", EpistemicState.class);
             },
             "diagnosis >= 0.5",
             "return diagnosis.toCrisp() >= 0.5;");
    }

}
