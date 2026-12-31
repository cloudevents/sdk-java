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
package io.cloudevents.spring.messaging;

import io.cloudevents.CloudEvent;
import io.cloudevents.CloudEventContext;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.CloudEventUtils;
import io.cloudevents.core.format.EventFormat;
import io.cloudevents.core.message.MessageReader;
import io.cloudevents.core.message.impl.GenericStructuredMessageReader;
import io.cloudevents.core.message.impl.MessageUtils;
import io.cloudevents.core.provider.EventFormatProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.converter.MessageConverter;

import java.nio.charset.StandardCharsets;

/**
 * A {@link MessageConverter} that can translate to and from a {@link Message
 * Message&lt;byte[]>} or {@link Message Message&lt;String>} and a {@link CloudEvent}. The
 * {@link CloudEventContext} is canonicalized, with key names given a {@code ce-} prefix in the
 * {@link MessageHeaders}. Messages with the header names of the Kafka protocol binding
 * ({@code ce_} prefix and {@code content-type}) can be read too. Use {@link #forKafka()} to
 * write them.
 *
 * @author Dave Syer
 */
public class CloudEventMessageConverter implements MessageConverter {

	private final boolean kafka;

	public CloudEventMessageConverter() {
		this(false);
	}

	private CloudEventMessageConverter(boolean kafka) {
		this.kafka = kafka;
	}

	/**
	 * Create a converter for messages that are sent to Kafka. It writes the header names of the
	 * Kafka protocol binding, so that every CloudEvents consumer can read the records. It reads the
	 * same messages as the default converter. Headers with a {@code ce-} or {@code ce_} prefix and
	 * {@code content-type} are not copied from the input headers, only the event sets them.
	 *
	 * @return a converter that writes {@code ce_} headers and {@code content-type}
	 */
	public static CloudEventMessageConverter forKafka() {
		return new CloudEventMessageConverter(true);
	}

	@Override
	public Object fromMessage(Message<?> message, Class<?> targetClass) {
		if (CloudEvent.class.isAssignableFrom(targetClass)) {
			return createMessageReader(message).toEvent();
		}
		return null;
	}

	@Override
	public Message<?> toMessage(Object payload, MessageHeaders headers) {
		if (payload instanceof CloudEvent event) {
			return CloudEventUtils.toReader(event).read(new MessageBuilderMessageWriter(headers, kafka));
		}
		return null;
	}

	private MessageReader createMessageReader(Message<?> message) {
		return MessageUtils.parseStructuredOrBinaryMessage( //
				() -> contentType(message.getHeaders()), //
				format -> structuredMessageReader(message, format), //
				() -> version(message.getHeaders()), //
				version -> binaryMessageReader(message, version) //
		);
	}

	private String version(MessageHeaders message) {
		return CloudEventsHeaders.firstValue(message, CloudEventsHeaders.SPEC_VERSION,
				CloudEventsHeaders.KAFKA_SPEC_VERSION);
	}

	private MessageReader binaryMessageReader(Message<?> message, SpecVersion version) {
		// One naming per message, so a stray header of the other one can't change the event
		boolean kafka = message.getHeaders().get(CloudEventsHeaders.SPEC_VERSION) == null;
		return new MessageBinaryMessageReader(version, message.getHeaders(), getBinaryData(message), kafka);
	}

	private MessageReader structuredMessageReader(Message<?> message, EventFormat format) {
		return new GenericStructuredMessageReader(format, getBinaryData(message));
	}

	private String contentType(MessageHeaders message) {
		String contentType = CloudEventsHeaders.firstValue(message, MessageHeaders.CONTENT_TYPE,
				CloudEventsHeaders.CONTENT_TYPE);
		if (message.get(CloudEventsHeaders.SPEC_VERSION) != null || isEventFormat(contentType)) {
			return contentType;
		}
		// Spring Cloud Stream adds a default contentType, which must not hide the one from Kafka
		return CloudEventsHeaders.firstValue(message, CloudEventsHeaders.KAFKA_CONTENT_TYPE,
				MessageHeaders.CONTENT_TYPE, CloudEventsHeaders.CONTENT_TYPE);
	}

	private boolean isEventFormat(String contentType) {
		return contentType != null && EventFormatProvider.getInstance().resolveFormat(contentType) != null;
	}

	private byte[] getBinaryData(Message<?> message) {
		Object payload = message.getPayload();
		if (payload instanceof byte[] bytes) {
			return bytes;
		}
		else if (payload instanceof String string) {
			return string.getBytes(StandardCharsets.UTF_8);
		}
		return null;
	}

}
