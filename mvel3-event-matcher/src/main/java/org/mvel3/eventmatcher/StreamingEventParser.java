package org.mvel3.eventmatcher;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import org.mvel3.MVELException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

public class StreamingEventParser implements EventParser {

    private final    JsonFactory factory          = new JsonFactory();
    private boolean buildOriginalMap = true;

    void setBuildOriginalMap(boolean buildOriginalMap) {
        this.buildOriginalMap = buildOriginalMap;
    }

    @Override
    public Map<String, Object> parse(String input, BiConsumer<String, Object> fieldConsumer) {
        try (JsonParser jp = factory.createParser(input)) {
            if (jp.nextToken() != JsonToken.START_OBJECT) {
                throw new MVELException("Expected JSON object", input, 0, 0, null);
            }
            if (buildOriginalMap) {
                Map<String, Object> root = new LinkedHashMap<>();
                parseObject(jp, "", root, fieldConsumer);
                return root;
            } else {
                parseFlatOnly(jp, "", fieldConsumer);
                return null;
            }
        } catch (MVELException e) {
            throw e;
        } catch (IOException e) {
            throw new MVELException("Failed to parse JSON event", input, 0, 0, e);
        }
    }

    private void parseObject(JsonParser jp, String prefix, Map<String, Object> current,
                             BiConsumer<String, Object> consumer) throws IOException {
        while (jp.nextToken() != JsonToken.END_OBJECT) {
            String fieldName = jp.currentName();
            String fullPath  = prefix.isEmpty() ? fieldName : prefix + "." + fieldName;
            jp.nextToken();

            switch (jp.currentToken()) {
                case START_OBJECT -> {
                    Map<String, Object> nested = new LinkedHashMap<>();
                    current.put(fieldName, nested);
                    parseObject(jp, fullPath, nested, consumer);
                }
                case START_ARRAY -> {
                    List<Object> array = readArray(jp);
                    current.put(fieldName, array);
                    consumer.accept(fullPath, array);
                }
                default -> {
                    Object value = readScalar(jp);
                    current.put(fieldName, value);
                    consumer.accept(fullPath, value);
                }
            }
        }
    }

    private void parseFlatOnly(JsonParser jp, String prefix,
                               BiConsumer<String, Object> consumer) throws IOException {
        while (jp.nextToken() != JsonToken.END_OBJECT) {
            String fieldName = jp.currentName();
            String fullPath  = prefix.isEmpty() ? fieldName : prefix + "." + fieldName;
            jp.nextToken();

            switch (jp.currentToken()) {
                case START_OBJECT -> parseFlatOnly(jp, fullPath, consumer);
                case START_ARRAY -> consumer.accept(fullPath, readArray(jp));
                default -> consumer.accept(fullPath, readScalar(jp));
            }
        }
    }

    private List<Object> readArray(JsonParser jp) throws IOException {
        List<Object> list = new ArrayList<>();
        while (jp.nextToken() != JsonToken.END_ARRAY) {
            switch (jp.currentToken()) {
                case START_OBJECT -> {
                    Map<String, Object> nested = new LinkedHashMap<>();
                    readObjectInto(jp, nested);
                    list.add(nested);
                }
                case START_ARRAY -> list.add(readArray(jp));
                default -> list.add(readScalar(jp));
            }
        }
        return list;
    }

    private void readObjectInto(JsonParser jp, Map<String, Object> target) throws IOException {
        while (jp.nextToken() != JsonToken.END_OBJECT) {
            String key = jp.currentName();
            jp.nextToken();
            switch (jp.currentToken()) {
                case START_OBJECT -> {
                    Map<String, Object> nested = new LinkedHashMap<>();
                    readObjectInto(jp, nested);
                    target.put(key, nested);
                }
                case START_ARRAY -> target.put(key, readArray(jp));
                default -> target.put(key, readScalar(jp));
            }
        }
    }

    private Object readScalar(JsonParser jp) throws IOException {
        return switch (jp.currentToken()) {
            case VALUE_STRING -> jp.getText();
            case VALUE_NUMBER_INT -> switch (jp.getNumberType()) {
                case INT -> jp.getIntValue();
                case LONG -> jp.getLongValue();
                case BIG_INTEGER -> jp.getBigIntegerValue();
                default -> jp.getLongValue();
            };
            case VALUE_NUMBER_FLOAT -> jp.getDoubleValue();
            case VALUE_TRUE -> Boolean.TRUE;
            case VALUE_FALSE -> Boolean.FALSE;
            case VALUE_NULL -> null;
            default -> jp.getText();
        };
    }
}
