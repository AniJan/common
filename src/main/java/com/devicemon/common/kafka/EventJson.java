package com.devicemon.common.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;

/**
 * Explicit JSON (de)serialization of event payloads. Kafka carries plain strings; each listener
 * knows the payload type of its topic, so no type headers couple producers to consumer classes.
 */
@RequiredArgsConstructor
public class EventJson {

    private final ObjectMapper objectMapper;

    public String write(Object event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot serialize event " + event.getClass(), e);
        }
    }

    public <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new EventDeserializationException("Cannot deserialize " + type.getSimpleName(), e);
        }
    }
}
