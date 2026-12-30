package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.imperfect.AggregationStrategy;
import org.mvel3.imperfect.Defuzzifier;
import org.mvel3.imperfect.FuzzyProfile;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.MembershipFunction;
import org.mvel3.imperfect.TrapezoidalMembership;
import org.mvel3.imperfect.TriangularMembership;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;

import java.util.HashMap;
import java.util.List;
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
        imports.add("org.mvel3.imperfect.FuzzyProfile");
        imports.add("org.mvel3.imperfect.Defuzzifier");
        imports.add("org.mvel3.imperfect.TriangularMembership");
        imports.add("org.mvel3.imperfect.AggregationStrategy");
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

    // --- Fan speed output fuzzy sets ---
    // Output sets for defuzzification: given a temperature assessment,
    // what fan speed should the building set?

    static final TriangularMembership FAN_OFF    = new TriangularMembership("off", 0, 0, 25);
    static final TriangularMembership FAN_LOW    = new TriangularMembership("low", 15, 30, 45);
    static final TriangularMembership FAN_MEDIUM = new TriangularMembership("medium", 35, 50, 65);
    static final TriangularMembership FAN_HIGH   = new TriangularMembership("high", 55, 75, 95);
    static final TriangularMembership FAN_FULL   = new TriangularMembership("full", 80, 100, 100);

    static final FuzzySetProvider FAN_SPEED_SETS = new FuzzySetProvider() {
        @Override
        public MembershipFunction resolve(String name) {
            return switch (name) {
                case "off" -> FAN_OFF;
                case "low" -> FAN_LOW;
                case "medium" -> FAN_MEDIUM;
                case "high" -> FAN_HIGH;
                case "full" -> FAN_FULL;
                default -> null;
            };
        }

        @Override
        public Set<String> setNames() {
            return Set.of("off", "low", "medium", "high", "full");
        }
    };

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> DEFUZZ_TYPES = Map.of(
        "temperature", Type.type(Quantity.class, "<Temperature>"),
        "fanSpeedProvider", Type.type(FuzzySetProvider.class)
    );

    private Map<String, Object> defuzzVars(double tempC) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("temperature", Quantity.of(String.valueOf(tempC), new Celsius()));
        vars.put("fanSpeedProvider", FAN_SPEED_SETS);
        return vars;
    }

    private Object evalDefuzz(ExecutionMode mode, String expr, double tempC) {
        return eval(mode, expr, DEFUZZ_TYPES, defuzzVars(tempC));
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
    // Theme 6: Defuzzification — full pipeline in MVEL expressions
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
    void defuzzify_centroid_fanSpeedFromTemperature(ExecutionMode mode) {
        // 22°C is comfortable — evaluate against fan speed sets,
        // defuzzify to get recommended fan speed percentage
        Object result = evalDefuzz(mode,
            "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.centroid())",
            22);
        assertThat((double) result).isGreaterThan(0.0);
        assertThat((double) result).isLessThan(100.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void defuzzify_allSixMethods_returnFiniteValues(ExecutionMode mode) {
        // 27.5°C (partially hot) — all six methods return a finite fan speed
        String[] methods = {"centroid", "bisector", "meanOfMaximum",
                            "weightedAverage", "smallestOfMaximum", "largestOfMaximum"};
        for (String method : methods) {
            Object result = evalDefuzz(mode,
                "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier." + method + "())",
                27.5);
            assertThat((double) result)
                .as("Defuzzifier.%s() at 27.5°C", method)
                .isFinite()
                .isGreaterThanOrEqualTo(0.0)
                .isLessThanOrEqualTo(100.0);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void defuzzify_hotterTemperature_higherFanSpeed(ExecutionMode mode) {
        // Hotter temperature should produce higher fan speed via centroid
        double fanAt22 = (double) evalDefuzz(mode,
            "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.centroid())", 22);
        double fanAt35 = (double) evalDefuzz(mode,
            "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.centroid())", 35);
        assertThat(fanAt35).isGreaterThan(fanAt22);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void defuzzify_somMomLom_bracketingInvariant(ExecutionMode mode) {
        // SOM <= MOM <= LOM must hold for any input
        double som = (double) evalDefuzz(mode,
            "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.smallestOfMaximum())", 27.5);
        double mom = (double) evalDefuzz(mode,
            "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.meanOfMaximum())", 27.5);
        double lom = (double) evalDefuzz(mode,
            "FuzzyProfile.of(temperature, fanSpeedProvider).defuzzify(Defuzzifier.largestOfMaximum())", 27.5);
        assertThat(som).isLessThanOrEqualTo(mom);
        assertThat(mom).isLessThanOrEqualTo(lom);
    }

    // ================================================================
    // Theme 7: Rule Aggregation — combining multiple rules in MVEL
    // ================================================================

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> AGG_TYPES = Map.of(
        "temperature", Type.type(Quantity.class, "<Temperature>"),
        "ruleOutputs", Type.type(List.class)
    );

    private Map<String, Object> aggVars(double degree1, double degree2) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("temperature", Quantity.of("27.5", new Celsius()));
        vars.put("ruleOutputs", List.of(
                new FuzzyValue(degree1, "high", FAN_HIGH),
                new FuzzyValue(degree2, "high", FAN_HIGH)));
        return vars;
    }

    private Object evalAgg(ExecutionMode mode, String expr, double d1, double d2) {
        return eval(mode, expr, AGG_TYPES, aggVars(d1, d2));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aggregate_max_picksDominantRule(ExecutionMode mode) {
        // Two rules activate "high" fan speed — max picks the stronger
        FuzzyValue result = (FuzzyValue) evalAgg(mode,
            "AggregationStrategy.max().aggregate(ruleOutputs)", 0.7, 0.4);
        assertThat(result.degree()).isEqualTo(0.7);
        assertThat(result.setName()).isEqualTo("high");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aggregate_probabilisticOr_combinesRules(ExecutionMode mode) {
        // P(A or B) = 1 - (1-0.7)(1-0.4) = 0.82
        FuzzyValue result = (FuzzyValue) evalAgg(mode,
            "AggregationStrategy.probabilisticOr().aggregate(ruleOutputs)", 0.7, 0.4);
        assertThat(result.degree()).isCloseTo(0.82, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aggregate_allFourStrategies_returnValidResults(ExecutionMode mode) {
        String[] strategies = {"max", "probabilisticOr", "boundedSum", "normalizedSum"};
        for (String strategy : strategies) {
            FuzzyValue result = (FuzzyValue) evalAgg(mode,
                "AggregationStrategy." + strategy + "().aggregate(ruleOutputs)", 0.7, 0.4);
            assertThat(result.degree())
                .as("AggregationStrategy.%s()", strategy)
                .isGreaterThan(0.0)
                .isLessThanOrEqualTo(1.0);
            assertThat(result.setName()).isEqualTo("high");
            assertThat(result.source()).isSameAs(FAN_HIGH);
        }
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aggregate_probabilisticOr_greaterThanOrEqualMax(ExecutionMode mode) {
        // Probabilistic OR always >= max for independent events
        FuzzyValue maxResult = (FuzzyValue) evalAgg(mode,
            "AggregationStrategy.max().aggregate(ruleOutputs)", 0.7, 0.4);
        FuzzyValue probResult = (FuzzyValue) evalAgg(mode,
            "AggregationStrategy.probabilisticOr().aggregate(ruleOutputs)", 0.7, 0.4);
        assertThat(probResult.degree()).isGreaterThanOrEqualTo(maxResult.degree());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aggregate_thenDefuzzify_fullPipeline(ExecutionMode mode) {
        // Aggregate two rule outputs, build a profile, defuzzify — complete pipeline
        FuzzyValue aggregated = (FuzzyValue) evalAgg(mode,
            "AggregationStrategy.max().aggregate(ruleOutputs)", 0.7, 0.4);
        // Use the aggregated result to defuzzify via Java (the pipeline chain)
        var profile = new FuzzyProfile(List.of(aggregated));
        double fanSpeed = profile.defuzzify(Defuzzifier.centroid());
        assertThat(fanSpeed).isGreaterThan(FAN_HIGH.domain()[0]);
        assertThat(fanSpeed).isLessThan(FAN_HIGH.domain()[1]);
    }
}
