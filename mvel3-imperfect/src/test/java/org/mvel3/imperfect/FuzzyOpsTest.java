package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyOps;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.MembershipFunction;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class FuzzyOpsTest {

    private final FuzzySetProvider provider = new FuzzySetProvider() {
        @Override
        public MembershipFunction resolve(String setName) {
            if ("hot".equals(setName)) {
                return new TrapezoidalMembership("hot", 25, 30, 100, 100);
            }
            return null;
        }

        @Override
        public Set<String> setNames() {
            return Set.of("hot");
        }
    };

    @Test
    void evaluateFullMembership() {
        Quantity<?> temp = Quantity.of("35", new Celsius());
        FuzzyValue result = FuzzyOps.evaluate(temp, provider, "hot");
        assertThat(result.degree()).isEqualTo(1.0);
        assertThat(result.setName()).isEqualTo("hot");
    }

    @Test
    void evaluatePartialMembership() {
        Quantity<?> temp = Quantity.of("27.5", new Celsius());
        FuzzyValue result = FuzzyOps.evaluate(temp, provider, "hot");
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void evaluateZeroMembership() {
        Quantity<?> temp = Quantity.of("20", new Celsius());
        FuzzyValue result = FuzzyOps.evaluate(temp, provider, "hot");
        assertThat(result.degree()).isEqualTo(0.0);
    }

    @Test
    void unknownSetThrows() {
        Quantity<?> temp = Quantity.of("35", new Celsius());
        assertThatThrownBy(() -> FuzzyOps.evaluate(temp, provider, "unknown"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Unknown fuzzy set");
    }
}
