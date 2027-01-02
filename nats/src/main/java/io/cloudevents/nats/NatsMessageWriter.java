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
import io.cloudevents.core.format.ContentType;
import io.cloudevents.core.format.EventFormat;
import io.cloudevents.core.message.MessageWriter;
import io.cloudevents.core.v1.CloudEventV1;
import io.cloudevents.rw.CloudEventContextWriter;
import io.cloudevents.rw.CloudEventRWException;
import io.cloudevents.rw.CloudEventWriter;
import io.nats.client.Message;
import io.nats.client.impl.Headers;
import io.nats.client.impl.NatsMessage;

import static io.cloudevents.nats.NatsMessageFactory.CONTENT_TYPE;
import static io.cloudevents.nats.NatsMessageFactory.PREFIX;

record NatsMessageWriter(String subject) implements MessageWriter<CloudEventWriter<Message>, Message> {
    @Override
    public Message setEvent(EventFormat format, byte[] value) {
        if (!ContentType.JSON.value().equalsIgnoreCase(format.serializedContentType())) {
            throw CloudEventRWException.newUnknownEncodingException();
        }
        Headers headers = new Headers().put(CONTENT_TYPE, ContentType.JSON.value());
        return new NatsMessage(subject, null, headers, value);
    }

    @Override
    public CloudEventWriter<Message> create(SpecVersion version) {
        Headers headers = new Headers().put(PREFIX + CloudEventV1.SPECVERSION, version.toString());
        return new CloudEventWriter<>() {
            @Override
            public CloudEventContextWriter withContextAttribute(String name, String value) {
                if (CloudEventV1.SPECVERSION.equals(name)) {
                    throw new IllegalArgumentException("The writer already has a specversion");
                }
                headers.put(PREFIX + name, NatsHeaderValue.encode(name, value));
                return this;
            }

            @Override
            public Message end(CloudEventData data) {
                return new NatsMessage(subject, null, headers, data.toBytes());
            }

            @Override
            public Message end() {
                return new NatsMessage(subject, null, headers, null);
            }
        };
    }
}
