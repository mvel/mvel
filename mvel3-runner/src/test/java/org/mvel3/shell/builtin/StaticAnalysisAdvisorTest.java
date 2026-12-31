package org.mvel3.shell.builtin;

import org.junit.jupiter.api.Test;
import org.mvel3.repl.MvelShell;
import org.mvel3.shell.spi.ExtensionEvent;
import org.mvel3.shell.spi.ExtensionListener;
import org.mvel3.shell.spi.ExtensionManager;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class StaticAnalysisAdvisorTest {

    @Test
    void suggestsClosestVariableOnTypo() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        mgr.registerAndStart(new StaticAnalysisAdvisor());
        List<ExtensionEvent> events = collectEvents(mgr);

        shell.submit("var temperature = 98.6;");
        try { shell.submit("temperture + 1"); } catch (Exception ignored) {}

        assertThat(events).anyMatch(e ->
                e instanceof ExtensionEvent.Suggestion s
                && s.content().contains("temperature"));
    }

    @Test
    void noSuggestionWhenNoCloseMatch() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        mgr.registerAndStart(new StaticAnalysisAdvisor());
        List<ExtensionEvent> events = collectEvents(mgr);

        try { shell.submit("xyzzyplugh + 1"); } catch (Exception ignored) {}

        assertThat(events.stream()
                .filter(e -> e instanceof ExtensionEvent.Suggestion)
                .toList()).isEmpty();
    }

    @Test
    void endToEndTypoThroughServiceLoader() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        mgr.discoverAndStart();
        List<ExtensionEvent> events = collectEvents(mgr);

        shell.submit("var heartRate = 72;");
        shell.submit("var bloodPressure = 120;");
        try { shell.submit("hertRate * 2"); } catch (Exception ignored) {}

        assertThat(events).anyMatch(e ->
                e instanceof ExtensionEvent.Suggestion s
                && s.content().contains("heartRate"));
    }

    @Test
    void multipleErrorsProduceIndependentSuggestions() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        mgr.registerAndStart(new StaticAnalysisAdvisor());
        List<ExtensionEvent> events = collectEvents(mgr);

        shell.submit("var systolic = 120;");
        shell.submit("var diastolic = 80;");
        try { shell.submit("systlic + 1"); } catch (Exception ignored) {}
        try { shell.submit("diastlic + 1"); } catch (Exception ignored) {}

        long suggestionCount = events.stream()
                .filter(e -> e instanceof ExtensionEvent.Suggestion)
                .count();
        assertThat(suggestionCount).isGreaterThanOrEqualTo(2);
    }

    private List<ExtensionEvent> collectEvents(ExtensionManager mgr) {
        List<ExtensionEvent> events = new CopyOnWriteArrayList<>();
        mgr.addExtensionListener(new ExtensionListener() {
            @Override
            public void onExtensionEvent(ExtensionEvent event) {
                events.add(event);
            }
        });
        return events;
    }
}
