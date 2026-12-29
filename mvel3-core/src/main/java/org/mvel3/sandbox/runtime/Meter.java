package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.util.function.LongSupplier;

/**
 * Counts what one evaluation uses, and throws {@link LimitReached} when that is too much; from then on each call throws. Everything is charged before it is done.
 *
 * <p>A meter belongs to the thread that opened it, until it is closed. Any other use is an {@link IllegalStateException}.
 *
 * <p>If an evaluation starts another one, the inner meter begins with what the outer one has left, and what it uses is charged to the outer one as well.
 */
public final class Meter implements AutoCloseable {

    /** So many steps can pass before the clock is read and the outer meter is told. */
    private static final int BLOCK = 1024;

    private static final int OBJECT = 16;
    private static final int SLOT   = 8;

    /** Of this evaluation, for numbers and texts. */
    final Limits limits;

    private final LongSupplier clock;
    private final Meter        outer;
    private final long         maxSteps;
    private final int          maxDepth;
    private final long         start;
    private final long         maxNanos;

    /** Null when closed. */
    private Thread owner;
    private Limit  over;
    /** What is left of the current block. */
    private long   left;
    /** The steps of all blocks, the current one included. */
    private long   given;
    /** The steps that the outer meter knows of. */
    private long   told;
    private long   memoryLeft;
    private int    depth;
    private int    deepest;
    private long   usedWhenOver;
    /** In the outermost meter: who changed a map or set of the host last, and how often that was another one than before. */
    private Meter  lastTurn;
    private int    turns;

    private Meter(Limits limits, Meter outer, LongSupplier clock) {
        this.limits = limits;
        this.clock = clock;
        this.outer = outer;
        this.owner = Thread.currentThread();
        this.start = clock.getAsLong();
        long steps  = limits.steps();
        long memory = limits.allocatedBytes();
        int  depth  = limits.depth();
        long nanos  = nanos(limits);
        if (outer != null) {
            outer.check();
            steps  = Math.min(steps, outer.maxSteps - outer.steps());
            memory = Math.min(memory, outer.memoryLeft);
            depth  = Math.min(depth, outer.maxDepth - outer.depth);
            nanos  = Math.min(nanos, outer.maxNanos - (start - outer.start));
        }
        this.maxSteps   = steps;
        this.memoryLeft = memory;
        this.maxDepth   = depth;
        this.maxNanos   = nanos;
        this.left       = Math.min(BLOCK, maxSteps);
        this.given      = left;
    }

    public static Meter open(Limits limits) {
        return open(limits, null);
    }

    /** @param outer the meter of the evaluation that starts this one, or null */
    public static Meter open(Limits limits, Meter outer) {
        return new Meter(limits, outer, System::nanoTime);
    }

    static Meter open(Limits limits, Meter outer, LongSupplier clock) {
        return new Meter(limits, outer, clock);
    }

    private static long nanos(Limits limits) {
        try {
            return limits.time().toNanos();
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    public void step() {
        if (Thread.currentThread() != owner) {throw foreign();}
        if (--left < 0) {nextBlock();}
    }

    public void steps(long n) {
        if (Thread.currentThread() != owner) {throw foreign();}
        if (n < 0) {throw over(Limit.STEPS);}
        left -= n;
        if (left < 0) {nextBlock();}
    }

    /** For elements that are only moved, and for characters. */
    void bulk(long n) {
        steps(n >> 6);
    }

    /** Called when more was taken than the block had: {@code left} is below zero. */
    private void nextBlock() {
        if (over != null || maxSteps - given + left < 0) {throw over(over == null ? Limit.STEPS : over);}
        long used = steps();
        left  = Math.min(BLOCK, maxSteps - used);
        given = used + left;
        checkTime();
        if (outer != null) {tellOuter();}
    }

    private void tellOuter() {
        long used = steps();
        long n    = used - told;
        told = used;
        try {
            outer.steps(n);
        } catch (LimitReached e) {
            throw over(e.limit());
        }
    }

    /** For work of which nobody knows how long it takes, such as a call of a class of the host. */
    void checkTime() {
        check();
        if (clock.getAsLong() - start > maxNanos) {throw over(Limit.TIME);}
    }

    /** An object with so many fields, or an array with so many slots. */
    void object(long slots) {
        memory(slots < 0 || slots > (Long.MAX_VALUE >> 4) ? Long.MAX_VALUE : OBJECT + SLOT * slots);
    }

    long memoryLeft() {
        return memoryLeft;
    }

    void memory(long bytes) {
        check();
        if (bytes < 0 || bytes > memoryLeft) {throw over(Limit.MEMORY);}
        if (outer != null) {
            try {
                outer.memory(bytes);
            } catch (LimitReached e) {
                throw over(e.limit());
            }
        }
        memoryLeft -= bytes;
    }

    /** One level deeper, for the outer meter as well, as they share a stack. Each call that returns needs an {@link #exit()} in a {@code finally}. */
    public void enter() {
        check();
        if (depth >= maxDepth) {throw over(Limit.DEPTH);}
        if (outer != null) {
            try {
                outer.enter();
            } catch (LimitReached e) {
                throw over(e.limit());
            }
        }
        depth++;
        if (depth > deepest) {deepest = depth;}
    }

    public void exit() {
        depth--;
        if (outer != null) {outer.exit();}
    }

    /** How deep it is, with the evaluations around this one. */
    int depth() {
        return outermost().depth;
    }

    /** The greatest depth since this was last called, or since the start: an exception that was thrown in between cannot come from deeper. */
    int takeDeepest() {
        Meter outermost = outermost();
        int   result    = outermost.deepest;
        outermost.deepest = outermost.depth;
        return result;
    }

    /** Throws if a limit was reached before, or if this is not the evaluation of this meter. */
    public void check() {
        if (Thread.currentThread() != owner) {throw foreign();}
        if (over != null) {throw over(over);}
    }

    LimitReached over(Limit limit) {
        if (over == null) {usedWhenOver = limit == Limit.STEPS ? maxSteps : given - left;}
        over = limit;
        left = -1;
        return new LimitReached(limit);
    }

    private IllegalStateException foreign() {
        return new IllegalStateException(owner == null ? "This belongs to an evaluation that has ended" : "This belongs to an evaluation on another thread");
    }

    /** The steps used. If their limit was reached, it is that. */
    public long steps() {
        return over == null ? given - left : usedWhenOver;
    }

    /** To be called at each change of a map or set of the host. */
    void takeTurn() {
        Meter outermost = outermost();
        if (outermost.lastTurn != this) {
            outermost.lastTurn = this;
            outermost.turns++;
        }
    }

    /** Another number than before means that another evaluation, inside or outside of this one, has changed a map or set in between. */
    int turns() {
        return outermost().turns;
    }

    private Meter outermost() {
        Meter meter = this;
        while (meter.outer != null) {meter = meter.outer;}
        return meter;
    }

    /** The limit that was reached, or null. A script cannot hide it. */
    public Limit over() {
        return over;
    }

    /** Never throws a {@link LimitReached}: if the outer meter is over by now, its next call says so. */
    @Override
    public void close() {
        if (owner == null) {return;}
        if (Thread.currentThread() != owner) {throw foreign();}
        if (outer != null && outer.over == null) {outer.left -= Math.max(0, steps() - told);}
        owner = null;
    }
}
