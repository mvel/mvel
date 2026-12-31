package org.mvel3.eventmatcher;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mvel3.MVELException;

import java.util.Map;
import java.util.function.BiConsumer;

public class JacksonEventParser implements EventParser {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> parse(String input, BiConsumer<String, Object> fieldConsumer) {
        try {
            Map<String, Object> event = objectMapper.readValue(input, Map.class);
            flattenRecursive("", event, fieldConsumer);
            return event;
        } catch (JsonProcessingException e) {
            throw new MVELException("Failed to parse JSON event", input, 0, 0, e);
        }
    }

    @SuppressWarnings("unchecked")
    private void flattenRecursive(String prefix, Map<String, Object> map, BiConsumer<String, Object> consumer) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map) {
                flattenRecursive(key, (Map<String, Object>) value, consumer);
            } else {
                consumer.accept(key, value);
            }
        }
    }
}
