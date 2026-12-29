package org.mvel3.sandbox;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.runtime.Guards;
import org.mvel3.sandbox.runtime.Guards.Guard;
import org.mvel3.sandbox.runtime.Guards.Kind;

import java.lang.reflect.Constructor;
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
import java.util.stream.BaseStream;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each member that a script may use is charged by something. */
class GuardsTest {

    /** Not yet done. This list gets shorter with each step of the plan. */
    private static boolean isStillMissing(Member member) {
        Class<?> type = member.getDeclaringClass();
        return MISSING.contains(type.getSimpleName()) && !member.getName().equals("asList")
               || List.of("equals", "hashCode", "toString", "compareTo", "valueOf", "parse", "getMessage").contains(member.getName())
               || type.getPackage() == Function.class.getPackage() || RuntimeException.class.isAssignableFrom(type)
               || BaseStream.class.isAssignableFrom(type) || BaseStream.class.isAssignableFrom(typeOf(member)) || type == Collectors.class;
    }

    private static final List<String> MISSING = List.of("Arrays", "String", "CharSequence", "Number", "Boolean", "Byte", "Short", "Integer", "Long", "Float", "Double", "Math", "BigInteger", "BigDecimal", "Objects", "Optional", "OptionalInt",
                                                        "OptionalLong", "OptionalDouble", "UUID", "Duration", "ZoneId", "ZoneOffset", "TemporalAdjusters");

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
                boolean isDirect = entry.decisions.get(each.getKey()).charge() == Charge.DIRECT;
                try {
                    Guard guard = Guards.of(member, isDirect);
                    if (guard.kind() == Kind.REPLACED) {
                        found++;
                        if (isDirect) {wrong.add(name + " is 'direct', but is replaced");}
                        Class<?> result = guard.replacement().getReturnType();
                        // the collections are classes of ours, which only have the interface in common with those of the JDK
                        if (!typeOf(member).isAssignableFrom(result) && !(member instanceof Constructor && result.isAssignableFrom(typeOf(member)))) {wrong.add(name + " gives " + result);}
                    }
                } catch (IllegalStateException e) {
                    if (!isStillMissing(member)) {missing.add(name);}
                }
            }
        }
        assertThat(missing).isEmpty();
        assertThat(wrong).isEmpty();
        assertThat(found).isGreaterThan(90);
    }

    @Test
    void whatIsCheckedBeforeADirectCall() throws Exception {
        assertThat(Guards.of(LocalDate.class.getMethod("plus", long.class, TemporalUnit.class), true).checkedArguments()).containsExactly(1);
        assertThat(Guards.of(LocalDate.class.getMethod("plusDays", long.class), true).checkedArguments()).isEmpty();
        assertThat(Guards.of(LocalDate.class.getMethod("getYear"), true).isReceiverChecked()).isFalse();
        assertThat(Guards.of(BigDecimal.class.getMethod("signum"), true).isReceiverChecked()).as("a class of the host can extend BigDecimal").isTrue();
        assertThat(Guards.of(Optional.class.getMethod("of", Object.class), true).checkedArguments()).as("only passed on").isEmpty();
        assertThat(Guards.of(Function.class.getMethod("apply", Object.class), false)).isEqualTo(new Guard(Kind.OURS, null, true, java.util.Set.of()));
        assertThat(Guards.of(List.class.getMethod("size"), true).kind()).isEqualTo(Kind.OURS);
    }

    @Test
    void whatNothingChargesForIsRefused() throws Exception {
        Method unknown = Objects.class.getMethod("requireNonNull", Object.class);
        assertThat(Guards.of(unknown, true).kind()).isEqualTo(Kind.AS_IT_IS);
        assertThatThrownBy(() -> Guards.of(unknown, false)).isInstanceOf(IllegalStateException.class);
    }
}
