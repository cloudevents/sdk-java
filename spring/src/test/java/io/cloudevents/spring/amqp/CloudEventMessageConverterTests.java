/*
 * Copyright 2019-Present The CloudEvents Authors.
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
import io.cloudevents.SpecVersion;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.rw.CloudEventRWException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConversionException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * @author Lars Michele
 */
class CloudEventMessageConverterTests {

	private static final String JSON = "{\"specversion\":\"1.0\","
		+ "\"id\":\"12345\","
		+ "\"source\":\"https://spring.io/events\","
		+ "\"type\":\"io.spring.event\","
		+ "\"datacontenttype\":\"application/json\","
		+ "\"data\":{\"value\":\"Dave\"}"
		+ "}";

	private final CloudEventMessageConverter converter = new CloudEventMessageConverter();

	@Test
	void noSpecVersion() {
		Message message = MessageBuilder.withBody(new byte[0]).build();
		assertThatExceptionOfType(CloudEventRWException.class).isThrownBy(() -> converter.fromMessage(message));
	}

	@Test
	void notValidCloudEvent() {
		Message message = MessageBuilder.withBody(new byte[0]).setHeader("cloudEvents:specversion", "1.0").build();
		assertThatExceptionOfType(CloudEventRWException.class).isThrownBy(() -> converter.fromMessage(message));
	}

	@Test
	void validCloudEvent() {
		Message message = MessageBuilder.withBody(new byte[0]).setHeader("cloudEvents:specversion", "1.0")
			.setHeader("cloudEvents:id", "12345").setHeader("cloudEvents:source", "https://spring.io/events")
			.setHeader("cloudEvents:type", "io.spring.event").build();
		CloudEvent event = converter.fromMessage(message);
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
		assertThat(event.getData()).isNull();
		assertThat(event.getDataContentType()).isNull();
	}

	@Test
	void structuredCloudEvent() {
		byte[] payload = JSON.getBytes(StandardCharsets.UTF_8);
		Message message = MessageBuilder.withBody(payload)
			.setContentType("application/cloudevents+json").build();
		CloudEvent event = converter.fromMessage(message);
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
	}

