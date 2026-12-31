package org.mvel3.eventmatcher;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mvel3.MVELException;
import org.mvel3.pattern.PatternParser;
import org.mvel3.pattern.StructuralPattern;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class EventMatcher<R> {

    private final MatchingMachine<R> machine = new MatchingMachine<>();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ThreadLocal<Map<String, Object>> flattenBuffer =
            ThreadLocal.withInitial(LinkedHashMap::new);

    public static EventMatcher<String> create() {
        return new EventMatcher<>();
    }

    public void addRule(R name, String patternSource) {
        StructuralPattern pattern = PatternParser.parse(patternSource);
        machine.addPattern(name, pattern);
    }

    @SuppressWarnings("unchecked")
    public Set<R> match(String json) {
        try {
            Map<String, Object> event = objectMapper.readValue(json, Map.class);
            return match(event);
        } catch (JsonProcessingException e) {
            throw new MVELException("Failed to parse JSON event", json, 0, 0, e);
        }
    }

    public Set<R> match(Map<String, Object> event) {
        Map<String, Object> flat = flattenBuffer.get();
        EventFlattener.flattenInto(event, flat);
        return machine.match(flat, event);
    }
}
