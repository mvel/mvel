package org.mvel3.sandbox.runtime;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongBinaryOperator;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import java.util.function.ObjLongConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.stream.BaseStream;

/**
 * What all four kinds of streams do. There are two ways through a stream: one for objects, and one for numbers, which are not boxed. An {@code int} is a {@code long} in here, and so are the bits of a
 * {@code double}. Each operation knows which of them its elements take.
 *
 * <p>A stream is either a source, or an operation on the one before it. Nothing happens until the last operation, which makes a {@link Stage} for each operation and lets the source push its elements through them,
 * until nothing more is wanted. So an endless source ends as well. Each stage charges a step for each element, and a level of depth while the stream runs.
 */
final class Pipe {

    /** What a number takes when it becomes an object, at most. An {@code Integer} takes less. */
    static final int BOX = 24;

    static final int INTEGER = 16;

    /** Pushes all elements, until the answer is that no more are wanted. */
    interface Source {
        void pushTo(Stage first);
    }

    private interface Operation {
        Stage before(Stage next);
    }

    /** One operation while a stream runs. */
    abstract static class Stage {
        final Meter meter;
        /** Null in the last one. */
        final Stage next;

        Stage(Meter meter, Stage next) {
            this.meter = meter;
            this.next  = next;
        }

        /** Whether any element is wanted. Is called once, before all elements. */
        boolean begin() {
            return next == null || next.begin();
        }

        final boolean push(Object element) {
            meter.step();
            return accept(element);
        }

        final boolean push(long number) {
            meter.step();
            return accept(number);
        }

        /**
         * Whether more are wanted. After one no, a later yes means nothing: a filter says yes to what it leaves out. Where the no comes from the stage itself, it has to ignore what comes all the same, as
         * {@code mapMulti} can go on.
         */
        boolean accept(Object element) {
            throw new IllegalStateException("The elements are numbers");
        }

        /** The same for a number. */
        boolean accept(long number) {
            throw new IllegalStateException("The elements are objects");
        }

        /** Is called once at the very end, also after an exception. A script can have caught that, and still hold something of this stream. */
        void close() {}

        /** Is called once, after all elements. */
        void end() {
            if (next != null) {next.end();}
        }
    }

    final Values values;
    final Meter  meter;

    /** Null if this is an operation. */
    private final Source    source;
    private final Pipe      previous;
    private final Operation operation;
    private       boolean   isUsed;

    /** What {@link #close} finds: a stream of the host as the source, or two streams behind each other. */
    private BaseStream<?, ?> host;
    private Pipe             left;
    private Pipe             right;
    private boolean          hasHost;
    private boolean          isClosed;

    private Pipe(Values values, Source source, Pipe previous, Operation operation) {
        this.values    = values;
        this.meter     = values.meter;
        this.source    = source;
        this.previous  = previous;
        this.operation = operation;
        this.hasHost   = previous != null && previous.hasHost;
        meter.step();
        meter.object(24); // with the stream and the functions around it, and the last stage
    }

    Pipe(Values values, Source source) {
        this(values, source, null, null);
    }

    Pipe(Values values, BaseStream<?, ?> host, Source source) {
        this(values, source);
        this.host    = host;
        this.hasHost = true;
    }

    private Pipe with(Operation next) {
        use();
        return new Pipe(values, null, this, next);
    }

    private void use() {
        if (isUsed) {throw new IllegalStateException("stream has already been operated upon or closed");}
        isUsed = true;
    }

    /** Only one of this evaluation can be part of another stream. */
    static Pipe known(Values values, BaseStream<?, ?> stream) {
        if (stream instanceof AnyStream<?, ?> ours && ours.pipe.values == values) {return ours.pipe;}
        throw new SecurityException(stream.getClass().getName() + " is not a stream of this script");
    }

    // Running

    /** Without recursion, as a script can put any number of operations behind each other. */
    <S extends Stage> S run(S last) {
        use();
        return start(last);
    }

