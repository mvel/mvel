package org.mvel3.shell.spi;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionSnapshotTest {

    @Test
    void snapshotIsImmutable() {
        Map<String, SessionSnapshot.VariableInfo> vars = new LinkedHashMap<>();
        vars.put("x", new SessionSnapshot.VariableInfo("x", 42, "Integer"));
        var snap = new SessionSnapshot("default", Map.copyOf(vars),
                List.of(), Set.of(), Set.of(), Set.of(), null);

        assertThatThrownBy(() -> snap.variables().put("y",
                new SessionSnapshot.VariableInfo("y", 99, "Integer")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void snapshotCapturesVariableState() {
        var vars = Map.of("temp",
                new SessionSnapshot.VariableInfo("temp", 98.6, "Double"));
        var snap = new SessionSnapshot("clinic", Map.copyOf(vars),
                List.of(), Set.of("java.util.*"), Set.of(), Set.of(), null);

        assertThat(snap.contextName()).isEqualTo("clinic");
        assertThat(snap.variables()).containsKey("temp");
        assertThat(snap.variables().get("temp").value()).isEqualTo(98.6);
        assertThat(snap.variables().get("temp").typeName()).isEqualTo("Double");
        assertThat(snap.imports()).containsExactly("java.util.*");
    }

    @Test
    void emptyContextProducesEmptySnapshot() {
        var snap = new SessionSnapshot("empty", Map.of(),
                List.of(), Set.of(), Set.of(), Set.of(), null);

        assertThat(snap.variables()).isEmpty();
        assertThat(snap.recentHistory()).isEmpty();
        assertThat(snap.imports()).isEmpty();
        assertThat(snap.lastError()).isNull();
    }

    @Test
    void historyEntryCapturesExpressionAndResult() {
        var entry = new SessionSnapshot.HistoryEntry(
                "2 + 2", "4", "Integer", true);
        assertThat(entry.expression()).isEqualTo("2 + 2");
        assertThat(entry.resultSummary()).isEqualTo("4");
        assertThat(entry.resultType()).isEqualTo("Integer");
        assertThat(entry.success()).isTrue();
    }
}
