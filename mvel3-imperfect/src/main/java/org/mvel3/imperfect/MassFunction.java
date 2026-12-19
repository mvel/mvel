package org.mvel3.imperfect;

import org.mvel3.shadow.ShadowDimension;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@ShadowDimension("ds")
public class MassFunction<T extends Enum<T>> implements Comparable<MassFunction<T>> {

    private final Class<T> frameType;
    private final EnumSet<T> frame;
    private final Map<EnumSet<T>, Double> masses;

    private MassFunction(Class<T> frameType, Map<EnumSet<T>, Double> masses) {
        this.frameType = frameType;
        this.frame = EnumSet.allOf(frameType);
        this.masses = Collections.unmodifiableMap(new LinkedHashMap<>(masses));
    }

    @SuppressWarnings("unchecked")
    public static <T extends Enum<T>> MassFunction<T> evidence(Map<EnumSet<T>, Double> assignments) {
        if (assignments.isEmpty()) {
            throw new IllegalArgumentException("Mass function requires at least one focal element");
        }
        Class<T> frameType = null;
        double sum = 0.0;
        Map<EnumSet<T>, Double> masses = new LinkedHashMap<>();
        for (var entry : assignments.entrySet()) {
            EnumSet<T> subset = entry.getKey();
            double mass = entry.getValue();
            if (subset.isEmpty()) {
                throw new IllegalArgumentException("Empty set is not a valid focal element");
            }
            if (mass < 0.0) {
                throw new IllegalArgumentException("Mass must be non-negative, got: " + mass);
            }
            if (frameType == null) {
                frameType = (Class<T>) subset.iterator().next().getDeclaringClass();
            }
            if (mass > 0.0) {
                masses.put(EnumSet.copyOf(subset), mass);
            }
            sum += mass;
        }
        if (sum > 1.0 + 1e-10) {
            throw new IllegalArgumentException("Mass sum must be ≤ 1.0, got: " + sum);
        }
        double remainder = 1.0 - sum;
        if (remainder > 1e-10) {
            EnumSet<T> frame = EnumSet.allOf(frameType);
            masses.merge(frame, remainder, Double::sum);
        }
        return new MassFunction<>(frameType, masses);
    }

    public static <T extends Enum<T>> MassFunction<T> vacuous(Class<T> frameType) {
        EnumSet<T> frame = EnumSet.allOf(frameType);
        return new MassFunction<>(frameType, Map.of(frame, 1.0));
    }

    // --- Queries ---

    public double mass(EnumSet<T> subset) {
        return masses.getOrDefault(subset, 0.0);
    }

    public double belief(T hypothesis) {
        return belief(EnumSet.of(hypothesis));
    }

    public static <T extends Enum<T>> double belief(MassFunction<T> mf, T hypothesis) {
        return mf.belief(hypothesis);
    }

