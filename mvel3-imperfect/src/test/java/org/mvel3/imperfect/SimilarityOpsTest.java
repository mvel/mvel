package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyValue;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class SimilarityOpsTest {

    // --- Jaccard ---

    @Test
    void jaccard_identicalSets_returnsOne() {
        var result = SimilarityOps.jaccard(Set.of("a", "b", "c"), Set.of("a", "b", "c"));
        assertThat(result.degree()).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void jaccard_disjointSets_returnsZero() {
        var result = SimilarityOps.jaccard(Set.of("a", "b"), Set.of("c", "d"));
        assertThat(result.degree()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void jaccard_partialOverlap() {
        var result = SimilarityOps.jaccard(Set.of("a", "b", "c"), Set.of("b", "c", "d"));
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void jaccard_bothEmpty_returnsOne() {
        var result = SimilarityOps.jaccard(Set.of(), Set.of());
        assertThat(result.degree()).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void jaccard_oneEmpty_returnsZero() {
        var result = SimilarityOps.jaccard(Set.of("a"), Set.of());
        assertThat(result.degree()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void jaccardWords_sentenceSimilarity() {
        var result = SimilarityOps.jaccardWords("the cat sat", "the cat ran");
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void jaccardNgram_characterSimilarity() {
        var result = SimilarityOps.jaccardNgram("abcd", "abce", 2);
        assertThat(result.degree()).isGreaterThan(0.0);
        assertThat(result.degree()).isLessThan(1.0);
    }

    @Test
    void jaccardNgram_invalidSize_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> SimilarityOps.jaccardNgram("abc", "def", 0));
    }

    @Test
    void jaccardWords_symmetric() {
        var ab = SimilarityOps.jaccardWords("hello world", "world hello goodbye");
        var ba = SimilarityOps.jaccardWords("world hello goodbye", "hello world");
        assertThat(ab.degree()).isCloseTo(ba.degree(), within(1e-10));
    }

    @Test
    void jaccardWords_identicalStrings_returnsOne() {
        assertThat(SimilarityOps.jaccardWords("hello world", "hello world").degree())
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void jaccardWords_completelyDisjoint_returnsZero() {
        assertThat(SimilarityOps.jaccardWords("hello world", "foo bar").degree())
            .isCloseTo(0.0, within(1e-10));
    }

    @Test
    void jaccardNgram_charBigramIdentical_returnsOne() {
        assertThat(SimilarityOps.jaccardNgram("hello", "hello", 2).degree())
            .isCloseTo(1.0, within(1e-10));
    }

    // --- Cosine: edge cases from CaseHub VectorsTest ---

    @Test
    void cosine_float_oppositeVectors_clampedToZero() {
        var result = SimilarityOps.cosine(new float[]{1, 0}, new float[]{-1, 0});
        assertThat(result.degree()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void cosine_float_emptyArrays_returnsZero() {
        var result = SimilarityOps.cosine(new float[0], new float[0]);
        assertThat(result.degree()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void cosine_float_singleElement_returnsOne() {
        var result = SimilarityOps.cosine(new float[]{3.0f}, new float[]{5.0f});
        assertThat(result.degree()).isCloseTo(1.0, within(1e-6));
    }

    @Test
    void cosine_float_bothZero_returnsZero() {
        var result = SimilarityOps.cosine(new float[]{0, 0}, new float[]{0, 0});
        assertThat(result.degree()).isCloseTo(0.0, within(1e-6));
    }

    // --- Cosine similarity (float[]) ---

    @Test
    void cosine_float_identicalVectors_returnsOne() {
        var result = SimilarityOps.cosine(new float[]{1, 2, 3}, new float[]{1, 2, 3});
        assertThat(result.degree()).isCloseTo(1.0, within(1e-6));
    }

    @Test
    void cosine_float_orthogonalVectors_returnsZero() {
        var result = SimilarityOps.cosine(new float[]{1, 0}, new float[]{0, 1});
        assertThat(result.degree()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void cosine_float_zeroVector_returnsZero() {
        var result = SimilarityOps.cosine(new float[]{0, 0}, new float[]{1, 2});
        assertThat(result.degree()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void cosine_float_dimensionMismatch_throws() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> SimilarityOps.cosine(new float[]{1, 2}, new float[]{1}));
    }

    // --- Cosine similarity (double[]) ---

    @Test
    void cosine_double_identicalVectors_returnsOne() {
        var result = SimilarityOps.cosine(new double[]{1, 2, 3}, new double[]{1, 2, 3});
        assertThat(result.degree()).isCloseTo(1.0, within(1e-10));
    }

    // --- Cosine similarity (Map) ---

    @Test
    void cosine_map_identicalMaps_returnsOne() {
        var result = SimilarityOps.cosine(
            Map.of("a", 1.0, "b", 2.0),
            Map.of("a", 1.0, "b", 2.0));
        assertThat(result.degree()).isCloseTo(1.0, within(1e-10));
    }

    @Test
    void cosine_map_disjointKeys_returnsZero() {
        var result = SimilarityOps.cosine(
            Map.of("a", 1.0),
            Map.of("b", 1.0));
        assertThat(result.degree()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void cosine_map_partialOverlap() {
        var result = SimilarityOps.cosine(
            Map.of("a", 1.0, "b", 1.0),
            Map.of("a", 1.0, "c", 1.0));
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    // --- Wilson lower bound ---

    @Test
    void wilson_perfectRating() {
        var result = SimilarityOps.wilsonLowerBound(10.0, 10);
        assertThat(result.value()).isGreaterThan(0.7);
        assertThat(result.value()).isLessThan(1.0);
    }

    @Test
    void wilson_zeroRating() {
        var result = SimilarityOps.wilsonLowerBound(0.0, 10);
        assertThat(result.value()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void wilson_noObservations_returnsZero() {
        var result = SimilarityOps.wilsonLowerBound(0.0, 0);
        assertThat(result.value()).isCloseTo(0.0, within(1e-10));
    }

    @Test
    void wilson_moreObservations_narrowerBound() {
        var few = SimilarityOps.wilsonLowerBound(8.0, 10);
        var many = SimilarityOps.wilsonLowerBound(80.0, 100);
        assertThat(many.value()).isGreaterThan(few.value());
    }

    @Test
    void wilson_returnsProbability() {
        var result = SimilarityOps.wilsonLowerBound(5.0, 10);
        assertThat(result).isInstanceOf(Probability.class);
        assertThat(result.value()).isBetween(0.0, 1.0);
    }

    // --- Return types are MVEL imperfect types ---

    @Test
    void jaccard_returnsFuzzyValue() {
        assertThat(SimilarityOps.jaccard(Set.of("a"), Set.of("a"))).isInstanceOf(FuzzyValue.class);
    }

    @Test
    void cosine_returnsFuzzyValue() {
        assertThat(SimilarityOps.cosine(new float[]{1}, new float[]{1})).isInstanceOf(FuzzyValue.class);
    }
}