	@Test
	void fromCloudEvent() {
		CloudEvent attributes = CloudEventBuilder.v1().withId("A234-1234-1234")
			.withSource(URI.create("https://spring.io/")).withType("org.springframework")
			.withData("hello".getBytes(StandardCharsets.UTF_8)).build();
		Message message = converter.toMessage(attributes, new MessageProperties());
		Map<String, ?> headers = message.getMessageProperties().getHeaders();
		assertThat(headers.get("cloudEvents:id")).isEqualTo("A234-1234-1234");
		assertThat(headers.get("cloudEvents:specversion")).isEqualTo("1.0");
		assertThat(headers.get("cloudEvents:source")).isEqualTo("https://spring.io/");
		assertThat(headers.get("cloudEvents:type")).isEqualTo("org.springframework");
		assertThat(message.getBody()).isEqualTo("hello".getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void preservesExplicitEmptyPayload() {
		CloudEvent event = CloudEventBuilder.v1().withId("empty").withType("test")
			.withSource(URI.create("/test")).withData("text/plain", new byte[0]).build();
		Message message = converter.toMessage(event, new MessageProperties());
		CloudEvent restored = converter.fromMessage(message);
		assertThat(restored.getId()).isEqualTo("empty");
		assertThat(restored.getData()).isNull();
		assertThat(restored.getDataContentType()).isEqualTo("text/plain");
	}

	@Test
	void doesNotReuseStructuredContentTypeForBinaryEvents() {
		MessageProperties properties = new MessageProperties();
		properties.setContentType("application/cloudevents+json");
		CloudEvent event = CloudEventBuilder.v1().withId("no-data").withType("test")
			.withSource(URI.create("/test")).build();
		Message message = converter.toMessage(event, properties);
		assertThat(message.getBody()).isEmpty();
		assertThat(message.getMessageProperties().getContentType()).isNull();
		assertThat(converter.fromMessage(message).getId()).isEqualTo("no-data");
		assertThat(properties.getContentType()).isEqualTo("application/cloudevents+json");
	}

	@Test
	void ignoresBinaryHeadersOnStructuredInput() {
		Message message = MessageBuilder.withBody(JSON.getBytes(StandardCharsets.UTF_8))
			.setContentType("application/cloudevents+json; charset=utf-8")
			.setHeader("cloudEvents_specversion", "0.3")
			.setHeader("cloudEvents:specversion", "1.0")
			.build();
		assertThat(converter.fromMessage(message).getId()).isEqualTo("12345");
	}

	@Test
	void fromNonCloudEvent() {
		assertThatThrownBy(() -> converter.toMessage(new byte[0], new MessageProperties()))
			.isInstanceOf(MessageConversionException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = {"cloudEvents_", "cloudEvents:"})
	void readsBinaryProperties(String prefix) {
		Message message = MessageBuilder.withBody(new byte[]{0, -1})
			.setContentType("application/custom")
			.setHeader(prefix + "specversion", "1.0")
			.setHeader(prefix + "id", "1")
			.setHeader(prefix + "source", "/amqp")
			.setHeader(prefix + "type", "example")
			.setHeader(prefix + "region", "eu")
			.setHeader("unrelated", "ignore")
			.build();

		CloudEvent event = converter.fromMessage(message);
		assertThat(event.getDataContentType()).isEqualTo("application/custom");
		assertThat(event.getData().toBytes()).containsExactly(0, -1);
		assertThat(event.getExtensionNames()).containsExactly("region");
		assertThat(event.getExtension("region")).isEqualTo("eu");
	}

	@ParameterizedTest
	@ValueSource(strings = {"cloudEvents_", "cloudEvents:"})
	void readsNativeTimestampHeaders(String prefix) {
		Instant time = Instant.parse("2025-01-02T03:04:05.678Z");
		Message message = MessageBuilder.withBody(new byte[0])
			.setHeader(prefix + "specversion", "1.0")
			.setHeader(prefix + "id", "1")
			.setHeader(prefix + "source", "/amqp")
			.setHeader(prefix + "type", "example")
			.setHeader(prefix + "time", Date.from(time))
			.setHeader(prefix + "expires", Date.from(Instant.EPOCH))
			.build();

		CloudEvent event = converter.fromMessage(message);

		assertThat(event.getTime()).isEqualTo(time.atOffset(ZoneOffset.UTC));
		assertThat(event.getExtension("expires")).isEqualTo("1970-01-01T00:00:00Z");
	}

	@Test
	void preservesMessagePropertiesWithoutMutatingTheCaller() {
		MessageProperties properties = new MessageProperties();
		properties.setCorrelationId("correlation");
		properties.setMessageId("message");
		properties.setHeader("trace", "abc");
		properties.setHeader("cloudEvents_subject", "stale");
		properties.setHeader("cloudEvents:id", "old");
		CloudEvent source = CloudEventBuilder.v1().withId("event")
			.withSource(URI.create("/source")).withType("example")
			.withData("text/plain", new byte[]{1, 2}).withExtension("region", "uk").build();

		Message message = converter.toMessage(source, properties);
		MessageProperties actual = message.getMessageProperties();
		assertThat(actual.getCorrelationId()).isEqualTo("correlation");
		assertThat(actual.getMessageId()).isEqualTo("message");
		assertThat(actual.getContentLength()).isEqualTo(2);
		assertThat(actual.getContentType()).isEqualTo("text/plain");
		assertThat(actual.getHeaders()).containsEntry("trace", "abc")
			.doesNotContainKeys("cloudEvents:datacontenttype", "cloudEvents_subject");
		assertThat(converter.fromMessage(message)).isEqualTo(source);
		assertThat(properties.getHeaders()).containsEntry("cloudEvents:id", "old")
			.containsEntry("cloudEvents_subject", "stale");
	}

	@ParameterizedTest
	@ValueSource(strings = {"id", "specversion"})
	void rejectsConflictingAttributes(String name) {
		Message message = MessageBuilder.withBody(new byte[0])
			.setHeader("cloudEvents:specversion", "1.0")
			.setHeader("cloudEvents:id", "1")
			.setHeader("cloudEvents:source", "/amqp")
			.setHeader("cloudEvents:type", "example")
			.setHeader("cloudEvents_" + name, "0.3")
			.build();

		assertThatThrownBy(() -> converter.fromMessage(message))
			.isInstanceOf(CloudEventRWException.class).hasMessageContaining(name);
	}

	@Test
	void acceptsMatchingAttributesAndPreservesV03() {
		Message message = MessageBuilder.withBody(new byte[]{1})
			.setHeader("cloudEvents:specversion", "0.3")
			.setHeader("cloudEvents_id", "1")
			.setHeader("cloudEvents:id", "1")
			.setHeader("cloudEvents:source", "/amqp")
			.setHeader("cloudEvents:type", "example")
			.build();
		CloudEvent event = converter.fromMessage(message);
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V03);
		assertThat(converter.fromMessage(converter.toMessage(event, new MessageProperties())))
			.isEqualTo(event);
	}
}
