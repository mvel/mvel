package org.mvel3.eventmatcher;

import org.mvel3.pattern.PatternParser;
import org.mvel3.pattern.StructuralPattern;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class EventMatcher<R> {

    private final MatchingMachine<R> machine = new MatchingMachine<>();
    private final EventParser parser;
    private final ThreadLocal<Map<String, Object>> flattenBuffer =
            ThreadLocal.withInitial(LinkedHashMap::new);

    public EventMatcher() {
        this(new JacksonEventParser());
    }

    public EventMatcher(EventParser parser) {
        this.parser = parser;
    }

    public static EventMatcher<String> create() {
        return new EventMatcher<>();
    }

    public static EventMatcher<String> create(EventParser parser) {
        return new EventMatcher<>(parser);
    }

    public void addRule(R name, String patternSource) {
        StructuralPattern pattern = PatternParser.parse(patternSource);
        machine.addPattern(name, pattern);
    }

    public Set<R> match(String input) {
        Map<String, Object> flat = flattenBuffer.get();
        flat.clear();
        Map<String, Object> original = parser.parse(input, flat::put);
        return machine.match(flat, original != null ? original : flat);
    }

    public Set<R> match(Map<String, Object> event) {
        Map<String, Object> flat = flattenBuffer.get();
        EventFlattener.flattenInto(event, flat);
        return machine.match(flat, event);
    }
}