    public double belief(EnumSet<T> subset) {
        double sum = 0.0;
        for (var entry : masses.entrySet()) {
            if (subset.containsAll(entry.getKey())) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    public double plausibility(T hypothesis) {
        return plausibility(EnumSet.of(hypothesis));
    }

    public static <T extends Enum<T>> double plausibility(MassFunction<T> mf, T hypothesis) {
        return mf.plausibility(hypothesis);
    }

    public double plausibility(EnumSet<T> subset) {
        double sum = 0.0;
        for (var entry : masses.entrySet()) {
            EnumSet<T> intersection = EnumSet.copyOf(entry.getKey());
            intersection.retainAll(subset);
            if (!intersection.isEmpty()) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    public double uncertainty(T hypothesis) {
        return plausibility(hypothesis) - belief(hypothesis);
    }

    public double toCrisp() {
        double max = 0.0;
        for (T h : frame) {
            double b = belief(h);
            if (b > max) {
                max = b;
            }
        }
        return max;
    }

    public T toHypothesis() {
        T best = null;
        double max = -1.0;
        for (T h : frame) {
            double b = belief(h);
            if (b > max) {
                max = b;
                best = h;
            }
        }
        return best;
    }

    public Map<T, Double> toBeliefMap() {
        Map<T, Double> result = new LinkedHashMap<>();
        for (T h : frame) {
            result.put(h, belief(h));
        }
        return result;
    }

    // --- Combination ---

    public static <T extends Enum<T>> MassFunction<T> combine(MassFunction<T> a, MassFunction<T> b) {
        Map<EnumSet<T>, Double> combined = new LinkedHashMap<>();
        double conflict = 0.0;
        for (var entryA : a.masses.entrySet()) {
            for (var entryB : b.masses.entrySet()) {
                EnumSet<T> intersection = EnumSet.copyOf(entryA.getKey());
                intersection.retainAll(entryB.getKey());
                double product = entryA.getValue() * entryB.getValue();
                if (intersection.isEmpty()) {
                    conflict += product;
                } else {
                    combined.merge(intersection, product, Double::sum);
                }
            }
        }
        if (Math.abs(1.0 - conflict) < 1e-10) {
            throw new IllegalArgumentException("Total conflict — Dempster's rule undefined");
        }
        double norm = 1.0 / (1.0 - conflict);
        Map<EnumSet<T>, Double> normalized = new LinkedHashMap<>();
        for (var entry : combined.entrySet()) {
            normalized.put(entry.getKey(), entry.getValue() * norm);
        }
        return new MassFunction<>(a.frameType, normalized);
    }

    public static <T extends Enum<T>> MassFunction<T> add(MassFunction<T> a, MassFunction<T> b) {
        return combine(a, b);
    }

    // --- Discount ---

    public static <T extends Enum<T>> MassFunction<T> discount(MassFunction<T> m, double reliability) {
        if (!(reliability >= 0.0 && reliability <= 1.0)) {
            throw new IllegalArgumentException("Reliability must be in [0.0, 1.0], got: " + reliability);
        }
        Map<EnumSet<T>, Double> discounted = new LinkedHashMap<>();
        double frameMass = 0.0;
        for (var entry : m.masses.entrySet()) {
            if (entry.getKey().equals(m.frame)) {
                frameMass += entry.getValue();
            } else {
                double adjusted = reliability * entry.getValue();
                if (adjusted > 0.0) {
                    discounted.put(entry.getKey(), adjusted);
                }
                frameMass += (1.0 - reliability) * entry.getValue();
            }
        }
        if (frameMass > 1e-10) {
            discounted.put(EnumSet.allOf(m.frameType), frameMass);
        }
        return new MassFunction<>(m.frameType, discounted);
    }

    // --- Conversion bridges ---


    public double[] toPignisticDistribution(T[] frame) {
        double[] betP = new double[frame.length];
        for (var entry : masses.entrySet()) {
            EnumSet<T> focal     = entry.getKey();
            double     mass      = entry.getValue();
            int        focalSize = focal.size();
            for (int i = 0; i < frame.length; i++) {
                if (focal.contains(frame[i])) {
                    betP[i] += mass / focalSize;
                }
            }
        }
        return betP;
    }

    public Belief toBelief() {
        if (frame.size() != 2) {
            throw new IllegalStateException(
                "toBelief() requires a binary frame, got " + frame.size() + " hypotheses");
        }
        Iterator<T> it = frame.iterator();
        T h1 = it.next();
        T h2 = it.next();
        return Belief.of(belief(h1), belief(h2), uncertainty(h1));
    }

    public static <T extends Enum<T>> MassFunction<T> fromBelief(Belief b, Class<T> frameType) {
        EnumSet<T> all = EnumSet.allOf(frameType);
        if (all.size() != 2) {
            throw new IllegalArgumentException(
                "fromBelief() requires a binary frame, got " + all.size() + " hypotheses");
        }
        Iterator<T> it = all.iterator();
        T h1 = it.next();
        T h2 = it.next();
        Map<EnumSet<T>, Double> masses = new LinkedHashMap<>();
        if (b.belief() > 0.0) masses.put(EnumSet.of(h1), b.belief());
        if (b.disbelief() > 0.0) masses.put(EnumSet.of(h2), b.disbelief());
        if (b.uncertainty() > 0.0) masses.put(all, b.uncertainty());
        return new MassFunction<>(frameType, masses);
    }

    // --- Accessors ---

    public Class<T> frameType() { return frameType; }
    public EnumSet<T> frame() { return EnumSet.copyOf(frame); }
    public Map<EnumSet<T>, Double> masses() { return masses; }

    // --- Object methods ---

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MassFunction<?> that)) return false;
        return frameType.equals(that.frameType) && masses.equals(that.masses);
    }

    @Override
    public int hashCode() {
        return Objects.hash(frameType, masses);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("MassFunction{");
        boolean first = true;
        for (var entry : masses.entrySet()) {
            if (!first) sb.append(", ");
            sb.append(entry.getKey()).append("=").append(String.format("%.4f", entry.getValue()));
            first = false;
        }
        sb.append('}');
        return sb.toString();
    }

    @Override
    public int compareTo(MassFunction<T> other) {
        return Double.compare(this.toCrisp(), other.toCrisp());
    }
}
