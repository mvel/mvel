package org.mvel3.shell.spi;

import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ShellCommandOutput;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public interface ShellExtensionHost {
    MvelShell shell();
    SessionSnapshot snapshot();
    void subscribe(ShellEventType type, Consumer<ShellEvent> handler);
    void publish(ExtensionEvent event);
    void registerCommand(String name, String help,
                         BiConsumer<String, ShellCommandOutput> handler);
}
