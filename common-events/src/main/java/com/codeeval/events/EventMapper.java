package com.codeeval.events;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Singleton: the one JSON mapper for all messages. Every service reads and writes events in
 * exactly the same format, and the mapper is built once (it is thread-safe and costly to create).
 */
public enum EventMapper {
    INSTANCE;

    private final JsonMapper mapper = JsonMapper.builder()
            // A newer producer may add fields; older consumers must still read the message.
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public String write(Object event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (JacksonException e) {
            throw new EventSerializationException("Cannot serialize " + event.getClass().getSimpleName(), e);
        }
    }

    public <T> T read(String json, Class<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JacksonException e) {
            throw new EventSerializationException("Cannot read " + type.getSimpleName() + ": " + e.getOriginalMessage(), e);
        }
    }
}
