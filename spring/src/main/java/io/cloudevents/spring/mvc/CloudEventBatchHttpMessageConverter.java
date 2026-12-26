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
import io.cloudevents.core.format.BatchEventFormat;
import io.cloudevents.core.format.EventDeserializationException;
import io.cloudevents.core.format.EventSerializationException;
import org.jspecify.annotations.Nullable;
import org.springframework.core.GenericTypeResolver;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractSmartHttpMessageConverter;
import org.springframework.http.converter.GenericHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes HTTP batches declared as {@code Collection<CloudEvent>},
 * such as {@code List<CloudEvent>}, {@code Collection<CloudEvent>} or
 * {@code ArrayList<CloudEvent>}. Reading produces an {@code ArrayList}, so the
 * declared parameter type must be able to accept one.
 * Register before general-purpose JSON converters.
 */
public final class CloudEventBatchHttpMessageConverter extends AbstractSmartHttpMessageConverter<Collection<CloudEvent>>
    implements GenericHttpMessageConverter<Collection<CloudEvent>> {

    private final BatchEventFormat format;

    /**
     * @param format the batch format whose media type this converter handles
     */
    public CloudEventBatchHttpMessageConverter(BatchEventFormat format) {
        super(MediaType.parseMediaType(format.batchContentType()));
        this.format = format;
    }

    private static boolean isEventCollection(ResolvableType type) {
        return type.asCollection().resolveGeneric(0) == CloudEvent.class;
    }

    @Override
    public List<MediaType> getSupportedMediaTypes(Class<?> clazz) {
        // MVC checks canWrite with the declared type, then asks for media types
        // using only the runtime class, which may have lost its element type.
        if (!Collection.class.isAssignableFrom(clazz)) {
            return List.of();
        }
        Class<?> element = ResolvableType.forClass(clazz).asCollection().resolveGeneric(0);
        return element == null || element == CloudEvent.class ? getSupportedMediaTypes() : List.of();
    }

    // Clients such as Spring Cloud OpenFeign pass the declared element type only
    // to GenericHttpMessageConverter. Keep type checks and I/O on the same path as MVC.
    @Override
    public boolean canRead(Type type, @Nullable Class<?> contextClass, @Nullable MediaType mediaType) {
        return canRead(resolveType(type, contextClass), mediaType);
    }

    @Override
    public Collection<CloudEvent> read(Type type, @Nullable Class<?> contextClass, HttpInputMessage input)
        throws IOException {
        return read(resolveType(type, contextClass), input, null);
    }

    private static ResolvableType resolveType(Type type, @Nullable Class<?> contextClass) {
        return ResolvableType.forType(contextClass == null ? type : GenericTypeResolver.resolveType(type, contextClass));
    }

    @Override
    public boolean canWrite(@Nullable Type type, Class<?> clazz, @Nullable MediaType mediaType) {
        return canWrite(ResolvableType.forType(type != null ? type : clazz), clazz, mediaType);
    }

    @Override
    public void write(Collection<CloudEvent> events, @Nullable Type type, @Nullable MediaType mediaType,
                      HttpOutputMessage output) throws IOException {
        write(events, ResolvableType.forType(type != null ? type : events.getClass()), mediaType, output, null);
    }

    @Override
    public boolean canRead(ResolvableType type, @Nullable MediaType mediaType) {
        Class<?> raw = type.resolve();
        return raw != null && raw.isAssignableFrom(ArrayList.class) && isEventCollection(type)
            && mediaType != null && canRead(mediaType);
    }

    @Override
    public boolean canWrite(ResolvableType type, Class<?> clazz, @Nullable MediaType mediaType) {
        return isEventCollection(type) && canWrite(mediaType);
    }

    @Override
    public Collection<CloudEvent> read(ResolvableType type, HttpInputMessage input, @Nullable Map<String, Object> hints)
        throws IOException {
        try {
            List<CloudEvent> events = format.deserializeBatch(input.getBody().readAllBytes());
            if (!BatchEventFormat.hasSameSpecVersion(events)) {
                throw new HttpMessageNotReadableException("Expected non-null events with the same specversion", input);
            }
            return new ArrayList<>(events);
        } catch (EventDeserializationException e) {
            throw new HttpMessageNotReadableException("Invalid CloudEvents batch", e, input);
        }
    }

    @Override
    protected void writeInternal(Collection<CloudEvent> events, ResolvableType type, HttpOutputMessage output,
                                 @Nullable Map<String, Object> hints) throws IOException {
        if (!BatchEventFormat.hasSameSpecVersion(events)) {
            throw new HttpMessageNotWritableException("Expected non-null events with the same specversion");
        }
        try {
            output.getBody().write(format.serializeBatch(new ArrayList<>(events)));
        } catch (EventSerializationException e) {
            throw new HttpMessageNotWritableException("Cannot serialize CloudEvents batch", e);
        }
    }
}
