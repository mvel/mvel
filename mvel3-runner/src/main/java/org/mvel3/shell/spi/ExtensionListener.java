package org.mvel3.shell.spi;

public interface ExtensionListener {
    void onExtensionEvent(ExtensionEvent event);
    default void onExtensionAttached(String extensionId, String displayName) {}
    default void onExtensionDetached(String extensionId) {}
}
