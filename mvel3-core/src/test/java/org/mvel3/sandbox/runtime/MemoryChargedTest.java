package org.mvel3.sandbox.runtime;

import com.sun.management.ThreadMXBean;
import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;

import java.lang.management.ManagementFactory;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** What Java allocates for calls that take the most, against what is charged for them. */
class MemoryChargedTest {

    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static final BigDecimal LONG  = new BigDecimal("7".repeat(1_000));
    private static final BigDecimal SHORT = new BigDecimal("77777777777777777777.77");

    private static Object kept;

    private final List<String> problems = new ArrayList<>();

    private void check(String what, Function<Values, Object> code) {
        long least   = Long.MAX_VALUE;
        long charged = 0;
        for (int i = 0; i < 50; i++) {
            Values values = ValuesTest.values(Limits.DEFAULT);
            long   left   = values.meter.memoryLeft();
            long   before = THREADS.getCurrentThreadAllocatedBytes();
            kept    = code.apply(values);
            least   = Math.min(least, THREADS.getCurrentThreadAllocatedBytes() - before);
            charged = left - values.meter.memoryLeft();
        }
        if (least >= charged + 100) {problems.add(what + ": " + least + " bytes, charged " + charged);}
    }

    @Test
    void numbers() {
        for (int precision : new int[] {1, 7, 34, 100, 500, 1_000}) {
            MathContext context = new MathContext(precision, RoundingMode.UP);
            for (BigDecimal left : examples()) {
                for (BigDecimal right : examples()) {
                    String what = left.precision() + "E" + left.scale() + " " + right.precision() + "E" + right.scale() + " to " + precision;
                    check("add " + what, v -> ScriptNumbers.add(v, left, right, context));
                    check("subtract " + what, v -> ScriptNumbers.subtract(v, left, right, context));
                }
                check("sqrt " + left.precision() + "E" + left.scale() + " to " + precision, v -> ScriptNumbers.sqrt(v, left, context));
            }
        }
        for (BigDecimal number : examples()) {check("strip " + number.precision() + "E" + number.scale(), v -> ScriptNumbers.stripTrailingZeros(v, number));}
        check("sqrt", v -> ScriptNumbers.sqrt(v, LONG.unscaledValue()));
        for (double number : new double[] {0.1, 1, 1e291, 1.7976931348623157E308, 4.9E-324, 1.75e-152, 2.2250738585072014E-308}) {
            check("new " + number, v -> ScriptNumbers.newBigDecimal(v, number));
            check("valueOf " + number, v -> ScriptNumbers.bigDecimalValueOf(v, number));
            check("hex " + number, v -> ScriptTexts.doubleToHexString(v, number));
            check("hex " + number, v -> ScriptTexts.floatToHexString(v, (float) number));
        }
        assertThat(problems).isEmpty();
    }

    private static BigDecimal[] examples() {
        return new BigDecimal[] {LONG, SHORT, BigDecimal.TEN, new BigDecimal("0.07"), new BigDecimal("7E+9000"), new BigDecimal("3E-9000"), LONG.movePointLeft(1_024), new BigDecimal("1" + "0".repeat(900))};
    }

    @Test
    void texts() {
        for (String text : new String[] {"a", "a,b", "a".repeat(10_000), ",".repeat(1_000)}) {
            check("split", v -> ScriptTexts.split(v, text, ","));
            check("split", v -> ScriptTexts.split(v, text, "a".repeat(100)));
        }
        for (String letter : new String[] {"\u0130", "\u00df", "\u00ff", "\u03a3", "a"}) {
            String text = letter.repeat(10_000);
            check("upper " + letter, v -> ScriptTexts.toUpperCase(v, text));
            check("lower " + letter, v -> ScriptTexts.toLowerCase(v, text));
        }
        assertThat(problems).isEmpty();
    }

    /** Small numbers with the precision of MVEL's own operators are what scripts use most. */
    @Test
    void ordinaryNumbersAreCheap() {
        Values values = ValuesTest.values(Limits.DEFAULT);
        long   left   = values.meter.memoryLeft();
        ScriptNumbers.add(values, new BigDecimal("12.50"), new BigDecimal("0.07"), MathContext.DECIMAL128);
        assertThat(left - values.meter.memoryLeft()).isLessThan(1_000);
    }

    /** What costs steps that a look at the size does not explain. */
    @Test
    void steps() {
        assertThat(ValuesTest.steps(v -> ScriptTexts.doubleToHexString(v, 1.5))).isGreaterThanOrEqualTo(6);
        assertThat(ValuesTest.steps(v -> ScriptTexts.floatToHexString(v, 1.5f))).isGreaterThanOrEqualTo(6);
        assertThat(ValuesTest.steps(v -> ScriptNumbers.divide(v, SHORT, BigDecimal.TEN, MathContext.DECIMAL128))).isGreaterThanOrEqualTo(3);
        assertThat(ValuesTest.steps(v -> ScriptTexts.lastIndexOf(v, "a".repeat(6_400), "b".repeat(6_400)))).as("reads both").isGreaterThanOrEqualTo(200);
    }
}
