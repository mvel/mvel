package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.imperfect.fuzzy.MembershipFunction;
import org.mvel3.units.Quantity;
import org.mvel3.units.temperature.Celsius;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class FuzzySerializationTest {

    // --- FuzzyValue prose/annotation tests ---

    @Test
    void toProseStringWithSetName() {
        var fv = new FuzzyValue(0.72, "hot");
        assertThat(fv.toProseString()).isEqualTo("hot (0.72)");
    }

    @Test
    void toProseStringFullMembership() {
        var fv = new FuzzyValue(1.0, "hot");
        assertThat(fv.toProseString()).isEqualTo("hot (1.0)");
    }

    @Test
    void toProseStringZeroMembership() {
        var fv = new FuzzyValue(0.0, "cold");
        assertThat(fv.toProseString()).isEqualTo("cold (0.0)");
    }

    @Test
    void toProseStringNullSetName() {
        var fv = FuzzyValue.and(new FuzzyValue(0.7, "hot"), new FuzzyValue(0.3, "humid"));
        assertThat(fv.toProseString()).isEqualTo("0.3");
    }

    @Test
    void toAnnotatedStringWithTemplate() {
        var fv = new FuzzyValue(0.72, "hot");
        assertThat(fv.toAnnotatedString("the {subject} is {set} ({degree})", "water"))
            .isEqualTo("the water is hot (0.72)");
    }

    @Test
    void toAnnotatedStringDifferentSubject() {
        var fv = new FuzzyValue(0.85, "fast");
        assertThat(fv.toAnnotatedString("the {subject} is {set} ({degree})", "car"))
            .isEqualTo("the car is fast (0.85)");
    }

    @Test
    void toJsonString() {
        var fv = new FuzzyValue(0.72, "hot");
        assertThat(fv.toJsonString()).isEqualTo("{\"set\": \"hot\", \"degree\": 0.72}");
    }

    @Test
    void toJsonStringNullSetName() {
        var fv = FuzzyValue.and(new FuzzyValue(0.5, "a"), new FuzzyValue(0.3, "b"));
        assertThat(fv.toJsonString()).isEqualTo("{\"degree\": 0.3}");
    }

    // --- FuzzyProfile tests ---

    private final FuzzySetProvider provider = new FuzzySetProvider() {
        @Override
        public MembershipFunction resolve(String setName) {
            return switch (setName) {
                case "cold" -> new TrapezoidalMembership("cold", -100, -100, 10, 20);
                case "warm" -> new TrapezoidalMembership("warm", 15, 22, 28, 35);
                case "hot" -> new TrapezoidalMembership("hot", 25, 30, 100, 100);
                default -> null;
            };
        }

        @Override
        public Set<String> setNames() {
            return Set.of("cold", "warm", "hot");
        }
    };

    @Test
    void profileEvaluatesAllSets() {
        Quantity<?> temp = Quantity.of("27.5", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        assertThat(profile.values()).hasSize(3);
    }

    @Test
    void profileSortedByDegreeDescending() {
        Quantity<?> temp = Quantity.of("27.5", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        var values = profile.values();
        for (int i = 0; i < values.size() - 1; i++) {
            assertThat(values.get(i).degree())
                .isGreaterThanOrEqualTo(values.get(i + 1).degree());
        }
    }

    @Test
    void profileToProseExcludesZero() {
        Quantity<?> temp = Quantity.of("27.5", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        String prose = profile.toProse();
        assertThat(prose).doesNotContain("cold");
        assertThat(prose).contains("warm");
        assertThat(prose).contains("hot");
    }

    @Test
    void profileToProseFormat() {
        Quantity<?> temp = Quantity.of("35", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        assertThat(profile.toProse()).isEqualTo("hot (1.0)");
    }

    @Test
    void profileFullMembershipOnlyOneNonZero() {
        Quantity<?> temp = Quantity.of("5", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        assertThat(profile.toProse()).isEqualTo("cold (1.0)");
    }

    @Test
    void profileToJsonString() {
        Quantity<?> temp = Quantity.of("35", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        String json = profile.toJsonString();
        assertThat(json).contains("\"set\": \"hot\"");
        assertThat(json).contains("\"degree\": 1.0");
    }

    @Test
    void profileMultiValueProse() {
        Quantity<?> temp = Quantity.of("27.5", new Celsius());
        FuzzyProfile profile = FuzzyProfile.of(temp, provider);
        String prose = profile.toProse();
        assertThat(prose).matches("\\w+ \\(\\d+\\.\\d+\\), \\w+ \\(\\d+\\.\\d+\\)");
    }
}
