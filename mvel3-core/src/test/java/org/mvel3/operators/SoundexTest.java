package org.mvel3.operators;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SoundexTest {

    @Test
    void adjacentLettersWithSameCodeAreCodedOnce() {
        // C, K and S all map to '2', so Jackson and Jaxon share a code.
        assertThat(Operators.soundslike("Jackson", "Jaxon")).isTrue();
        assertThat(Operators.soundslike("Pfister", "Fister")).isTrue();
    }

    @Test
    void hAndWDoNotSeparateSameCodeConsonants() {
        assertThat(Operators.soundslike("Ashcraft", "Ashcroft")).isTrue();
    }

    @Test
    void vowelsSeparateSameCodeConsonants() {
        assertThat(Operators.soundslike("Tymczak", "Timczak")).isTrue();
        assertThat(Operators.soundslike("hello", "jello")).isFalse();
    }

    @Test
    void existingExamplesStillMatch() {
        assertThat(Operators.soundslike("Robert", "Rupert")).isTrue();
        assertThat(Operators.soundslike("cat", "kat")).isTrue();
        assertThat(Operators.soundslike("Mark", "Marque")).isTrue();
        assertThat(Operators.soundslike("cat", "dog")).isFalse();
    }
}
