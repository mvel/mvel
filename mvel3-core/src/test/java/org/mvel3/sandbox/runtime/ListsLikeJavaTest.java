package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the same random calls on our lists and on those of the JDK. Result, kind of exception, content, hash and text have to be equal after each call.
 *
 * <p>Differences that are wanted, and so not tried here:
 * <ul>
 *     <li>A change from inside {@code removeIf}, {@code forEach} or a comparator is refused at once, not noticed afterwards.</li>
 *     <li>If an operator of {@code replaceAll} throws, nothing is replaced. The JDK keeps what was done so far.</li>
 *     <li>A list that cannot be changed refuses each attempt. Some of the JDK's accept {@code clear()} if they are empty, or {@code remove(x)} if there is no x, or name another mistake first.</li>
 *     <li>{@code addAll} of nothing is no change. For an {@code ArrayList} it is one, and ends loops and parts that are in use.</li>
 *     <li>{@code nCopies(1_000_000_000, x)} needs memory for that many.</li>
 * </ul>
 */
class ListsLikeJavaTest {

    private static final Limits MANY = Limits.DEFAULT.withSteps(Long.MAX_VALUE).withAllocatedBytes(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(5));

    private static final Object[] POOL = {null, 0, 1, 2, 1L, "Aa", "BB", "a", Double.NaN, 0.0, -0.0, new BigDecimal("1.0"), BigDecimal.ONE, 'a'};

    private final Values values = ValuesTest.values(MANY);

    private boolean isFixed;

    /** One list, twice. */
    private record Pair(List<Object> ours, List<Object> java) {}

    private Pair arrayList(Object... elements) {
        return new Pair(new ScriptArrayList<>(values, elements.clone(), elements.length), new ArrayList<>(Arrays.asList(elements)));
    }

    @Test
    void arrayListsBehaveAsInJava() {
        int seeds = Integer.getInteger("mvel3.sandbox.seeds", 300);
        for (int seed = 0; seed < seeds; seed++) {compare(new Random(seed), arrayList(), 150);}
    }

    @Test
    void asListBehavesAsInJava() {
        isFixed = true;
        for (int seed = 0; seed < 200; seed++) {
            Random   random = new Random(seed);
            Object[] ours   = some(random, 6);
            Object[] java   = ours.clone();
            compare(random, new Pair(new ArrayView<>(values, ours), Arrays.asList(java)), 40);
            assertThat(ours).isEqualTo(java);
        }
    }

    @Test
    void fixedListsBehaveAsInJava() {
        isFixed = true;
        for (int seed = 0; seed < 200; seed++) {
            Random   random   = new Random(seed);
            Object[] elements = some(random, 6);
            compare(random, new Pair(new FixedList<>(values, elements.clone(), false), Collections.unmodifiableList(Arrays.asList(elements))), 40);
            Object[] noNulls = Arrays.stream(elements).filter(e -> e != null).toArray();
            compare(random, new Pair(new FixedList<>(values, noNulls.clone(), true), List.of(noNulls)), 40);
        }
    }

    private static Object[] some(Random random, int most) {
        return random.ints(random.nextInt(most + 1), 0, POOL.length).mapToObj(i -> POOL[i]).toArray();
    }

    private void compare(Random random, Pair list, int calls) {
        List<Pair> all = new ArrayList<>(List.of(list)); // the list, and parts of it
        for (int i = 0; i < calls; i++) {
            Pair   pair = all.get(random.nextInt(all.size()));
            String call = call(random, pair, all);
            for (Pair p : all) {
                assertThat(content(p.ours)).as(call).isEqualTo(content(p.java));
            }
            all.removeIf(p -> content(p.java) == ConcurrentModificationException.class);
        }
    }

    /** Elements, hash, text and size, or the kind of exception. */
    private static Object content(List<Object> list) {
        return ValuesTest.outcome(() -> {
            List<Object> elements = new ArrayList<>(Arrays.asList(list.toArray()));
            assertThat(list.size()).isEqualTo(elements.size());
            return Arrays.asList(elements, list.hashCode(), list.toString());
        });
    }

