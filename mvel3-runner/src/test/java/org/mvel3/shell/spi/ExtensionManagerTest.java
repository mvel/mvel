package org.mvel3.shell.spi;

import org.junit.jupiter.api.Test;
import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ShellCommandOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

public class ExtensionManagerTest {

    // --- Test extension stubs ---

    public static class RecordingExtension implements ShellExtension {
        public String id;
        public String displayName;
        public ShellExtensionHost host;
        public boolean stopped = false;
        public List<ShellEvent> receivedEvents = new CopyOnWriteArrayList<>();
        ShellEventType[] subscribeTypes;

        public RecordingExtension(String id, ShellEventType... types) {
            this.id = id;
            this.displayName = id;
            this.subscribeTypes = types;
        }

        @Override public String id() { return id; }
        @Override public String displayName() { return displayName; }

        @Override
        public void start(ShellExtensionHost host) {
            this.host = host;
            for (var type : subscribeTypes) {
                host.subscribe(type, receivedEvents::add);
            }
        }

        @Override
        public void stop() { stopped = true; }
    }

    static class BrokenExtension implements ShellExtension {
        @Override public String id() { return "broken"; }
        @Override public String displayName() { return "Broken"; }
        @Override public void start(ShellExtensionHost host) {
            throw new RuntimeException("intentional failure");
        }
        @Override public void stop() {}
    }

    // --- Tests ---

    @Test
    void extensionReceivesWorkingHost() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("test-ext");
        mgr.registerAndStart(ext);

