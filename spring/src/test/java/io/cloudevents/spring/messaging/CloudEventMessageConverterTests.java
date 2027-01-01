/*
 * Copyright 2019-2019 the original author or authors.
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

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

import io.cloudevents.CloudEvent;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.message.impl.GenericStructuredMessageReader;
import io.cloudevents.rw.CloudEventRWException;
import org.junit.jupiter.api.Test;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.support.MessageBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * @author Dave Syer
 *
 */
class CloudEventMessageConverterTests {

	private static final String JSON = "{\"specversion\":\"1.0\"," //
			+ "\"id\":\"12345\"," //
			+ "\"source\":\"https://spring.io/events\"," //
			+ "\"type\":\"io.spring.event\"," //
			+ "\"datacontenttype\":\"application/json\"," //
			+ "\"data\":{\"value\":\"Dave\"}" //
			+ "}";

	private CloudEventMessageConverter converter = new CloudEventMessageConverter();

	private static MessageBuilder<byte[]> kafkaMessage() {
		return MessageBuilder.withPayload(bytes("hello")).setHeader("ce_specversion", bytes("1.0"))
				.setHeader("ce_id", bytes("12345")).setHeader("ce_source", bytes("https://spring.io/events"))
				.setHeader("ce_type", bytes("io.spring.event"));
	}

	private static byte[] bytes(String value) {
		return value.getBytes(StandardCharsets.UTF_8);
	}

	@Test
	void noSpecVersion() {
		Message<?> message = MessageBuilder.withPayload(new byte[0]).build();
		assertThatExceptionOfType(CloudEventRWException.class).isThrownBy(() -> {
			assertThat(converter.fromMessage(message, CloudEvent.class)).isNull();
		});
	}

