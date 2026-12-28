package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.imperfect.Defuzzifier;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.MembershipFunction;
import org.mvel3.imperfect.TrapezoidalMembership;
import org.mvel3.imperfect.TriangularMembership;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK for fuzzy membership values.
 *
 * Theme: a building climate control system evaluates temperature and humidity
 * sensors to decide when to activate heating, cooling, and dehumidification.
 * Each test is a scenario the system would encounter.
 */
public class FuzzyTest implements DualModeTest {

    // --- Climate comfort fuzzy sets ---
    // These define what "hot", "cold", "comfortable", and "humid" mean
    // for a building automation system, all in Celsius / percent RH.

    static final MembershipFunction HOT  = new TrapezoidalMembership("hot", 25, 30, 50, 50);
    static final MembershipFunction COLD = new TrapezoidalMembership("cold", -20, -20, 10, 18);
    static final MembershipFunction COMFORTABLE = new TriangularMembership("comfortable", 18, 22, 26);
    static final MembershipFunction HUMID = new TrapezoidalMembership("humid", 50, 65, 100, 100);
    static final MembershipFunction DRY  = new TrapezoidalMembership("dry", 0, 0, 25, 35);

    static final FuzzySetProvider CLIMATE_SETS = new FuzzySetProvider() {
        @Override
        public MembershipFunction resolve(String name) {
            return switch (name) {
                case "hot" -> HOT;
                case "cold" -> COLD;
                case "comfortable" -> COMFORTABLE;
                case "humid" -> HUMID;
                case "dry" -> DRY;
                default -> null;
            };
        }

        @Override
        public Set<String> setNames() {
            return Set.of("hot", "cold", "comfortable", "humid", "dry");
        }
    };

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.fuzzy.FuzzyValue");
        imports.add("org.mvel3.imperfect.fuzzy.FuzzyOps");
        imports.add("org.mvel3.imperfect.fuzzy.FuzzySetProvider");
        imports.add("org.mvel3.units.Quantity");
        imports.add("org.mvel3.units.temperature.Temperature");
        return imports;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> CLIMATE_TYPES = Map.of(
        "temperature", Type.type(Quantity.class, "<Temperature>"),
        "humidity",    Type.type(Quantity.class, "<Temperature>"), // stand-in: no Humidity dimension yet; works because membership fns use siValue() directly
        "climateProvider", Type.type(FuzzySetProvider.class)
    );