        assertThat(ext.host).isNotNull();
        assertThat(ext.host.shell()).isSameAs(shell);
    }

    @Test
    void subscriberReceivesEvalEvents() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("eval-listener",
                ShellEventType.EXPRESSION_EVALUATED);
        mgr.registerAndStart(ext);

        shell.submit("var patientAge = 45;");

        assertThat(ext.receivedEvents).isNotEmpty();
        assertThat(ext.receivedEvents.get(0))
                .isInstanceOf(ShellEvent.ExpressionEvaluated.class);
    }

    @Test
    void subscriberReceivesErrorEvents() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("error-listener",
                ShellEventType.ERROR_OCCURRED);
        mgr.registerAndStart(ext);

        try { shell.submit("undefinedVar + 1"); } catch (Exception ignored) {}

        assertThat(ext.receivedEvents).isNotEmpty();
        assertThat(ext.receivedEvents.get(0))
                .isInstanceOf(ShellEvent.ErrorOccurred.class);
        var err = (ShellEvent.ErrorOccurred) ext.receivedEvents.get(0);
        assertThat(err.expression()).isEqualTo("undefinedVar + 1");
    }

    @Test
    void publishDeliversToAllListeners() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("publisher");
        mgr.registerAndStart(ext);

        List<ExtensionEvent> received = new CopyOnWriteArrayList<>();
        mgr.addExtensionListener(new ExtensionListener() {
            @Override
            public void onExtensionEvent(ExtensionEvent event) {
                received.add(event);
            }
        });

        ext.host.publish(new ExtensionEvent.Notification(
                "publisher", "Patient vitals stable", ExtensionEvent.Severity.INFO));

        assertThat(received).hasSize(1);
        assertThat(received.get(0)).isInstanceOf(ExtensionEvent.Notification.class);
    }

    @Test
    void registerCommandMakesItDispatchable() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("cmd-ext");
        mgr.registerAndStart(ext);

        List<String> commandArgs = new ArrayList<>();
        ext.host.registerCommand("diagnose", "Run diagnosis",
                (arg, out) -> {
                    commandArgs.add(arg);
                    out.println("Diagnosis: " + arg);
                });

        var output = new ArrayList<String>();
        boolean handled = mgr.handleExtensionCommand("diagnose",
                "patient-42", new TestCommandOutput(output));

        assertThat(handled).isTrue();
        assertThat(commandArgs).containsExactly("patient-42");
        assertThat(output).containsExactly("Diagnosis: patient-42");
    }

    @Test
    void unknownExtensionCommandReturnsFalse() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);

        boolean handled = mgr.handleExtensionCommand("nonexistent",
                null, new TestCommandOutput(new ArrayList<>()));

        assertThat(handled).isFalse();
    }

    @Test
    void brokenExtensionDoesNotCrashManager() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var broken = new BrokenExtension();
        var healthy = new RecordingExtension("healthy");

        mgr.registerAndStart(broken);
        mgr.registerAndStart(healthy);

        assertThat(healthy.host).isNotNull();
    }

    @Test
    void stopAllCallsStopOnEachExtension() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext1 = new RecordingExtension("ext1");
        var ext2 = new RecordingExtension("ext2");
        mgr.registerAndStart(ext1);
        mgr.registerAndStart(ext2);

        mgr.stopAll();

        assertThat(ext1.stopped).isTrue();
        assertThat(ext2.stopped).isTrue();
    }

    @Test
    void multipleExtensionsGetIndependentSubscriptions() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var errorListener = new RecordingExtension("error-only",
                ShellEventType.ERROR_OCCURRED);
        var evalListener = new RecordingExtension("eval-only",
                ShellEventType.EXPRESSION_EVALUATED);
        mgr.registerAndStart(errorListener);
        mgr.registerAndStart(evalListener);

        shell.submit("var ward = \"ICU\";");

        assertThat(evalListener.receivedEvents).isNotEmpty();
        assertThat(errorListener.receivedEvents).isEmpty();
    }

    @Test
    void publishFromBackgroundThreadIsSafe() throws Exception {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("bg-publisher");
        mgr.registerAndStart(ext);

        List<ExtensionEvent> received = new CopyOnWriteArrayList<>();
        mgr.addExtensionListener(new ExtensionListener() {
            @Override
            public void onExtensionEvent(ExtensionEvent event) {
                received.add(event);
            }
        });

        CountDownLatch latch = new CountDownLatch(1);
        new Thread(() -> {
            ext.host.publish(new ExtensionEvent.Notification(
                    "bg-publisher", "Background alert",
                    ExtensionEvent.Severity.WARNING));
            latch.countDown();
        }).start();

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(received).hasSize(1);
    }

    @Test
    void shellSnapshotCapturesCurrentState() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("snap-reader");
        mgr.registerAndStart(ext);

        shell.submit("var systolic = 120;");
        shell.submit("var diastolic = 80;");

        SessionSnapshot snap = ext.host.snapshot();
        assertThat(snap.contextName()).isEqualTo("default");
        assertThat(snap.variables()).containsKey("systolic");
        assertThat(snap.variables()).containsKey("diastolic");
        assertThat(snap.variables().get("systolic").value()).isEqualTo(120);
    }

    @Test
    void errorCallbackFiresErrorOccurred() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);
        var ext = new RecordingExtension("err-watcher",
                ShellEventType.ERROR_OCCURRED);
        mgr.registerAndStart(ext);

        try { shell.submit("unknownSymbol"); } catch (Exception ignored) {}

        assertThat(ext.receivedEvents).isNotEmpty();
        var err = (ShellEvent.ErrorOccurred) ext.receivedEvents.get(0);
        assertThat(err.context()).isEqualTo("default");
    }

    @Test
    void extensionAttachNotifiesListeners() {
        var shell = new MvelShell();
        var mgr = new ExtensionManager(shell);

        List<String> attached = new ArrayList<>();
        mgr.addExtensionListener(new ExtensionListener() {
            @Override public void onExtensionEvent(ExtensionEvent e) {}
            @Override public void onExtensionAttached(String id, String name) {
                attached.add(id);
            }
        });

        mgr.registerAndStart(new RecordingExtension("notifier"));
        assertThat(attached).containsExactly("notifier");
    }

    // --- Helper ---

    public static class TestCommandOutput implements ShellCommandOutput {
        final List<String> lines;
        public TestCommandOutput(List<String> lines) { this.lines = lines; }
        @Override public void println(String text) { lines.add(text); }
        @Override public void printError(String text) { lines.add("ERROR: " + text); }
        @Override public void reset() {}
        @Override public void exit() {}
    }
}
