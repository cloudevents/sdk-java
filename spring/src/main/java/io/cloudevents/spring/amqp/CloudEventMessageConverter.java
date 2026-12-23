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

import io.cloudevents.CloudEvent;
import io.cloudevents.core.CloudEventUtils;
import io.cloudevents.core.message.impl.GenericStructuredMessageReader;
import io.cloudevents.core.message.impl.MessageUtils;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;

/**
 * Reads binary and structured CloudEvents and writes binary Spring AMQP messages.
 * Structured input requires an event format matching the message content type.
 *
 * @author Lars Michele
 */
public class CloudEventMessageConverter implements MessageConverter {

	@Override
	public CloudEvent fromMessage(Message message) {
		MessageProperties properties = message.getMessageProperties();
		String contentType = explicitContentType(properties);
		return MessageUtils.parseStructuredOrBinaryMessage(
			() -> contentType,
			format -> new GenericStructuredMessageReader(format, message.getBody()),
			() -> CloudEventsHeaders.attribute(properties, "specversion"),
			version -> new MessageBinaryMessageReader(version, properties, message.getBody(), contentType)
		).toEvent();
	}

	/**
     * Spring AMQP initializes content type to {@code application/octet-stream}.
     * Treat that default as unset so it does not become a CloudEvent datacontenttype.
     */
	static String explicitContentType(MessageProperties properties) {
		String contentType = properties.getContentType();
		if (contentType == null || MessageProperties.DEFAULT_CONTENT_TYPE.equals(contentType)) {
			return null;
		}
		return contentType;
	}

	@Override
	public Message toMessage(Object object, MessageProperties properties) {
		if (!(object instanceof CloudEvent event)) {
			throw new MessageConversionException("Expected a CloudEvent");
		}
		MessageProperties source = properties == null ? new MessageProperties() : properties;
		return CloudEventUtils.toReader(event).read(version -> new MessageBuilderMessageWriter(version, source));
	}
}
