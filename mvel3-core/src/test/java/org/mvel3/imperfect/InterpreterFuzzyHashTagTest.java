package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpretedEvaluator;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class InterpreterFuzzyHashTagTest {

    private final FuzzySetProvider provider = name -> {
        if ("hot".equals(name)) {
            return new TrapezoidalMembership("hot", 25, 30, 100, 100);
        }
        if ("cold".equals(name)) {
            return new TrapezoidalMembership("cold", -100, -100, 10, 15);
        }
        return null;
    };

    @SuppressWarnings("unchecked")
    private <T> T eval(String expression, Map<String, Object> vars) {
        return (T) new InterpretedEvaluator<>(expression)
            .withFuzzySetProvider(provider)
            .eval(new HashMap<>(vars));
    }

    @Test
    void hashTagProducesFuzzyValue() {
        FuzzyValue result = eval("temperature#hot",
            Map.of("temperature", Quantity.of("35", new Celsius())));
        assertThat(result.degree()).isEqualTo(1.0);
        assertThat(result.setName()).isEqualTo("hot");
    }

    @Test
    void hashTagPartialMembership() {
        FuzzyValue result = eval("temperature#hot",
            Map.of("temperature", Quantity.of("27.5", new Celsius())));
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void hashTagZeroMembership() {
        FuzzyValue result = eval("temperature#hot",
            Map.of("temperature", Quantity.of("20", new Celsius())));
        assertThat(result.degree()).isEqualTo(0.0);
    }

    @Test
    void unknownSetThrows() {
        assertThatThrownBy(() -> eval("temperature#warm",
            Map.of("temperature", Quantity.of("35", new Celsius()))))
            .hasMessageContaining("Unknown fuzzy set");
    }

    @Test
    void noProviderThrows() {
        assertThatThrownBy(() ->
            new InterpretedEvaluator<>("temperature#hot")
                .eval(new HashMap<>(Map.of("temperature", Quantity.of("35", new Celsius())))))
            .hasMessageContaining("FuzzySetProvider");
    }
}
