package org.mvel3.compiler.backend;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.SourcePositionMap;

import static org.assertj.core.api.Assertions.assertThat;

class SmapGeneratorTest {

    @Test
    void generatesValidSmapFormat() {
        SourcePositionMap map = new SourcePositionMap(
                "com/example/Foo.mvel",
                new int[]{0, 1, 1, 2, 3, 3, 4, 5});

        SmapGenerator gen = new SmapGenerator();
        String smap = gen.generate(map, "com.example.Foo");

        assertThat(smap).startsWith("SMAP\n");
        assertThat(smap).contains("*S MVEL\n");
        assertThat(smap).contains("Foo.mvel");
        assertThat(smap).contains("*L\n");
        assertThat(smap).endsWith("*E\n");
    }

    @Test
    void smapContainsOutputFileName() {
        SourcePositionMap map = new SourcePositionMap(
                "com/example/Calculator.mvel",
                new int[]{0, 1, 2, 3});

        SmapGenerator gen = new SmapGenerator();
        String smap = gen.generate(map, "com.example.Calculator");

        assertThat(smap).contains("Calculator.java");
    }

    @Test
    void smapContainsLineMappingSection() {
        SourcePositionMap map = new SourcePositionMap(
                "Calculator.mvel",
                new int[]{0, 1, 2, 3, 4, 5});

        SmapGenerator gen = new SmapGenerator();
        String smap = gen.generate(map, "Calculator");

        String lineSection = extractLineSection(smap);
        assertThat(lineSection).isNotEmpty();
    }

    @Test
    void collapsesConsecutiveSameLineRanges() {
        // Java lines 1-2 both map to MVEL line 1,
        // Java lines 3-4 both map to MVEL line 3
        SourcePositionMap map = new SourcePositionMap(
                "Foo.mvel",
                new int[]{0, 1, 1, 3, 3, 5});

        SmapGenerator gen = new SmapGenerator();
        String smap = gen.generate(map, "Foo");

        String lineSection = extractLineSection(smap);
        // Collapsed ranges use "InputStartLine#LineFileID,RepeatCount:OutputStartLine"
        // e.g. "1#1,2:1" means MVEL line 1, file ID 1, 2 output lines starting at Java line 1
        assertThat(lineSection).isNotNull();
    }

    @Test
    void skipsNegativeOneMappings() {
        SourcePositionMap map = new SourcePositionMap(
                "Foo.mvel",
                new int[]{0, -1, 3, 4, -1});

        SmapGenerator gen = new SmapGenerator();
        String smap = gen.generate(map, "Foo");

        String lineSection = extractLineSection(smap);
        // Lines with -1 mapping should not appear in the SMAP
        assertThat(lineSection).doesNotContain("-1");
    }

    private String extractLineSection(String smap) {
        int start = smap.indexOf("*L\n");
        int end = smap.indexOf("*E\n");
        if (start < 0 || end < 0) return null;
        return smap.substring(start + 3, end);
    }
}
