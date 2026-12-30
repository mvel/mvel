package org.mvel3.sandbox;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.runtime.Guards;
import org.mvel3.sandbox.runtime.Guards.Guard;
import org.mvel3.sandbox.runtime.Guards.Kind;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each member that a script may use is charged by something. */
class GuardsTest {

    private static Class<?> typeOf(Member member) {
        return member instanceof Method method ? method.getReturnType() : member instanceof Field field ? field.getType() : ((Constructor<?>) member).getDeclaringClass();
    }

    @Test
    void eachMemberIsCharged() {
        List<String> missing = new ArrayList<>();
        List<String> wrong   = new ArrayList<>();
        int          found   = 0;
        for (ValuesList.Entry entry : ValuesList.get().entries()) {
            for (Map.Entry<String, Member> each : entry.members.entrySet()) {
                Member  member   = each.getValue();
                String  name     = entry.type.getSimpleName() + " " + each.getKey();
                Charge  charge   = entry.decisions.get(each.getKey()).charge();
                boolean isDirect = charge == Charge.DIRECT || charge == Charge.SLOW;
                try {
                    Guard guard = Guards.of(member, charge);
                    if (guard.kind() == Kind.REPLACED) {
                        found++;
                        if (isDirect) {wrong.add(name + " is 'direct', but is replaced");}
                        Class<?> result = guard.replacement().getReturnType();
                        // the collections are classes of ours, which only have the interface in common with those of the JDK
                        if (!typeOf(member).isAssignableFrom(result) && !(member instanceof Constructor && result.isAssignableFrom(typeOf(member)))) {wrong.add(name + " gives " + result);}
                    }
                } catch (IllegalStateException e) {
                    missing.add(name);
                }
            }
        }
        assertThat(missing).isEmpty();
        assertThat(wrong).isEmpty();
        assertThat(found).isGreaterThan(600);
    }

    @Test
    void whatIsCheckedBeforeADirectCall() throws Exception {
        assertThat(Guards.of(LocalDate.class.getMethod("plus", long.class, TemporalUnit.class), Charge.DIRECT).checkedArguments()).containsExactly(1);
        assertThat(Guards.of(LocalDate.class.getMethod("plusDays", long.class), Charge.DIRECT).checkedArguments()).isEmpty();
        assertThat(Guards.of(LocalDate.class.getMethod("getYear"), Charge.DIRECT).isReceiverChecked()).isFalse();
        assertThat(Guards.of(BigDecimal.class.getMethod("signum"), Charge.DIRECT).isReceiverChecked()).as("a class of the host can extend BigDecimal").isTrue();
        assertThat(Guards.of(Optional.class.getMethod("of", Object.class), Charge.DIRECT).checkedArguments()).as("only passed on").isEmpty();
        assertThat(Guards.of(Function.class.getMethod("apply", Object.class), Charge.FUNCTION)).isEqualTo(new Guard(Kind.OURS, null, true, java.util.Set.of(), 0, 0));
        assertThat(Guards.of(List.class.getMethod("size"), Charge.DIRECT).kind()).isEqualTo(Kind.OURS);
    }

    @Test
    void whatTheCallerCharges() throws Exception {
        assertCharged(LocalDate.class.getMethod("plusDays", long.class), 1, 128);
        assertCharged(java.time.ZonedDateTime.class.getMethod("plusDays", long.class), 2, 128);
        assertCharged(LocalDate.class.getMethod("getYear"), 1, 0);
        assertCharged(LocalDate.class.getMethod("getMonth"), 1, 0);
        assertCharged(Integer.class.getMethod("valueOf", int.class), 1, 24);
        assertCharged(String.class.getMethod("valueOf", double.class), 2, 128);
        assertCharged(Object.class.getConstructor(), 1, 16);
        assertCharged(BigDecimal.class.getMethod("add", BigDecimal.class), 0, 0);
        assertCharged(java.time.ZonedDateTime.class.getMethod("until", java.time.temporal.Temporal.class, TemporalUnit.class), 0, 0);
    }

    /** With what {@code values.txt} says about it. */
    private static void assertCharged(Executable member, int steps, int bytes) {
        int[] found = {0};
        for (ValuesList.Entry entry : ValuesList.get().entries()) {
            entry.members.forEach((signature, each) -> {
                if (!each.equals(member)) {return;}
                found[0]++;
                Guard guard = Guards.of(member, entry.decisions.get(signature).charge());
                assertThat(guard.steps()).as("steps of " + member).isEqualTo(steps);
                assertThat(guard.bytes()).as("bytes of " + member).isEqualTo(bytes);
            });
        }
        assertThat(found[0]).as("in the list: " + member).isPositive();
    }

    @Test
    void whatNothingChargesForIsRefused() throws Exception {
        Method unknown = Objects.class.getMethod("requireNonNull", Object.class);
        assertThat(Guards.of(unknown, Charge.DIRECT).kind()).isEqualTo(Kind.AS_IT_IS);
        assertThatThrownBy(() -> Guards.of(unknown, Charge.FUNCTION)).isInstanceOf(IllegalStateException.class);
    }
}
