/*
 * Copyright 2020-Present The CloudEvents Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.cloudevents.spring.mvc;

import io.cloudevents.CloudEvent;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.format.BatchEventFormat;
import io.cloudevents.core.format.EventDeserializationException;
import io.cloudevents.core.format.EventSerializationException;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractSmartHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes HTTP batches declared as {@code List<CloudEvent>}.
 * Register before general-purpose JSON converters.
 */
public final class CloudEventBatchHttpMessageConverter extends AbstractSmartHttpMessageConverter<List<CloudEvent>> {

    private final BatchEventFormat format;

    /**
     * @param format the batch format whose media type this converter handles
     */
    public CloudEventBatchHttpMessageConverter(BatchEventFormat format) {
        super(MediaType.parseMediaType(format.batchContentType()));
        this.format = format;
    }

    private static boolean isEventList(ResolvableType type) {
        return type.resolve() == List.class && type.resolveGeneric(0) == CloudEvent.class;
    }

    @Override
    public boolean canRead(ResolvableType type, @Nullable MediaType mediaType) {
        return isEventList(type) && mediaType != null && canRead(mediaType);
    }

    @Override
    public boolean canWrite(ResolvableType type, Class<?> clazz, @Nullable MediaType mediaType) {
        return isEventList(type) && canWrite(mediaType);
    }

    @Override
    public List<CloudEvent> read(ResolvableType type, HttpInputMessage input, @Nullable Map<String, Object> hints)
        throws IOException {
        try {
            List<CloudEvent> events = format.deserializeBatch(input.getBody().readAllBytes());
            if (!hasSameSpecVersion(events)) {
                throw new HttpMessageNotReadableException("Expected non-null events with the same specversion", input);
            }
            return events;
        } catch (EventDeserializationException e) {
            throw new HttpMessageNotReadableException("Invalid CloudEvents batch", e, input);
        }
    }

    @Override
    protected void writeInternal(List<CloudEvent> events, ResolvableType type, HttpOutputMessage output,
                                 @Nullable Map<String, Object> hints) throws IOException {
        if (!hasSameSpecVersion(events)) {
            throw new HttpMessageNotWritableException("Expected non-null events with the same specversion");
        }
        try {
            output.getBody().write(format.serializeBatch(events));
        } catch (EventSerializationException e) {
            throw new HttpMessageNotWritableException("Cannot serialize CloudEvents batch", e);
        }
    }

    private static boolean hasSameSpecVersion(List<CloudEvent> events) {
        SpecVersion version = null;
        for (CloudEvent event : events) {
            if (event == null || (version != null && event.getSpecVersion() != version)) {
                return false;
            }
            version = event.getSpecVersion();
        }
        return true;
    }
}
