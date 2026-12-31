package org.mvel3.repl;

import java.util.EnumSet;

public class FilterState {

    private final EnumSet<SnippetKind> visible = EnumSet.allOf(SnippetKind.class);

    public void toggle(SnippetKind kind) {
        if (visible.contains(kind)) {
            visible.remove(kind);
        } else {
            visible.add(kind);
        }
    }

    public boolean isVisible(SnippetKind kind) {
        return visible.contains(kind);
    }
}