    private Map<String, Object> climateVars(double tempC, double humidityPct) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("temperature", Quantity.of(String.valueOf(tempC), new Celsius()));
        vars.put("humidity", Quantity.of(String.valueOf(humidityPct), new Celsius()));
        vars.put("climateProvider", CLIMATE_SETS);
        return vars;
    }

    private Object evalClimate(ExecutionMode mode, String expr, double tempC, double humidityPct) {
        return eval(mode, expr, CLIMATE_TYPES, climateVars(tempC, humidityPct));
    }

    // ================================================================
    // Theme 1: Membership Evaluation — what degree does a reading have?
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void summerAfternoon_fullyHot(ExecutionMode mode) {
        // 35°C is well above the "hot" plateau (30-50°C) — fully hot
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#hot", 35, 50);
        assertThat(result.degree()).isEqualTo(1.0);
        assertThat(result.setName()).isEqualTo("hot");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void springMorning_partiallyHot(ExecutionMode mode) {
        // 27.5°C is halfway up the ramp (25-30°C) — 50% hot
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#hot", 27.5, 50);
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void winterMorning_notHot(ExecutionMode mode) {
        // 15°C is below the "hot" threshold — zero membership
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#hot", 15, 50);
        assertThat(result.degree()).isEqualTo(0.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void winterMorning_fullyCold(ExecutionMode mode) {
        // 5°C is in the "cold" plateau (-20 to 10°C) — fully cold
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#cold", 5, 50);
        assertThat(result.degree()).isEqualTo(1.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comfortableRoom(ExecutionMode mode) {
        // 22°C is the peak of the "comfortable" triangle — fully comfortable
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#comfortable", 22, 50);
        assertThat(result.degree()).isEqualTo(1.0);
    }

    // ================================================================
    // Theme 2: Fuzzy Algebra — combining conditions for decisions
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hotAndHumid_activateCoolingAndDehumidifier(ExecutionMode mode) {
        // 35°C (fully hot) AND 80% RH (fully humid) → min(1.0, 1.0) = 1.0
        // Both conditions met — activate both systems at full power
        FuzzyValue result = (FuzzyValue) evalClimate(mode,
            "temperature#hot && humidity#humid", 35, 80);
        assertThat(result.degree()).isEqualTo(1.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void warmAndHumid_reducedCooling(ExecutionMode mode) {
        // 27.5°C (50% hot) AND 80% RH (fully humid) → min(0.5, 1.0) = 0.5
        // Hot condition is the bottleneck
        FuzzyValue result = (FuzzyValue) evalClimate(mode,
            "temperature#hot && humidity#humid", 27.5, 80);
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hotOrHumid_activateEitherSystem(ExecutionMode mode) {
        // 27.5°C (50% hot) OR 80% RH (fully humid) → max(0.5, 1.0) = 1.0
        // Either condition triggers — OR picks the stronger signal
        FuzzyValue result = (FuzzyValue) evalClimate(mode,
            "temperature#hot || humidity#humid", 27.5, 80);
        assertThat(result.degree()).isEqualTo(1.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void notHot_heatingCandidate(ExecutionMode mode) {
        // !(35°C is hot) → 1.0 - 1.0 = 0.0 — NOT a heating candidate
        FuzzyValue result = (FuzzyValue) evalClimate(mode,
            "!(temperature#hot)", 35, 50);
        assertThat(result.degree()).isEqualTo(0.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void notHot_winterHeatingCandidate(ExecutionMode mode) {
        // !(15°C is hot) → 1.0 - 0.0 = 1.0 — IS a heating candidate
        FuzzyValue result = (FuzzyValue) evalClimate(mode,
            "!(temperature#hot)", 15, 50);
        assertThat(result.degree()).isEqualTo(1.0);
    }

    // ================================================================
    // Theme 3: Threshold Decisions — when to actually turn things on
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hotAboveThreshold_activateCooling(ExecutionMode mode) {
        // 35°C is fully hot (1.0), threshold is 0.7 → activate
        Object result = evalClimate(mode, "(temperature#hot).degree() > 0.7", 35, 50);
        assertThat(result).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void hotBelowThreshold_dontActivate(ExecutionMode mode) {
        // 27°C is 40% hot, threshold is 0.7 → don't activate
        Object result = evalClimate(mode, "(temperature#hot).degree() > 0.7", 27, 50);
        assertThat(result).isEqualTo(false);
    }

    // ================================================================
    // Theme 4: Cross-Domain — combining different physical quantities
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void crossDomain_temperatureAndHumidity(ExecutionMode mode) {
        // Different physical domains (temperature + humidity) produce
        // FuzzyValues that can be combined — degrees are universal
        FuzzyValue result = (FuzzyValue) evalClimate(mode,
            "temperature#comfortable && humidity#dry", 22, 20);
        // 22°C is fully comfortable (1.0), 20% RH is fully dry (1.0)
        assertThat(result.degree()).isEqualTo(1.0);
    }

    // ================================================================
    // Theme 5: Error Handling — clear messages for misconfiguration
    // ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unknownFuzzySet_clearError(ExecutionMode mode) {
        assertThatThrownBy(() -> evalClimate(mode, "temperature#warm", 22, 50))
            .hasMessageContaining("Unknown fuzzy set");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void qualifiedHashTag_providerDotSetName(ExecutionMode mode) {
        // temperature#climateProvider.hot — explicit provider qualification
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#climateProvider.hot", 35, 50);
        assertThat(result.degree()).isEqualTo(1.0);
        assertThat(result.setName()).isEqualTo("hot");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void qualifiedHashTag_partialMembership(ExecutionMode mode) {
        // 27.5°C is halfway up the ramp — 50% hot via qualified provider
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#climateProvider.hot", 27.5, 50);
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void parameterizedHashTag_argsPassedThrough(ExecutionMode mode) {
        // temperature#climateProvider.hot(0.7) — args are parsed and passed through
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#climateProvider.hot(0.7)", 35, 50);
        assertThat(result.degree()).isEqualTo(1.0);
        assertThat(result.setName()).isEqualTo("hot");
    }
// ================================================================
// Theme 6: Defuzzification — converting fuzzy output back to crisp
// ================================================================

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void defuzzify_evaluatedValueCarriesSource(ExecutionMode mode) {
        // FuzzyValues from MVEL evaluation carry their source MembershipFunction
        FuzzyValue result = (FuzzyValue) evalClimate(mode, "temperature#hot", 35, 50);
        assertThat(result.source()).isNotNull();
        assertThat(result.source().name()).isEqualTo("hot");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void defuzzify_centroid_climateControlFanSpeed(ExecutionMode mode) {
        // 27.5°C is 50% hot — use that activation to drive a fan speed output set
        FuzzyValue hotActivation = (FuzzyValue) evalClimate(mode, "temperature#hot", 27.5, 50);

        var    fanHigh          = new TriangularMembership("high", 50, 75, 100);
        var    outputActivation = new FuzzyValue(hotActivation.degree(), "high", fanHigh);
        double fanSpeed         = Defuzzifier.centroid().defuzzify(java.util.List.of(outputActivation));

        assertThat(fanSpeed).isCloseTo(75.0, within(1.0));
    }


}
