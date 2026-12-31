package org.mvel3.repl;

import java.util.List;

public record LoadResult(int loaded, List<String> errors) {
}
