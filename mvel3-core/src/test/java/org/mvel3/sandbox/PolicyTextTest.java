package org.mvel3.sandbox;

import com.acme.shop.Customer;
import com.acme.shop.Order;
import com.acme.shop.OrderLine;
import com.acme.shop.OrderStatus;
import com.acme.shop.PriceRule;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** What {@link SandboxPolicy#describe()} tells a person or a model, and what {@link SandboxPolicy#fingerprint()} covers. */
class PolicyTextTest {

    private static SandboxPolicy.Builder pricing() {
        return SandboxPolicy.named("pricing-rules")
                            .include(SandboxPolicy.VALUES)
                            .allow(Order.class, m -> m.read("total", "customer")
                                                      .readMutable("lines")
                                                      .write("discount")
                                                      .call("addLine", String.class, int.class)
                                                      .construct(Customer.class, int[].class)
                                                      .constant("MAX_LINES"))
                            .allow(Customer.class, m -> m.read("name"))
                            .writeVariables("result");
    }

    // -- describe

    @Test
    void theDescriptionIsInTheSyntaxOfMvel() {
        SandboxPolicy policy = SandboxPolicy.named("shop")
                                            .allow(Order.class, m -> m.read("total", "customer", "linesByArticle")
                                                                      .readMutable("lines")
                                                                      .write("discount")
                                                                      .call("addLine", String.class, int.class).call("addLine", OrderLine.class)
                                                                      .construct(Customer.class, int[].class)
                                                                      .constant("MAX_LINES"))
                                            .allow(Customer.class, m -> m.read("name"))
                                            .writeVariables("result", "discount")
                                            .build();

        assertThat(policy.describe()).isEqualTo("""
                The script may use only what is listed here.

                com.acme.shop.Customer
                  customer.name : String

                com.acme.shop.Order
                  order.customer : Customer
                  order.lines : List<OrderLine>, can be changed
                  order.linesByArticle : Map<String, List<OrderLine>>
                  order.total : BigDecimal
                  order.discount = BigDecimal
                  order.addLine(OrderLine)
                  order.addLine(String, int) : OrderLine
                  new Order(Customer, int...)
                  Order.MAX_LINES : int

                The script may assign to the variables discount, result.
                Each variable and member must have a known type.
                It cannot declare classes, records, enums or interfaces.
                It cannot pass lambdas or its own objects to the types above that are not of the JDK.
                It may take 1000000 steps and 1000 ms.
                """);
    }

    @Test
    void valuesAreDescribedByTheNamesOfTheirMembers() {
        assertThat(pricing().build().describe())
                .contains("\nTypes of the JDK,", "\n  Iterator: forEachRemaining, hasNext, next, remove\n", "\n  Map.Entry: ", "\n  Runnable: run\n")
                .doesNotContain("getClass", "java.util.");
    }

    @Test
    void theDescriptionFitsIntoAPrompt() {
        assertThat(SandboxPolicy.VALUES.describe().length()).isLessThan(20_000);
    }

    @Test
    void theOrderOfTheGrantsMakesNoDifference() {
        SandboxPolicy other = SandboxPolicy.named("other").writeVariables("result")
                                           .allow(Customer.class, m -> m.read("name"))
                                           .allow(Order.class, m -> m.constant("MAX_LINES").write("discount").read("customer"))
                                           .allow(Order.class, m -> m.construct(Customer.class, int[].class).call("addLine", String.class, int.class)
                                                                     .readMutable("lines").read("total"))
                                           .include(SandboxPolicy.VALUES)
                                           .build();

        assertThat(other.describe()).isEqualTo(pricing().build().describe());
        assertThat(other.fingerprint()).isEqualTo(pricing().build().fingerprint());
    }

    @Test
    void aTypeThatIsOnlyMentionedHasNoEntry() {
        String text = SandboxPolicy.named("shop").allow(Order.class, m -> m.read("customer")).build().describe();

        assertThat(text).contains("order.customer : Customer").doesNotContain("com.acme.shop.Customer", "Person");
    }

    @Test
    void typesToImplementAreSaidToBe() {
        assertThat(SandboxPolicy.named("shop").enable(Feature.HOST_CALLBACKS).allow(PriceRule.class, m -> m.implement()).build().describe())
                .contains("com.acme.shop.PriceRule\n  can be implemented, also with a lambda\n", "It may pass lambdas");
    }

    // -- fingerprint

    /** If this fails, the rules of all policies have changed for everyone who stored a fingerprint. Change it only if that is meant. */
    @Test
    void theFingerprintIsTheSameOnEachJvm() {
        SandboxPolicy policy = SandboxPolicy.named("shop").allow(Order.class, m -> m.read("total", "lines").call("cast", com.acme.shop.Person.class)).build();

        assertThat(policy.fingerprint()).isEqualTo("d757b5bf45cb8d590052056febd9791abfac85df85f90f673f35117435e7fe43");
    }

    @Test
    void theNameIsNotPartOfTheFingerprint() {
        assertThat(SandboxPolicy.named("a").build().fingerprint()).isEqualTo(SandboxPolicy.named("b").build().fingerprint()).matches("[0-9a-f]{64}");
    }

    private static Stream<UnaryOperator<SandboxPolicy.Builder>> changes() {
        return Stream.of(
                b -> b.allow(OrderStatus.class),
                b -> b.allow(Order.class, m -> m.read("status")),
                b -> b.allow(Order.class, m -> m.readFrom("total", "getTotal").readFrom("sum", "getTotal")),
                b -> b.allow(Order.class, m -> m.readMutable("linesByArticle")),
                b -> b.allow(Order.class, m -> m.read("linesByArticle")),
                b -> b.allow(Order.class, m -> m.readFrom("active", "isActive")),
                b -> b.allow(Order.class, m -> m.readFrom("active", "getActive")),
                b -> b.allow(Order.class, m -> m.write("note")),
                b -> b.allow(Order.class, m -> m.call("size")),
                b -> b.allow(Order.class, m -> m.construct()),
                b -> b.allow(OrderStatus.class, m -> m.constant("OPEN")),
                b -> b.allow(PriceRule.class),
                b -> b.allow(PriceRule.class).enable(Feature.HOST_CALLBACKS),
                b -> b.allow(PriceRule.class, m -> m.implement()).enable(Feature.HOST_CALLBACKS),
                b -> b.enable(Feature.DYNAMIC),
                b -> b.enable(Feature.DECLARE_CLASSES),
                b -> b.enable(Feature.HOST_CALLBACKS),
                b -> b.require(Guarantee.SEPARATE_HEAP),
                b -> b.require(Guarantee.HARD_STOP),
                b -> b.require(Guarantee.OS_CONFINED),
                b -> b.writeVariables("other"),
                b -> b.limits(Limits.DEFAULT.withSteps(1)),
                b -> b.limits(Limits.DEFAULT.withDepth(255, 200)),
                b -> b.limits(Limits.DEFAULT.withDepth(256, 199)),
                b -> b.limits(Limits.DEFAULT.withTime(Duration.ofMillis(1))),
                b -> b.limits(Limits.DEFAULT.withAllocatedBytes(1)),
                b -> b.limits(Limits.DEFAULT.withSource(Duration.ofSeconds(6), 64 << 10, 20_000, 200, 1 << 20)),
                b -> b.limits(Limits.DEFAULT.withSource(Duration.ofSeconds(5), 1, 20_000, 200, 1 << 20)),
                b -> b.limits(Limits.DEFAULT.withSource(Duration.ofSeconds(5), 64 << 10, 1, 200, 1 << 20)),
                b -> b.limits(Limits.DEFAULT.withSource(Duration.ofSeconds(5), 64 << 10, 20_000, 1, 1 << 20)),
                b -> b.limits(Limits.DEFAULT.withSource(Duration.ofSeconds(5), 64 << 10, 20_000, 200, 1)),
                b -> b.limits(Limits.DEFAULT.withNumbers(1, 10_000, 1_000)),
                b -> b.limits(Limits.DEFAULT.withNumbers(1_000, 1, 1_000)),
                b -> b.limits(Limits.DEFAULT.withNumbers(1_000, 10_000, 1)),
                b -> b.limits(Limits.DEFAULT.withResultDepth(1)));
    }

    @Test
    void eachChangeOfARuleGivesAnotherFingerprint() {
        List<String> changed = changes().map(c -> c.apply(pricing()).build().fingerprint()).toList();

        assertThat(changed).doesNotHaveDuplicates().doesNotContain(pricing().build().fingerprint());
    }

    @Test
    void theListOfValuesIsPartOfTheFingerprint() {
        SandboxPolicy with    = SandboxPolicy.named("shop").include(SandboxPolicy.VALUES).build();
        SandboxPolicy without = SandboxPolicy.named("shop").build();
        String        list    = ValuesList.get().text();

        assertThat(with.fingerprint()).isNotEqualTo(without.fingerprint());
        assertThat(PolicyText.canonical(with, list)).isNotEqualTo(PolicyText.canonical(with, list.replace("  direct   length()", "  length   length()")));
        assertThat(new ValuesList("type java.util.List\r\n  direct   size()\r\n").text())
                .as("a file from Windows is the same list").isEqualTo("type java.util.List\n  direct   size()\n");
    }

    @Test
    void theVersionOfTheRulesIsPartOfTheFingerprint() {
        assertThat(PolicyText.canonical(SandboxPolicy.HOSTILE, null)).startsWith("5:rules 1:" + PolicyText.RULES_VERSION + " \n");
    }

    @Test
    void eachNameHasItsLengthSoThatNamesCannotRunIntoEachOther() {
        assertThat(PolicyText.canonical(SandboxPolicy.named("shop").writeVariables("a", "bc").build(), null)).contains("\n14:writeVariables [2 1:a 2:bc ]\n");
    }

    @Test
    void aTypeThatIsOnlyMentionedCountsAsItInheritsGrants() {
        SandboxPolicy.Builder builder = SandboxPolicy.named("shop").allow(Order.class, m -> m.read("customer"));

        assertThat(PolicyText.canonical(builder.build(), null)).contains("22:com.acme.shop.Customer 5:CLASS", "[1 20:com.acme.shop.Person ]");
    }
}
