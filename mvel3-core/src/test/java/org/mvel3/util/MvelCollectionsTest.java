package org.mvel3.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MvelCollectionsTest {

    @Test
    void sliceWithPositiveStep() {
        List<Integer> list = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(MvelCollections.slice(list, 0, 10, 2, false))
                .containsExactly(0, 2, 4, 6, 8);
    }

    @Test
    void sliceWithPositiveStepInclusive() {
        List<Integer> list = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(MvelCollections.slice(list, 0, 9, 2, true))
                .containsExactly(0, 2, 4, 6, 8);
    }

    @Test
    void sliceWithStepThree() {
        List<Integer> list = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(MvelCollections.slice(list, 0, 10, 3, false))
                .containsExactly(0, 3, 6, 9);
    }

    @Test
    void sliceWithNegativeStepReverses() {
        List<Integer> list = List.of(0, 1, 2, 3, 4, 5);
        assertThat(MvelCollections.slice(list, 5, 0, -1, true))
                .containsExactly(5, 4, 3, 2, 1, 0);
    }

    @Test
    void sliceWithNegativeStepEveryOther() {
        List<Integer> list = List.of(0, 1, 2, 3, 4, 5);
        assertThat(MvelCollections.slice(list, 5, 0, -2, true))
                .containsExactly(5, 3, 1);
    }

    @Test
    void sliceFullRange() {
        List<String> list = List.of("a", "b", "c", "d");
        assertThat(MvelCollections.slice(list, 0, 4, 1, false))
                .containsExactly("a", "b", "c", "d");
    }

    @Test
    void sliceEmptyWhenMismatchedDirection() {
        List<Integer> list = List.of(0, 1, 2, 3, 4);
        assertThat(MvelCollections.slice(list, 0, 5, -1, false))
                .isEmpty();
    }

    @Test
    void sliceStringWithStep() {
        assertThat(MvelCollections.sliceString("abcdef", 0, 6, 2, false))
                .isEqualTo("ace");
    }

    @Test
    void sliceStringReversed() {
        assertThat(MvelCollections.sliceString("abcdef", 5, 0, -1, true))
                .isEqualTo("fedcba");
    }
}