    private <S extends Stage> S start(S last) {
        int   levels = 0;
        Stage first  = last;
        try {
            meter.enter();
            levels++;
            Pipe pipe = this;
            for (; pipe.source == null; pipe = pipe.previous) {
                meter.enter();
                levels++;
                meter.step();
                meter.object(8);
                first = pipe.operation.before(first);
            }
            if (first.begin()) {pipe.source.pushTo(first);}
            first.end();
            return last;
        } finally {
            for (Stage stage = first; stage != null; stage = stage.next) {stage.close();}
            for (; levels > 0; levels--) {meter.exit();}
        }
    }

    /** For the inner streams of {@code flatMap}, which Java closes also after an exception, and if somebody has used them already. */
    void runAndClose(Runnable run) {
        Throwable failure = null;
        try {
            run.run();
        } catch (Throwable e) {
            failure = e;
            throw e;
        } finally {
            if (hasHost) {close(failure);}
        }
        if (hasHost) {meter.checkTime();}
    }

    /**
     * Closes the streams of the host in this one, each once. Without recursion, as a script can put any number behind each other. It costs no step: closing has to work after a limit too, and each stream has
     * been paid for when it was made. Only what a failing one throws is charged, when all are closed.
     *
     * @param failure what is thrown already, or null
     */
    private void close(Throwable failure) {
        Throwable        worst  = failure;
        int              failed = 0;
        ArrayDeque<Pipe> todo   = new ArrayDeque<>();
        todo.push(this);
        while (!todo.isEmpty()) {
            for (Pipe pipe = todo.pop(); pipe != null && pipe.hasHost && !pipe.isClosed; pipe = pipe.previous) {
                pipe.isClosed = true;
                if (pipe.left != null) {
                    todo.push(pipe.right);
                    todo.push(pipe.left);
                }
                if (pipe.host == null) {continue;}
                try {
                    pipe.host.close();
                } catch (Throwable e) { // not all languages declare what they throw
                    failed++;
                    worst = worst(worst, e);
                }
            }
        }
        if (failed > 0) {
            try {
                ScriptErrors.hidden(values, failed);
            } catch (LimitReached e) {
                worst = worst(worst, e);
            }
        }
        if (worst != failure) {throw Pipe.<RuntimeException>undeclared(worst);}
    }

    /** A limit goes before other errors, and those before what a script can catch. Otherwise the first one counts. It keeps a few of the others, but one that the script made could collect any number. */
    private static Throwable worst(Throwable first, Throwable next) {
        if (first == null || first == next) {return next;}
        boolean   isNext = rank(next) > rank(first);
        Throwable worst  = isNext ? next : first;
        if (!ScriptErrors.isOfScript(worst) && worst.getSuppressed().length < 3) {worst.addSuppressed(isNext ? first : next);}
        return worst;
    }

