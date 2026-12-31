package org.mvel3.eventmatcher;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MatchExpressionSupport {

    private static final ConcurrentHashMap<String, EventMatcher<String>> cache =
        new ConcurrentHashMap<>();

    public static boolean matches(Object event, String pattern) {
        EventMatcher<String> matcher = cache.computeIfAbsent(pattern, p -> {
            EventMatcher<String> m = EventMatcher.create();
            m.addRule("_", p);
            return m;
        });
        return !matcher.match(toMap(event)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Object event) {
        if (event instanceof Map) {
            return (Map<String, Object>) event;
        }
        throw new IllegalArgumentException(
            "match() event must be a Map<String, Object>, got: " +
            event.getClass().getName());
    }
}
