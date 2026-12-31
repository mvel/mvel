package org.mvel3.shell.spi;

public interface ShellExtension {
    String id();
    String displayName();
    void start(ShellExtensionHost host);
    void stop();
}
