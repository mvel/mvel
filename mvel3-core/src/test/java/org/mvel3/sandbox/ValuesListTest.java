package org.mvel3.sandbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mvel3.sandbox.MemberDescription.Flag;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What {@link SandboxPolicy#VALUES} grants, and how its file is read. */
class ValuesListTest {

    private static final TypeDescriptions VALUES = SandboxPolicy.VALUES.types();

    private static Charge charge(String type, String method, String... parameterTypes) {
        List<MemberDescription> found = VALUES.methods(type, method).stream().filter(m -> m.parameterTypes().equals(List.of(parameterTypes))).toList();
        assertThat(found).as(type + "." + method).hasSizeLessThan(2);
        return found.isEmpty() ? null : found.get(0).charge();
    }

    @Test
    void aMemberKnowsWhatItCosts() {
        assertThat(charge("java.lang.String", "length")).isEqualTo(Charge.DIRECT);
        assertThat(charge("java.lang.String", "trim")).isEqualTo(Charge.LENGTH);
        assertThat(charge("java.lang.String", "indexOf", "java.lang.String")).isEqualTo(Charge.SEARCH);
        assertThat(charge("java.util.List", "contains", "java.lang.Object")).isEqualTo(Charge.ELEMENTS);
    }

    @Test
    void whatIsRefusedOrNotListedIsNotThere() {
        assertThat(VALUES.methods("java.lang.String", "getClass")).isEmpty();
        assertThat(VALUES.methods("java.lang.String", "matches")).isEmpty();
        assertThat(VALUES.methods("java.lang.String", "intern")).isEmpty();
        assertThat(VALUES.methods("java.lang.Character", "getName")).as("everything else").isEmpty();
        assertThat(charge("java.lang.String", "toLowerCase", "java.util.Locale")).as("one overload").isNull();
        assertThat(charge("java.lang.String", "toLowerCase")).isEqualTo(Charge.LENGTH);
        assertThat(VALUES.type("java.lang.Class").map(TypeDescription::members).orElse(List.of())).isEmpty();
    }

    @Test
    void gettersOfValuesAreProperties() {
        assertThat(VALUES.property("java.time.LocalDate", "year").orElseThrow().javaName()).isEqualTo("getYear");
        assertThat(VALUES.property("java.util.List", "empty").orElseThrow().javaName()).isEqualTo("isEmpty");
        assertThat(VALUES.property("java.lang.String", "bytes")).isEmpty();
    }

    @Test
    void methodsAreInheritedButNotConstructorsAndStaticMembers() {
        assertThat(charge("java.util.ArrayList", "toString")).isEqualTo(Charge.ELEMENTS);
        assertThat(charge("java.util.List", "hashCode")).as("an interface has the methods of Object").isNotNull();
        assertThat(VALUES.methods("java.util.List", "of")).isNotEmpty();
        assertThat(VALUES.methods("java.util.ArrayList", "of")).isEmpty();
        assertThat(VALUES.constructors("java.math.BigDecimal")).isNotEmpty().allMatch(c -> c.owner().equals("java.math.BigDecimal"));
    }

    @Test
    void aGenericMethodOfASupertypeIsNotOfferedBesideItsOverride() {
        assertThat(VALUES.methods("java.lang.String", "compareTo")).singleElement()
                                                                   .extracting(MemberDescription::parameterTypes).isEqualTo(List.of("java.lang.String"));
    }

    @Test
    void aRefusalStaysWhateverTheSupertypeSays() {
        ValuesList list = new ValuesList("""
                type java.util.Collection
                  direct   size() isEmpty()

                type java.util.List
                  direct   get(int)
                  refused  size  -- for this test
                """);
        List<MemberDescription> members = list.descriptions().types().values().stream()
                                              .filter(t -> t.name().equals("java.util.List")).findFirst().orElseThrow().members();

        assertThat(members).extracting(MemberDescription::name).containsExactlyInAnyOrder("get", "isEmpty", "empty");
    }

    @Test
    void onlyAFewTypesCanBeImplemented() {
        for (String type : List.of("java.util.Comparator", "java.util.function.Function", "java.lang.Comparable", "java.lang.Runnable")) {
            assertThat(VALUES.type(type).orElseThrow().has(TypeDescription.Flag.IMPLEMENTABLE)).as(type).isTrue();
        }
        for (String type : List.of("java.lang.Iterable", "java.util.Iterator", "java.util.List", "java.lang.CharSequence", "java.lang.Object")) {
            assertThat(VALUES.type(type).orElseThrow().has(TypeDescription.Flag.IMPLEMENTABLE)).as(type).isFalse();
        }
        assertThat(VALUES.type("java.util.Comparator").orElseThrow().functionalMethod().name()).isEqualTo("compare");
    }

    @Test
    void theSolverFindsSupertypesThatAreNotGranted() {
        TypeDescription chrono = VALUES.type("java.time.chrono.ChronoLocalDate").orElseThrow();

        assertThat(chrono.flags()).doesNotContain(TypeDescription.Flag.NAMEABLE);
        assertThat(chrono.members()).isEmpty();
        assertThat(VALUES.type("java.time.LocalDate").orElseThrow().supertypes()).contains("java.time.chrono.ChronoLocalDate");
    }

    @Test
    void eachDescriptionLeadsToItsMember() {
        for (TypeDescription type : VALUES.all()) {
            for (MemberDescription member : type.members()) {
                assertThat(SandboxPolicy.VALUES.member(member)).as(member.toString()).isNotNull();
                assertThat(member.has(Flag.MUTABLE)).isFalse();
            }
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "type java.util.List~  dirct    size()                          | line 2: unknown word 'dirct'",
            "type java.util.List~  host     size()                          | line 2: unknown word 'host'",
            "type java.util.Lst                                             | line 1: there is no type java.util.Lst",
            "type java.util.List~~type java.util.List                       | line 3: the type is there twice",
            "type java.util.List~  direct   size()~  refused  size()        | line 3: size() is there twice",
            "type java.util.List~  direct   size()~  refused  size          | line 2: size() is allowed, but its name is refused",
            "type java.util.List~  direct   length()                        | line 2: java.util.List has no length()",
            "type java.util.List~  implement size()                         | line 2: 'implement' stands alone",
            "  direct size()                                                | line 1: expected 'type'"})
    void mistakesInTheFileAreFoundWithTheirLine(String file, String message) {
        assertThatThrownBy(() -> new ValuesList(("|" + file).substring(1).replace('~', '\n')))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(message);
    }

    @Test
    void aReasonMayRunOverSeveralLines() {
        ValuesList list = new ValuesList("""
                type java.util.List
                  direct   size()
                           isEmpty()
                  refused  get  -- a reason that goes on
                           contains(Object)  in the next line
                """);

        assertThat(list.entries()).singleElement().satisfies(e -> assertThat(e.decisions.keySet()).containsExactly("size()", "isEmpty()", "get"));
    }

    /** Runs in a JVM of its own, as other tests here read the list. */
    @Test
    void theListIsNotReadBeforeItIsNeeded() throws Exception {
        Process process = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-verbose:class", "-cp", System.getProperty("java.class.path"),
                                             Loading.class.getName()).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());

        assertThat(process.waitFor()).as(output).isZero();
        assertThat(output).contains("org.mvel3.sandbox.SandboxPolicy ").doesNotContain("org.mvel3.sandbox.ValuesList$Holder");
    }

    static final class Loading {
        public static void main(String[] args) throws IOException {
            SandboxPolicy policy = SandboxPolicy.named("shop").include(SandboxPolicy.VALUES).allow(com.acme.shop.Order.class, m -> m.read("total")).build();
            System.out.println(policy + " " + policy.includesValues());
        }
    }
}
