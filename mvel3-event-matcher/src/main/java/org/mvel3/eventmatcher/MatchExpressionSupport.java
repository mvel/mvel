package org.mvel3.eventmatcher;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class MatchExpressionSupport {

    private static final ConcurrentHashMap<String, EventMatcher<String>> cache =
            new ConcurrentHashMap<>();

    private static final ThreadLocal<Object[]> fastPath =
            ThreadLocal.withInitial(() -> new Object[2]);

    @SuppressWarnings("unchecked")
    public static boolean matches(Object event, String pattern) {
        Object[]             local = fastPath.get();
        EventMatcher<String> matcher;
        if (local[0] == pattern) {
            matcher = (EventMatcher<String>) local[1];
        } else {
            matcher  = cache.computeIfAbsent(pattern, p -> {
                EventMatcher<String> m = EventMatcher.create();
                m.addRule("_", p);
                return m;
            });
            local[0] = pattern;
            local[1] = matcher;
        }
        return !matcher.match(toMap(event)).isEmpty();
    }

    public static EventMatcher<String> forPattern(String pattern) {
        return cache.computeIfAbsent(pattern, p -> {
            EventMatcher<String> m = EventMatcher.create();
            m.addRule("_", p);
            return m;
        });
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> toMap(Object event) {
        if (event instanceof Map) {
            return (Map<String, Object>) event;
        }
        throw new IllegalArgumentException(
                "match() event must be a Map<String, Object>, got: " +
                event.getClass().getName());
    }
}
