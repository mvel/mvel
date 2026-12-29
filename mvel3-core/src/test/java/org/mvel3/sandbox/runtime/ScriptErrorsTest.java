package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.util.List;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;

class ScriptErrorsTest {

    static final class HostError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        @Override
        public String getMessage() {
            throw new AssertionError("code of the host was called");
        }
    }

    private final Values values = ValuesTest.values(Limits.DEFAULT);

    @Test
    void whatTheScriptMakesHasItsMessageAndNoTrace() {
        for (RuntimeException error : List.of(ScriptErrors.newRuntimeException(values, "a"), ScriptErrors.newIllegalArgumentException(values, "a"), ScriptErrors.newIllegalStateException(values, "a"),
                                              ScriptErrors.newNoSuchElementException(values, "a"), ScriptErrors.newArithmeticException(values, "a"))) {
            assertThat(ScriptErrors.getMessage(values, error)).isEqualTo("a");
            assertThat(error.getStackTrace()).isEmpty();
            assertThat(error.toString()).isEqualTo(error.getClass().getSuperclass().getName() + ": a").startsWith("java.");
        }
        assertThat(ScriptErrors.newNoSuchElementException(values)).isInstanceOf(NoSuchElementException.class).hasMessage(null).hasToString("java.util.NoSuchElementException");
    }

    @Test
    void othersOnlyTellTheirClassIfItIsOneOfJava() {
        assertThat(ScriptErrors.getMessage(values, new IllegalStateException("secret"))).isEqualTo("java.lang.IllegalStateException");
        assertThat(ScriptErrors.getMessage(values, new HostError())).isEqualTo("An error of the application");
    }

    /** As the compiler will turn {@code while (true) try {..} catch (RuntimeException e) {}} and {@code finally {continue;}}. */
    @Test
    void catchingEndlesslyEnds() {
        for (int i = 0; i < 100; i++) {values.meter.enter();}
        MeterTest.assertOver(Limit.MEMORY, () -> {
            while (true) {
                try {
                    Integer.parseInt("x");
                } catch (RuntimeException e) {
                    ScriptErrors.caught(values, e);
                }
            }
        });
        Values own = ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(Long.MAX_VALUE));
        int[]  n   = {0};
        MeterTest.assertOver(Limit.STEPS, () -> {
            while (true) {
                n[0]++;
                try {
                    throw new IllegalStateException();
                } catch (RuntimeException e) {
                    ScriptErrors.caught(own, e);
                }
            }
        });
        assertThat(n[0]).isLessThan(25_000);
    }

    @Test
    void oneOfOursIsCheapAndALimitIsLeftAlone() {
        long before = values.meter.steps();
        ScriptErrors.caught(values, ScriptErrors.newRuntimeException(values));
        assertThat(values.meter.steps() - before).isEqualTo(2);
        LimitReached over = new LimitReached(Limit.TIME);
        ScriptErrors.caught(values, over);
        assertThat(values.meter.steps() - before).isEqualTo(2);
    }

    /** The deeper, the longer its trace. */
    @Test
    void aTraceIsChargedByDepth() {
        long shallow = bytesOfOne(0);
        long deep    = bytesOfOne(100);
        assertThat(shallow).isEqualTo(1500);
        assertThat(deep).isEqualTo(1500 + 25 * 1000);
        assertThat(bytesOfOne(200)).isEqualTo(1500 + 25 * 1024);
    }

    private static long bytesOfOne(int depth) {
        for (long bytes = 1; ; bytes++) {
            Values own = ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(bytes));
            for (int i = 0; i < depth; i++) {own.meter.enter();}
            try {
                ScriptErrors.caught(own, new IllegalStateException());
                return bytes;
            } catch (LimitReached e) {
                // more
            }
        }
    }
}
