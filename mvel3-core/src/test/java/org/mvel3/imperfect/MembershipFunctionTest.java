package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

class MembershipFunctionTest {

    @Test
    void triangularPeakAtCenter() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(25))).isEqualTo(1.0);
    }

    @Test
    void triangularZeroOutsideBounds() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(15))).isEqualTo(0.0);
        assertThat(fn.evaluate(BigDecimal.valueOf(35))).isEqualTo(0.0);
    }

    @Test
    void triangularLinearInterpolation() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(BigDecimal.valueOf(22.5))).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void trapezoidalFullMembershipInPlateau() {
        var fn = new TrapezoidalMembership("hot", 25, 30, 100, 100);
        assertThat(fn.evaluate(BigDecimal.valueOf(50))).isEqualTo(1.0);
        assertThat(fn.evaluate(BigDecimal.valueOf(30))).isEqualTo(1.0);
    }

    @Test
    void trapezoidalRampUp() {
        var fn = new TrapezoidalMembership("hot", 25, 30, 100, 100);
        assertThat(fn.evaluate(BigDecimal.valueOf(27.5))).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void trapezoidalZeroBelowLeft() {
        var fn = new TrapezoidalMembership("hot", 25, 30, 100, 100);
        assertThat(fn.evaluate(BigDecimal.valueOf(20))).isEqualTo(0.0);
    }

    @Test
    void gaussianPeakAtCenter() {
        var fn = new GaussianMembership("medium", 50, 10);
        assertThat(fn.evaluate(BigDecimal.valueOf(50))).isEqualTo(1.0);
    }

    @Test
    void gaussianSymmetricFalloff() {
        var fn = new GaussianMembership("medium", 50, 10);
        double left = fn.evaluate(BigDecimal.valueOf(40));
        double right = fn.evaluate(BigDecimal.valueOf(60));
        assertThat(left).isCloseTo(right, within(1e-10));
        assertThat(left).isGreaterThan(0.0).isLessThan(1.0);
    }

    @Test
    void sigmoidRisesAroundCenter() {
        var fn = new SigmoidMembership("rising", 50, 0.5);
        assertThat(fn.evaluate(BigDecimal.valueOf(50))).isCloseTo(0.5, within(1e-10));
        assertThat(fn.evaluate(BigDecimal.valueOf(60))).isGreaterThan(0.5);
        assertThat(fn.evaluate(BigDecimal.valueOf(40))).isLessThan(0.5);
    }

    @Test
    void nullInputReturnsZero() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.evaluate(null)).isEqualTo(0.0);
    }

    @Test
    void nameReturned() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.name()).isEqualTo("warm");
    }

    @Test
    void unitDefaultsToNull() {
        var fn = new TriangularMembership("warm", 20, 25, 30);
        assertThat(fn.unit()).isNull();
    }
}
