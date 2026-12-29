package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.Limits;

import java.math.BigDecimal;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** What the tests share that run the same random calls on a collection of ours and on that of the JDK. */
abstract class LikeJava {

    static final int SEEDS = Integer.getInteger("mvel3.sandbox.seeds", 300);

    static final Limits MANY = Limits.DEFAULT.withSteps(Long.MAX_VALUE).withAllocatedBytes(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(5));

    static final Object[] POOL = {null, 0, 1, 2, 1L, "Aa", "BB", "a", Double.NaN, 0.0, -0.0, new BigDecimal("1.0"), BigDecimal.ONE, 'a'};

    final Values values = ValuesTest.values(MANY);

    boolean isFixed;
    /** A key that a map of the host cannot have is not found, where Java throws. */
    boolean isOfHost;

    static Object[] some(Random random, int most) {
        return random.ints(random.nextInt(most + 1), 0, POOL.length).mapToObj(i -> POOL[i]).toArray();
    }

    private static final java.util.regex.Pattern READS = java.util.regex.Pattern.compile("(get|contains|indexOf|lastIndexOf|equals|isEmpty|forEach|tree|null)(?! and remove).*");

    /** The content is compared afterwards, so what a fixed list of the JDK accepts must have changed nothing. */
    String check(String call, Object ours, Object java) {
        boolean isRefused = isFixed && ours == UnsupportedOperationException.class && !READS.matcher(call).matches();
        boolean isNotFound = isOfHost && (java == ClassCastException.class || java == NullPointerException.class) && !(ours instanceof Class);
        if (!isRefused && !isNotFound) {assertThat(kind(ours)).as(call).isEqualTo(kind(java));}
        return call;
    }

    static Object kind(Object outcome) {
        return outcome instanceof Class<?> c && IndexOutOfBoundsException.class.isAssignableFrom(c) ? IndexOutOfBoundsException.class : outcome;
    }
}
