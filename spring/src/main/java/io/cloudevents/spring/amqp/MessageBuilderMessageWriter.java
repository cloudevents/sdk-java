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

package io.cloudevents.spring.amqp;

import io.cloudevents.CloudEventData;
import io.cloudevents.SpecVersion;
import io.cloudevents.rw.CloudEventContextWriter;
import io.cloudevents.rw.CloudEventWriter;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.MessagePropertiesBuilder;

import static io.cloudevents.spring.amqp.CloudEventsHeaders.PREFIX;

/**
 * Writes event attributes without modifying the caller's message properties.
 *
 * @author Lars Michele
 */
final class MessageBuilderMessageWriter implements CloudEventWriter<Message> {

    private final MessageProperties properties;

    MessageBuilderMessageWriter(SpecVersion version, MessageProperties source) {
        properties = MessagePropertiesBuilder.fromClonedProperties(source).build();
        properties.getHeaders().keySet().removeIf(CloudEventsHeaders::isEventHeader);
        properties.setContentType(null);
        properties.setHeader(PREFIX + "specversion", version.toString());
    }

    @Override
    public CloudEventContextWriter withContextAttribute(String name, String value) {
        if ("datacontenttype".equals(name)) {
            properties.setContentType(value);
        } else {
            properties.setHeader(PREFIX + name, value);
        }
        return this;
    }

    @Override
    public Message end(CloudEventData value) {
        return message(value.toBytes());
    }

    @Override
    public Message end() {
        return message(new byte[0]);
    }

    private Message message(byte[] body) {
        properties.setContentLength(body.length);
        return new Message(body, properties);
    }
}
