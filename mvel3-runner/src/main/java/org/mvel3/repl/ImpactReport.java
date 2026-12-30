package org.mvel3.repl;

import java.util.List;

public record ImpactReport(SnippetId target, List<SnippetId> invalidated) {}