    private static int rank(Throwable error) {
        return error instanceof LimitReached ? 2 : error instanceof Error ? 1 : 0;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T undeclared(Throwable error) throws T {
        throw (T) error;
    }

    /** Pushes the elements of other streams into a stage that has begun already, and nothing after the end. */
    static final class Joint extends Stage {
        private final Stage target;
        boolean isMoreWanted = true;

        Joint(Stage target) {
            super(target.meter, null);
            this.target = target;
        }

        @Override
        boolean begin() {
            return isMoreWanted;
        }

        @Override
        boolean accept(Object element) {
            isMoreWanted = isMoreWanted && target.push(element);
            return isMoreWanted;
        }

        @Override
        boolean accept(long number) {
            isMoreWanted = isMoreWanted && target.push(number);
            return isMoreWanted;
        }
    }

    /** Both are used from now on, as in Java. */
    static Pipe concat(Values values, BaseStream<?, ?> left, BaseStream<?, ?> right) {
        Pipe first  = known(values, Objects.requireNonNull(left));
        Pipe second = known(values, Objects.requireNonNull(right));
        first.use();
        second.use();
        Pipe both = new Pipe(values, stage -> {
            Joint joint = new Joint(stage);
            first.start(joint);
            if (joint.isMoreWanted) {second.start(joint);}
        });
        both.left    = first;
        both.right   = second;
        both.hasHost = first.hasHost || second.hasHost;
        return both;
    }

    // Operations. The functions are checked by the caller. Where there are two of the same, one is for objects and one for numbers.

    /** Changes nothing, but is a new stream as in Java. */
    Pipe same() {
        return with(next -> next);
    }

    Pipe filter(Predicate<Object> filter) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(Object element) {
                return !filter.test(element) || next.push(element);
            }
        });
    }

    Pipe filter(LongPredicate filter) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(long number) {
                return !filter.test(number) || next.push(number);
            }
        });
    }

    Pipe map(Function<Object, Object> function) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(Object element) {
                return next.push(function.apply(element));
            }
        });
    }

    Pipe map(LongUnaryOperator function) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(long number) {
                return next.push(function.applyAsLong(number));
            }
        });
    }

    Pipe toNumbers(ToLongFunction<Object> function) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(Object element) {
                return next.push(function.applyAsLong(element));
            }
        });
    }

    Pipe toObjects(LongFunction<?> function) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(long number) {
                Object element = function.apply(number);
                return next.push(element);
            }
        });
    }

    Pipe boxed(LongFunction<Object> box, int bytes) {
        return toObjects(number -> {
            meter.memory(bytes);
            return box.apply(number);
        });
    }

    Pipe peek(Consumer<Object> action) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(Object element) {
                action.accept(element);
                return next.push(element);
            }
        });
    }

    Pipe peek(LongConsumer action) {
        return with(next -> new Stage(meter, next) {
            @Override
            boolean accept(long number) {
                action.accept(number);
                return next.push(number);
            }
        });
    }

    /**
     * One of the functions is null.
     *
     * @param type what the function has to give. A script that gets round the types could otherwise give the bits of a {@code double} as a {@code long}
     */
    Pipe flatMap(Function<Object, ?> ofObject, LongFunction<?> ofNumber, Class<? extends BaseStream<?, ?>> type) {
        return with(next -> new Stage(meter, next) {
            private final Joint joint = new Joint(next);

            @Override
            boolean begin() {
                joint.isMoreWanted = super.begin();
                return joint.isMoreWanted;
            }

            @Override
            boolean accept(Object element) {
                return pushAll(ofObject.apply(element));
            }

            @Override
            boolean accept(long number) {
                return pushAll(ofNumber.apply(number));
            }

            private boolean pushAll(Object stream) {
                if (stream == null) {return joint.isMoreWanted;}
                Pipe inner = known(values, type.cast(stream));
                inner.runAndClose(() -> {
                    if (joint.isMoreWanted) {
                        inner.run(joint);
                    } else {
                        inner.use();
                    }
                });
                return joint.isMoreWanted;
            }
        });
    }

    /**
     * What the function of {@code mapMulti} gives its results to. A script can keep it, so it only works while the stream runs. Nor can what is further on give it something: then the same stages would be on the
     * stack many times, for which nobody has taken levels.
     */
    static final class Results {
        private final Stage next;
        private boolean isMoreWanted;
        private boolean hasEnded;
        private boolean isPushing;

        private Results(Stage next) {
            this.next = next;
        }

        private void enter() {
            if (hasEnded) {throw new IllegalStateException("The stream has ended");}
            if (isPushing) {throw new IllegalStateException("The stream is still busy with the result before");}
            next.meter.enter();
            isPushing = true;
        }

        private void exit() {
            isPushing = false;
            next.meter.exit();
        }

        void push(Object element) {
            enter();
            try {
                isMoreWanted &= next.push(element);
            } finally {
                exit();
            }
        }

        void push(long number) {
            enter();
            try {
                isMoreWanted &= next.push(number);
            } finally {
                exit();
            }
        }
    }

    /** One of the functions is null. */
    Pipe mapMulti(BiConsumer<Object, Results> ofObject, ObjLongConsumer<Results> ofNumber) {
        return with(next -> new Stage(meter, next) {
            private final Results results = new Results(next);

            @Override
            boolean begin() {
                results.isMoreWanted = super.begin();
                return results.isMoreWanted;
            }

            @Override
            boolean accept(Object element) {
                meter.memory(16);
                ofObject.accept(element, results);
                return results.isMoreWanted;
            }

            @Override
            boolean accept(long number) {
                meter.memory(16);
                ofNumber.accept(results, number);
                return results.isMoreWanted;
            }

            @Override
            void end() {
                results.hasEnded = true;
                super.end();
            }

            @Override
            void close() {
                results.hasEnded = true;
            }
        });
    }

    /** @param box null for a stream of objects */
    Pipe distinct(LongFunction<Object> box) {
        return with(next -> new Stage(meter, next) {
            private final Set<Object> seen = new ScriptHashSet<>(values);

            @Override
            boolean accept(Object element) {
                return !seen.add(element) || next.push(element);
            }

            @Override
            boolean accept(long number) {
                meter.memory(BOX);
                return !seen.add(box.apply(number)) || next.push(number);
            }
        });
    }

    /** Takes all elements before it begins the next one, and nothing after that. */
    private abstract static class Sorting extends Stage {
        Sorting(Meter meter, Stage next) {
            super(meter, next);
        }

        @Override
        final boolean begin() {
            return true;
        }

        @Override
        final void end() {
            sort();
            if (next.begin()) {pushAll();}
            next.end();
        }

        abstract void sort();

        abstract void pushAll();
    }

    /** @param order null for the natural one */
    Pipe sorted(Comparator<?> order) {
        return with(next -> new Sorting(meter, next) {
            private final ScriptArrayList<Object> all = new ScriptArrayList<>(values);
            private Object[] elements;

            @Override
            boolean accept(Object element) {
                return all.add(element);
            }

            @Override
            void sort() {
                elements = all.elements();
                ScriptList.sort(values, elements, order);
            }

            @Override
            void pushAll() {
                for (Object element : elements) {
                    if (!next.push(element)) {return;}
                }
            }
        });
    }

    /** @param isDouble whether the numbers are the bits of a {@code double} */
    Pipe sortedNumbers(boolean isDouble) {
        return with(next -> new Sorting(meter, next) {
            private final Numbers all = new Numbers(meter);

            @Override
            boolean accept(long number) {
                all.add(number);
                return true;
            }

            @Override
            void sort() {
                all.sort(isDouble);
            }

            @Override
            void pushAll() {
                for (int i = 0; i < all.size; i++) {
                    if (!next.push(all.data[i])) {return;}
                }
            }
        });
    }

    Pipe limit(long most) {
        if (most < 0) {throw new IllegalArgumentException(Long.toString(most));}
        return with(next -> new Stage(meter, next) {
            private long left = most;

            @Override
            boolean begin() {
                return super.begin() && left > 0;
            }

            @Override
            boolean accept(Object element) {
                return left > 0 && left-- > 0 && next.push(element) && left > 0;
            }

            @Override
            boolean accept(long number) {
                return left > 0 && left-- > 0 && next.push(number) && left > 0;
            }
        });
    }

    Pipe skip(long count) {
        if (count < 0) {throw new IllegalArgumentException(Long.toString(count));}
        return with(next -> new Stage(meter, next) {
            private long left = count;

            @Override
            boolean accept(Object element) {
                return left > 0 ? left-- > 0 : next.push(element);
            }

            @Override
            boolean accept(long number) {
                return left > 0 ? left-- > 0 : next.push(number);
            }
        });
    }

    /** One of the functions is null. */
    Pipe takeWhile(Predicate<Object> ofObject, LongPredicate ofNumber) {
        return with(next -> new Stage(meter, next) {
            private boolean hasEnded;

            @Override
            boolean accept(Object element) {
                hasEnded = hasEnded || !ofObject.test(element);
                return !hasEnded && next.push(element);
            }

            @Override
            boolean accept(long number) {
                hasEnded = hasEnded || !ofNumber.test(number);
                return !hasEnded && next.push(number);
            }
        });
    }

    /** One of the functions is null. */
    Pipe dropWhile(Predicate<Object> ofObject, LongPredicate ofNumber) {
        return with(next -> new Stage(meter, next) {
            private boolean hasStarted;

            @Override
            boolean accept(Object element) {
                hasStarted = hasStarted || !ofObject.test(element);
                return !hasStarted || next.push(element);
            }

            @Override
            boolean accept(long number) {
                hasStarted = hasStarted || !ofNumber.test(number);
                return !hasStarted || next.push(number);
            }
        });
    }

    // Last operations

    /** Holds what comes out. */
    static class Last extends Stage {
        Object  object;
        long    number;
        boolean isFound;

        private Last(Meter meter) {
            super(meter, null);
        }

        /** Null if there was no element. An {@code Optional} of Java refuses null as an element, and so does this. */
        Object objectIfAny() {
            return isFound ? Objects.requireNonNull(object) : null;
        }
    }

    void forEach(Consumer<Object> action) {
        run(new Last(meter) {
            @Override
            boolean accept(Object element) {
                action.accept(element);
                return true;
            }
        });
    }

    void forEach(LongConsumer action) {
        run(new Last(meter) {
            @Override
            boolean accept(long number) {
                action.accept(number);
                return true;
            }
        });
    }

    long count() {
        return run(new Last(meter) {
            @Override
            boolean accept(Object element) {
                number++;
                return true;
            }

            @Override
            boolean accept(long element) {
                number++;
                return true;
            }
        }).number;
    }

    /** @param hasFirst whether there is something to begin with. Otherwise the first element is that */
    Last reduce(boolean hasFirst, Object first, BinaryOperator<Object> function) {
        Last last = new Last(meter) {
            @Override
            boolean accept(Object element) {
                object  = isFound ? function.apply(object, element) : element;
                isFound = true;
                return true;
            }
        };
        last.object  = first;
        last.isFound = hasFirst;
        return run(last);
    }

    /** The same for numbers. */
    Last reduce(boolean hasFirst, long first, LongBinaryOperator function) {
        Last last = new Last(meter) {
            @Override
            boolean accept(long element) {
                number  = isFound ? function.applyAsLong(number, element) : element;
                isFound = true;
                return true;
            }
        };
        last.number  = first;
        last.isFound = hasFirst;
        return run(last);
    }

    Last first() {
        return run(new Last(meter) {
            @Override
            boolean accept(Object element) {
                if (!isFound) {object = element;}
                isFound = true;
                return false;
            }

            @Override
            boolean accept(long element) {
                if (!isFound) {number = element;}
                isFound = true;
                return false;
            }
        });
    }

    /** Whether the filter gives this answer for any element. Asks no further then. One of the filters is null. */
    boolean isAny(Predicate<Object> ofObject, LongPredicate ofNumber, boolean answer) {
        return run(new Last(meter) {
            @Override
            boolean accept(Object element) {
                isFound = isFound || ofObject.test(element) == answer;
                return !isFound;
            }

            @Override
            boolean accept(long number) {
                isFound = isFound || ofNumber.test(number) == answer;
                return !isFound;
            }
        }).isFound;
    }

    /** One of the functions is null. */
    Object collect(Supplier<?> start, BiConsumer<Object, Object> addObject, ObjLongConsumer<Object> addNumber) {
        return run(new Last(meter) {
            @Override
            boolean begin() {
                object = start.get();
                return true;
            }

            @Override
            boolean accept(Object element) {
                addObject.accept(object, element);
                return true;
            }

            @Override
            boolean accept(long number) {
                addNumber.accept(object, number);
                return true;
            }
        }).object;
    }

    /** A new array with all elements. */
    Object[] toArray() {
        ScriptArrayList<Object> all = new ScriptArrayList<>(values);
        forEach((Object element) -> all.add(element));
        return all.elements();
    }

    Numbers numbers() {
        Numbers all = new Numbers(meter);
        forEach((long number) -> all.add(number));
        return all;
    }

    /** For bits of a {@code double}. Adds as the streams of Java do, which is more exact than {@code +}. */
    DoubleSummaryStatistics statistics() {
        DoubleSummaryStatistics all = new DoubleSummaryStatistics();
        forEach((long bits) -> all.accept(Double.longBitsToDouble(bits)));
        return all;
    }
}
