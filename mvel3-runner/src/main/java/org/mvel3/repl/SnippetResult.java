package org.mvel3.repl;

import java.util.List;

public record SnippetResult(Snippet snippet, List<Snippet> invalidated) {}
