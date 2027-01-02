/*
 * Copyright 2018-Present The CloudEvents Authors
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package io.cloudevents.nats;

import io.cloudevents.CloudEventData;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.core.format.ContentType;
import io.cloudevents.core.message.MessageReader;
import io.cloudevents.core.message.MessageWriter;
import io.cloudevents.core.message.impl.BaseBinaryMessageReader;
import io.cloudevents.core.message.impl.GenericStructuredMessageReader;
import io.cloudevents.core.v1.CloudEventV1;
import io.cloudevents.rw.CloudEventDataMapper;
import io.cloudevents.rw.CloudEventRWException;
import io.cloudevents.rw.CloudEventWriter;
import io.cloudevents.rw.CloudEventWriterFactory;
import io.nats.client.Message;
import io.nats.client.impl.Headers;
import io.nats.client.support.Validator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static io.cloudevents.rw.CloudEventRWException.newUnknownEncodingException;

/**
 * Adapts Core NATS and JetStream messages to the CloudEvents message API.
 * The caller owns the connection, subscriptions and JetStream acknowledgements.
 */
public final class NatsMessageFactory {
    static final String CONTENT_TYPE = "Content-Type";
    static final String PREFIX = "ce-";

    private NatsMessageFactory() {
    }

    /**
     * Reads a structured JSON or binary event. Headerless messages use the
     * structured JSON mapping from the CloudEvents 1.0.2 NATS binding.
     *
     * @param message the received NATS message
     * @return a reader for this message
     * @throws CloudEventRWException if the encoding or CloudEvents headers are invalid
     */
    public static MessageReader createReader(Message message) {
        if (message.isStatusMessage()) {
            throw newUnknownEncodingException();
        }
        byte[] body = message.getData();
        if (!message.hasHeaders()) {
            return jsonReader(body);
        }
        Headers headers = message.getHeaders();
        List<String> types = headers.getIgnoreCase(CONTENT_TYPE);
        if (types != null) {
            String mediaType = singleValue(CONTENT_TYPE, types).split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
            if (mediaType.equals(ContentType.JSON.value()) || mediaType.equals("application/cloudevents")) {
                return jsonReader(body);
            }
            if (mediaType.startsWith("application/cloudevents")) {
                throw newUnknownEncodingException();
            }
        }

        Map<String, String> attributes = new LinkedHashMap<>();
        headers.forEach((key, values) -> {
            if (key.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
                String name = key.substring(PREFIX.length()).toLowerCase(Locale.ROOT);
                if (name.isEmpty() || attributes.containsKey(name)) {
                    throw CloudEventRWException.newInvalidAttributeName(key);
                }
                attributes.put(name, NatsHeaderValue.decode(name, singleValue(key, values)));
            }
        });
        String version = attributes.remove(CloudEventV1.SPECVERSION);
        if (version == null) {
            throw newUnknownEncodingException();
        }
        SpecVersion specVersion = SpecVersion.parse(version);
        return new BaseBinaryMessageReader() {
            @Override
            public <W extends CloudEventWriter<R>, R> R read(CloudEventWriterFactory<W, R> factory,
                                                             CloudEventDataMapper<? extends CloudEventData> mapper) {
                W writer = factory.create(specVersion);
                attributes.forEach(writer::withContextAttribute);
                // NATS represents absent data and a zero-byte payload identically.
                return body.length == 0 ? writer.end() : writer.end(mapper.map(BytesCloudEventData.wrap(body)));
            }
        };
    }

    private static String singleValue(String key, List<String> values) {
        if (values.size() != 1) {
            throw CloudEventRWException.newInvalidAttributeValue(key, values, null);
        }
        return values.get(0);
    }

    private static MessageReader jsonReader(byte[] body) {
        MessageReader reader = GenericStructuredMessageReader.fromContentType(ContentType.JSON.value(), body);
        if (reader == null) {
            throw newUnknownEncodingException();
        }
        return reader;
    }

    /**
     * Creates a reusable writer. The NATS routing subject is independent of
     * the optional CloudEvents subject attribute.
     *
     * @param subject the subject to publish to
     * @return a writer for Core NATS or JetStream
     * @throws IllegalArgumentException if the subject is invalid or contains a wildcard
     */
    public static MessageWriter<CloudEventWriter<Message>, Message> createWriter(String subject) {
        Validator.validateSubjectStrict(subject, true);
        if (subject.indexOf('*') >= 0 || subject.indexOf('>') >= 0) {
            throw new IllegalArgumentException("A publish subject cannot contain wildcards");
        }
        return new NatsMessageWriter(subject);
    }
}