    private String call(Random random, Pair pair, List<Pair> all) {
        Object   element  = POOL[random.nextInt(POOL.length)];
        int      size     = pair.java.size();
        int      index    = random.nextInt(size + 3) - 1;
        int      to       = random.nextInt(size + 3) - 1;
        Pair     argument = random.nextInt(10) == 0 ? pair : arrayList(some(random, 4));
        Pair     notEmpty = argument.java.isEmpty() ? arrayList(element) : argument;
        boolean  isSame   = random.nextBoolean();
        Comparator<Object> byText = Comparator.comparing(String::valueOf);
        switch (random.nextInt(27)) {
            case 0, 1, 2, 3, 4: return same("add " + element, pair, l -> l.add(element));
            case 5: return same("add " + index + " " + element, pair, run(l -> l.add(index, element)));
            case 6: return both("addAll", pair, notEmpty, (l, c) -> l.addAll(c));
            case 7: return both("addAll " + index, pair, notEmpty, (l, c) -> l.addAll(index, c));
            case 8: return same("remove " + index, pair, l -> l.remove(index));
            case 9: return same("remove object " + element, pair, l -> l.remove(element));
            case 10: return same("set " + index, pair, l -> l.set(index, element));
            case 11: return same("get " + index, pair, l -> l.get(index));
            case 12: return same("indexOf " + element, pair, l -> l.indexOf(element));
            case 13: return same("lastIndexOf " + element, pair, l -> l.lastIndexOf(element));
            case 14: return same("contains " + element, pair, l -> l.contains(element));
            case 15: return both("containsAll", pair, argument, (l, c) -> l.containsAll(c));
            case 16: return both("removeAll", pair, argument, (l, c) -> l.removeAll(c));
            case 17: return both("retainAll", pair, argument, (l, c) -> l.retainAll(c));
            case 18: return same("removeIf " + element, pair, l -> l.removeIf(e -> e != null && (e.equals(element) || e instanceof Integer)));
            case 19: return same("replaceAll", pair, run(l -> l.replaceAll(e -> isSame ? e : element)));
            case 20: return same("sort", pair, run(l -> l.sort(byText)));
            case 21: return same("containsAll of itself", pair, l -> l.containsAll(l));
            case 22: return same("loop", pair, l -> loop(l, element));
            case 23: return same("isEmpty", pair, List::isEmpty);
            case 24: return same("forEach", pair, l -> {
                List<Object> seen = new ArrayList<>();
                l.forEach(seen::add);
                return seen;
            });
            case 25: return random.nextInt(4) == 0 ? same("clear", pair, run(List::clear)) : both("equals", pair, argument, List::equals);
            default:
                Object ours = ValuesTest.outcome(() -> pair.ours.subList(index, to));
                Object java = ValuesTest.outcome(() -> pair.java.subList(index, to));
                assertThat(ours instanceof List).as("subList " + index + " " + to).isEqualTo(java instanceof List);
                if (java instanceof List && all.size() < 5) {all.add(new Pair(cast(ours), cast(java)));}
                if (!(java instanceof List)) {assertThat(kind(ours)).isEqualTo(kind(java));}
                return "subList " + index + " " + to;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> cast(Object list) {
        return (List<Object>) list;
    }

    /** Removes each element that is equal to the given one. */
    private static Object loop(List<Object> list, Object element) {
        List<Object> seen = new ArrayList<>();
        for (Iterator<Object> i = list.iterator(); i.hasNext(); ) {
            Object next = i.next();
            seen.add(next);
            if (next != null && next.equals(element)) {
                i.remove();
                seen.add(ValuesTest.outcome(() -> {
                    i.remove();
                    return null;
                }));
            }
        }
        return seen;
    }

    private static Function<List<Object>, Object> run(Consumer<List<Object>> code) {
        return l -> {
            code.accept(l);
            return null;
        };
    }

    private String same(String call, Pair pair, Function<List<Object>, Object> code) {
        return check(call, ValuesTest.outcome(() -> code.apply(pair.ours)), ValuesTest.outcome(() -> code.apply(pair.java)));
    }

    /** The content is compared afterwards, so what a fixed list of the JDK accepts must have changed nothing. */
    private String check(String call, Object ours, Object java) {
        boolean isRefused = isFixed && ours == UnsupportedOperationException.class;
        if (!isRefused) {assertThat(kind(ours)).as(call).isEqualTo(kind(java));}
        return call;
    }

    private static Object kind(Object outcome) {
        return outcome instanceof Class<?> c && IndexOutOfBoundsException.class.isAssignableFrom(c) ? IndexOutOfBoundsException.class : outcome;
    }

    private String both(String call, Pair pair, Pair argument, java.util.function.BiFunction<List<Object>, Collection<Object>, Object> code) {
        return check(call, ValuesTest.outcome(() -> code.apply(pair.ours, argument.ours)), ValuesTest.outcome(() -> code.apply(pair.java, argument.java)));
    }

    /** Found with many seeds. */
    @Test
    void replacingAllThroughAPartLeavesTheOtherPartsUsable() {
        for (Consumer<List<Object>> call : List.<Consumer<List<Object>>>of(l -> l.replaceAll(e -> 5), l -> l.sort(null))) {
            Pair whole = arrayList(3, 2, 1);
            for (List<Object> list : List.of(whole.ours, whole.java)) {
                List<Object> part = list.subList(0, 2);
                call.accept(list.subList(0, 3));
                assertThat(part.size()).isEqualTo(2);
                call.accept(list);
                assertThat(ValuesTest.outcome(part::size)).isEqualTo(ConcurrentModificationException.class);
            }
        }
    }

    @Test
    void theNaturalOrderIsThatOfJava() {
        for (int seed = 0; seed < 200; seed++) {
            Random random = new Random(seed);
            Object[] numbers = random.ints(random.nextInt(200), 0, 50).boxed().toArray();
            Pair     pair    = arrayList(numbers);
            same("sort", pair, run(l -> l.sort(null)));
            assertThat(content(pair.ours)).isEqualTo(content(pair.java));
        }
        same("mixed", arrayList(1, "a"), run(l -> l.sort(null)));
        same("null", arrayList(1, null), run(l -> l.sort(null)));
    }
}