	@Test
	void notValidCloudEvent() {
		Message<?> message = MessageBuilder.withPayload(new byte[0]).setHeader("ce-specversion", "1.0").build();
		assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> {
			assertThat(converter.fromMessage(message, CloudEvent.class)).isNull();
		});
	}

	@Test
	void targetNotCloudEvent() {
		Message<?> message = MessageBuilder.withPayload(new byte[0]).build();
		assertThat(converter.fromMessage(message, String.class)).isNull();
	}

	@Test
	void validCloudEvent() {
		Message<?> message = MessageBuilder.withPayload(new byte[0]).setHeader("ce-specversion", "1.0")
				.setHeader("ce-id", "12345").setHeader("ce-source", "https://spring.io/events")
				.setHeader("ce-type", "io.spring.event").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event).isNotNull();
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
	}

	@Test
	void structuredCloudEvent() {
		byte[] payload = JSON.getBytes(StandardCharsets.UTF_8);
		Message<?> message = MessageBuilder.withPayload(payload)
				.setHeader(MessageHeaders.CONTENT_TYPE, "application/cloudevents+json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event).isNotNull();
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
	}

	@Test
	void structuredCloudEventStringPayload() {
		Message<?> message = MessageBuilder.withPayload(JSON)
				.setHeader(MessageHeaders.CONTENT_TYPE, "application/cloudevents+json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event).isNotNull();
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
	}

	@Test
	void structuredCloudEventFromKafka() {
		Message<?> message = MessageBuilder.withPayload(bytes(JSON))
				.setHeader("content-type", bytes("application/cloudevents+json")).build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
		assertThat(event.getDataContentType()).isEqualTo("application/json");
	}

	@Test
	void structuredCloudEventFromKafkaWithDefaultContentType() {
		Message<?> message = MessageBuilder.withPayload(bytes(JSON))
				.setHeader("content-type", bytes("application/cloudevents+json"))
				.setHeader(MessageHeaders.CONTENT_TYPE, "application/json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getId()).isEqualTo("12345");
	}

	@Test
	void structuredContentTypeWinsOverKafkaContentType() {
		Message<?> message = MessageBuilder.withPayload(bytes(JSON))
				.setHeader(MessageHeaders.CONTENT_TYPE, "application/cloudevents+json")
				.setHeader("content-type", "application/json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getId()).isEqualTo("12345");
	}

	@Test
	void binaryCloudEventFromKafka() {
		Message<?> message = kafkaMessage().setHeader("ce_subject", bytes("caf\u00e9")).setHeader("ce_ext", bytes("1"))
				.setHeader("content-type", bytes("text/plain")).build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getSource()).isEqualTo(URI.create("https://spring.io/events"));
		assertThat(event.getType()).isEqualTo("io.spring.event");
		assertThat(event.getSubject()).isEqualTo("caf\u00e9");
		assertThat(event.getExtension("ext")).isEqualTo("1");
		assertThat(event.getDataContentType()).isEqualTo("text/plain");
		assertThat(event.getData().toBytes()).isEqualTo(bytes("hello"));
	}

	@Test
	void kafkaContentTypeWinsInKafkaMessage() {
		Message<?> message = kafkaMessage().setHeader("content-type", bytes("text/plain"))
				.setHeader(MessageHeaders.CONTENT_TYPE, "application/json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getDataContentType()).isEqualTo("text/plain");
	}

	@Test
	void contentTypeUsedInKafkaMessageWithoutKafkaContentType() {
		Message<?> message = kafkaMessage().setHeader(MessageHeaders.CONTENT_TYPE, "application/json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getDataContentType()).isEqualTo("application/json");
	}

	@Test
	void unsupportedEventFormatInKafkaMessage() {
		Message<?> message = kafkaMessage().setHeader(MessageHeaders.CONTENT_TYPE, "application/cloudevents+foo").build();
		assertThatExceptionOfType(CloudEventRWException.class)
				.isThrownBy(() -> converter.fromMessage(message, CloudEvent.class));
	}

	@Test
	void canonicalHeadersIgnoredInKafkaMessage() {
		Message<?> message = kafkaMessage().setHeader("ce-id", "other").setHeader("ce-ext", "x").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getExtensionNames()).isEmpty();
	}

	@Test
	void kafkaHeadersIgnoredInCanonicalMessage() {
		Message<?> message = MessageBuilder.withPayload(new byte[0]).setHeader("ce-specversion", "1.0")
				.setHeader("ce-id", "12345").setHeader("ce-source", "https://spring.io/events")
				.setHeader("ce-type", "io.spring.event")
				.setHeader("ce_specversion", "0.3").setHeader("ce_id", "other").setHeader("ce_not_an_attribute", "x")
				.setHeader("content-type", "application/cloudevents+json").build();
		CloudEvent event = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(event.getSpecVersion()).isEqualTo(SpecVersion.V1);
		assertThat(event.getId()).isEqualTo("12345");
		assertThat(event.getDataContentType()).isNull();
		assertThat(event.getExtensionNames()).isEmpty();
	}

	@Test
	void fromCloudEvent() {
		CloudEvent attributes = CloudEventBuilder.v1().withId("A234-1234-1234")
				.withSource(URI.create("https://spring.io/")).withType("org.springframework")
				.withData("hello".getBytes(StandardCharsets.UTF_8)).build();
		Message<?> message = converter.toMessage(attributes, new MessageHeaders(Collections.emptyMap()));
		Map<String, ?> headers = message.getHeaders();
		assertThat(headers.get("ce-id")).isEqualTo("A234-1234-1234");
		assertThat(headers.get("ce-specversion")).isEqualTo("1.0");
		assertThat(headers.get("ce-source")).isEqualTo("https://spring.io/");
		assertThat(headers.get("ce-type")).isEqualTo("org.springframework");
		assertThat("hello".getBytes(StandardCharsets.UTF_8).equals(message.getPayload()));
	}

	@Test
	void fromCloudEventForKafka() {
		CloudEvent event = CloudEventBuilder.v1().withId("A234-1234-1234").withSource(URI.create("https://spring.io/"))
				.withType("org.springframework").withExtension("ext", "1").withData("application/json", bytes("{}")).build();
		Message<?> message = CloudEventMessageConverter.forKafka().toMessage(event, null);
		assertThat(message.getHeaders()).containsEntry("ce_specversion", "1.0").containsEntry("ce_id", "A234-1234-1234")
				.containsEntry("ce_source", "https://spring.io/").containsEntry("ce_type", "org.springframework")
				.containsEntry("ce_ext", "1").containsEntry("content-type", "application/json")
				.doesNotContainKey("ce_datacontenttype");
		assertThat(message.getHeaders().keySet()).noneMatch(name -> name.startsWith("ce-"));
		assertThat(message.getPayload()).isEqualTo(bytes("{}"));
		assertThat(converter.fromMessage(message, CloudEvent.class)).isEqualTo(event);
	}

	@Test
	void forKafkaDropsHeadersOfReceivedEvent() {
		CloudEvent event = CloudEventBuilder.v1().withId("new").withSource(URI.create("https://spring.io/"))
				.withType("org.springframework").build();
		Map<String, Object> received = Map.of("ce-specversion", "1.0", "ce-id", "old", "ce_old", "x", "content-type",
				"application/json", "other", "kept");
		Message<?> message = CloudEventMessageConverter.forKafka().toMessage(event, new MessageHeaders(received));
		assertThat(message.getHeaders()).containsEntry("ce_id", "new").containsEntry("other", "kept")
				.doesNotContainKeys("ce-specversion", "ce-id", "ce_old", "content-type");
	}

	@Test
	void forKafkaDropsHeadersInAnyCase() {
		CloudEvent event = CloudEventBuilder.v1().withId("new").withSource(URI.create("https://spring.io/"))
				.withType("org.springframework").build();
		Map<String, Object> received = Map.of("Ce-Id", "old", "CE_OLD", "x", "Content-Type", "application/json");
		Message<?> message = CloudEventMessageConverter.forKafka().toMessage(event, new MessageHeaders(received));
		assertThat(message.getHeaders()).containsEntry("ce_id", "new").doesNotContainKeys("Ce-Id", "CE_OLD",
				"Content-Type");
	}

	@Test
	void structuredEventForKafka() {
		CloudEvent event = CloudEventBuilder.v1().withId("A234-1234-1234").withSource(URI.create("https://spring.io/"))
				.withType("org.springframework").withData("application/json", bytes("{\"n\":1}")).build();
		Message<?> message = GenericStructuredMessageReader.from(event, "application/cloudevents+json")
				.read(new MessageBuilderMessageWriter(null, true));
		assertThat(message.getHeaders()).containsEntry("content-type", "application/cloudevents+json")
				.doesNotContainKey("ce-datacontenttype");
		CloudEvent read = (CloudEvent) converter.fromMessage(message, CloudEvent.class);
		assertThat(read.getId()).isEqualTo("A234-1234-1234");
		assertThat(read.getData().toBytes()).isEqualTo(event.getData().toBytes());
	}

	@Test
	void fromNonCloudEvent() {
		assertThat(converter.toMessage(new byte[0], new MessageHeaders(Collections.emptyMap()))).isNull();
	}

	// gh-689: toMessage should not throw NPE when the caller provides no headers,
	// e.g. RabbitMessagingTemplate#convertAndSend(String, Object) passes null.
	@Test
	void fromCloudEventWithNullHeaders() {
		CloudEvent attributes = CloudEventBuilder.v1().withId("A234-1234-1234")
				.withSource(URI.create("https://spring.io/")).withType("org.springframework")
				.withData("hello".getBytes(StandardCharsets.UTF_8)).build();
		Message<?> message = converter.toMessage(attributes, null);
		Map<String, ?> headers = message.getHeaders();
		assertThat(headers.get("ce-id")).isEqualTo("A234-1234-1234");
		assertThat(headers.get("ce-specversion")).isEqualTo("1.0");
		assertThat(headers.get("ce-source")).isEqualTo("https://spring.io/");
		assertThat(headers.get("ce-type")).isEqualTo("org.springframework");
	}

}
