package org.mvel3.repl;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class MvelShellTest {

    @Test
    void shellCreatesDefaultContext() {
        var shell = new MvelShell();
        assertThat(shell.contextNames()).containsExactly("default");
        assertThat(shell.activeContext()).isNotNull();
        assertThat(shell.activeContext().name()).isEqualTo("default");
    }

    @Test
    void submitDelegatesToActiveContext() {
        var shell = new MvelShell();
        var result = shell.submit("var x = 42;");
        assertThat(result.snippet().value()).isEqualTo(42);
        assertThat(shell.activeContext().variables()).containsEntry("x", 42);
    }

    @Test
    void listenerReceivesSnippetAddedOnSubmit() {
        var shell = new MvelShell();
        var received = new ArrayList<Snippet>();
        shell.addListener(new ShellListener() {
            @Override
            public void onSnippetAdded(String ctx, Snippet s) {
                received.add(s);
            }
        });
        shell.submit("var x = 42;");
        assertThat(received).hasSize(1);
        assertThat(received.get(0).kind()).isEqualTo(SnippetKind.VARIABLE);
    }

    @Test
    void listenerReceivesVariableChangedForStatementReassignment() {
        var shell = new MvelShell();
        shell.submit("var x = 10;");
        var changes = new ArrayList<String>();
        shell.addListener(new ShellListener() {
            @Override
            public void onVariableChanged(String ctx, String name,
                    Object value, Class<?> type) {
                changes.add(name + "=" + value);
            }
        });
        shell.submit("var x = 42;");
        assertThat(changes).contains("x=42");
    }

    @Test
    void resetFiresOnceNotPerSnippet() {
        var shell = new MvelShell();
        shell.submit("var x = 1;");
        shell.submit("var y = 2;");
        var resets = new AtomicInteger();
        var removals = new AtomicInteger();
        shell.addListener(new ShellListener() {
            @Override
            public void onReset(String ctx) { resets.incrementAndGet(); }
            @Override
            public void onSnippetRemoved(String ctx, ImpactReport r) {
                removals.incrementAndGet();
            }
        });
        shell.reset();
        assertThat(resets.get()).isEqualTo(1);
        assertThat(removals.get()).isEqualTo(0);
    }

    @Test
    void contextSnapshotReflectsCurrentState() {
        var shell = new MvelShell();
        shell.submit("var salary = 50000;");
        shell.submit("import java.util.ArrayList;");
        var snapshot = shell.activeContext().snapshot();
        assertThat(snapshot.variableNames()).contains("salary");
        assertThat(snapshot.imports()).contains("java.util.ArrayList");
    }

    @Test
    void contextSnapshotIsImmutable() {
        var shell = new MvelShell();
        shell.submit("var x = 1;");
        var snapshot = shell.activeContext().snapshot();
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> snapshot.variableNames().add("hacked"));
    }

    @Test
    void listenerReceivesSnippetRedefinedOnVariableReassignment() {
        var shell = new MvelShell();
        shell.submit("var score = 10;");
        var redefined = new ArrayList<String>();
        shell.addListener(new ShellListener() {
            @Override
            public void onSnippetRedefined(String ctx, Snippet old,
                    Snippet replacement, java.util.List<Snippet> invalidated) {
                redefined.add(old.id().name() + ": " + old.value() + " -> " + replacement.value());
            }
        });
        shell.submit("var score = 99;");
        assertThat(redefined).containsExactly("score: 10 -> 99");
    }

    @Test
    void listenerReceivesImportAdded() {
        var shell = new MvelShell();
        var imports = new ArrayList<String>();
        shell.addListener(new ShellListener() {
            @Override
            public void onImportAdded(String ctx, String importDecl) {
                imports.add(importDecl);
            }
        });
        shell.submit("import java.time.LocalDate;");
        assertThat(imports).containsExactly("java.time.LocalDate");
    }
}
