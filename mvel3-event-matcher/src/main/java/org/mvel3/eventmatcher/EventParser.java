package org.mvel3.eventmatcher;

import java.util.Map;
import java.util.function.BiConsumer;

@FunctionalInterface
public interface EventParser {

    Map<String, Object> parse(String input, BiConsumer<String, Object> fieldConsumer);
}
