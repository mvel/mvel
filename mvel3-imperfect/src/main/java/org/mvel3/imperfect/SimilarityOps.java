package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.FuzzyValue;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class SimilarityOps {

    private SimilarityOps() {}

    public static FuzzyValue jaccard(Set<?> a, Set<?> b) {
        if (a.isEmpty() && b.isEmpty()) return new FuzzyValue(1.0, null);
        if (a.isEmpty() || b.isEmpty()) return new FuzzyValue(0.0, null);
        Set<Object> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<Object> union = new HashSet<>(a);
        union.addAll(b);
        return new FuzzyValue((double) intersection.size() / union.size(), null);
    }

    public static FuzzyValue jaccardWords(String a, String b) {
        return jaccard(wordShingles(a), wordShingles(b));
    }

    public static FuzzyValue jaccardNgram(String a, String b, int n) {
        if (n < 1) throw new IllegalArgumentException("n-gram size must be >= 1, got: " + n);
        return jaccard(charNgrams(a, n), charNgrams(b, n));
    }

    public static FuzzyValue cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException(
                "Vector dimensions must match: " + a.length + " vs " + b.length);
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        if (denom < 1e-10) return new FuzzyValue(0.0, null);
        return new FuzzyValue(Math.max(0.0, Math.min(1.0, dot / denom)), null);
    }

    public static FuzzyValue cosine(double[] a, double[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException(
                "Vector dimensions must match: " + a.length + " vs " + b.length);
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        if (denom < 1e-10) return new FuzzyValue(0.0, null);
        return new FuzzyValue(Math.max(0.0, Math.min(1.0, dot / denom)), null);
    }

    public static <K> FuzzyValue cosine(Map<K, ? extends Number> a, Map<K, ? extends Number> b) {
        Set<K> keys = new HashSet<>(a.keySet());
        keys.addAll(b.keySet());
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (K key : keys) {
            double va = a.containsKey(key) ? a.get(key).doubleValue() : 0.0;
            double vb = b.containsKey(key) ? b.get(key).doubleValue() : 0.0;
            dot += va * vb;
            normA += va * va;
            normB += vb * vb;
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        if (denom < 1e-10) return new FuzzyValue(0.0, null);
        return new FuzzyValue(Math.max(0.0, Math.min(1.0, dot / denom)), null);
    }

    public static Probability wilsonLowerBound(double sumQuality, int n) {
        return wilsonLowerBound(sumQuality, n, 1.645);
    }

    public static Probability wilsonLowerBound(double sumQuality, int n, double z) {
        if (n == 0) return new Probability(0.0);
        double p = sumQuality / n;
        double z2 = z * z;
        double denominator = 1.0 + z2 / n;
        double centre = p + z2 / (2.0 * n);
        double spread = z * Math.sqrt((p * (1.0 - p) + z2 / (4.0 * n)) / n);
        return new Probability(Math.max(0.0, (centre - spread) / denominator));
    }

    private static Set<String> wordShingles(String text) {
        if (text == null || text.isEmpty()) return Set.of();
        String[] words = text.split("\\s+");
        Set<String> result = new HashSet<>(words.length);
        for (String w : words) {
            if (!w.isEmpty()) result.add(w);
        }
        return result;
    }

    private static Set<String> charNgrams(String text, int n) {
        if (text == null || text.length() < n) return Set.of();
        Set<String> result = new HashSet<>();
        for (int i = 0; i <= text.length() - n; i++) {
            result.add(text.substring(i, i + n));
        }
        return result;
    }
}
