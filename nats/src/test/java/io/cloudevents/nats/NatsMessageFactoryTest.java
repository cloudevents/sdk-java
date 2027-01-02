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

import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.core.message.Encoding;
import io.cloudevents.core.message.MessageReader;
import io.cloudevents.core.mock.CSVFormat;
import io.cloudevents.core.test.Data;
import io.cloudevents.jackson.JsonFormat;
import io.cloudevents.rw.CloudEventRWException;
import io.nats.client.Message;
import io.nats.client.impl.Headers;
import io.nats.client.impl.NatsMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;

import static io.cloudevents.nats.NatsMessageFactory.createReader;
import static io.cloudevents.nats.NatsMessageFactory.createWriter;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NatsMessageFactoryTest {
    private static final String TOPIC = "orders.created";
    private static final JsonFormat JSON = new JsonFormat();

    @ParameterizedTest
    @MethodSource("io.cloudevents.core.test.Data#allEventsWithStringExtensions")
    void binaryRoundTrip(CloudEvent event) {
        Message message = createWriter(TOPIC).writeBinary(event);
        assertThat(message.getSubject()).isEqualTo(TOPIC);
        assertThat(message.getHeaders().getFirst("ce-specversion")).isEqualTo(event.getSpecVersion().toString());
        assertThat(message.getHeaders().containsKeyIgnoreCase("Content-Type")).isFalse();
        MessageReader reader = createReader(message);
        assertThat(reader.getEncoding()).isEqualTo(Encoding.BINARY);
        assertThat(reader.toEvent()).isEqualTo(event);
    }

    @ParameterizedTest
    @MethodSource("io.cloudevents.core.test.Data#allEventsWithStringExtensions")
    void structuredRoundTrip(CloudEvent event) {
        Message message = createWriter(TOPIC).writeStructured(event, JsonFormat.CONTENT_TYPE);
        assertThat(message.getSubject()).isEqualTo(TOPIC);
        assertThat(message.getHeaders().keySet()).containsExactly("Content-Type");
        assertThat(message.getHeaders().getFirst("Content-Type")).isEqualTo(JsonFormat.CONTENT_TYPE);
        assertThat(message.getData()).isEqualTo(JSON.serialize(event));
        MessageReader reader = createReader(message);
        assertThat(reader.getEncoding()).isEqualTo(Encoding.STRUCTURED);
        assertThat(reader.toEvent(data -> BytesCloudEventData.wrap(data.toBytes()))).isEqualTo(event);
    }

    @Test
    void writesCanonicalBinaryHeadersAndLeavesDataUntouched() {
        CloudEvent event = CloudEventBuilder.v1(Data.V1_MIN)
            .withSubject("订单 42")
            .withData("application/octet-stream", Data.BINARY_VALUE)
            .withExtension("bytes", Data.BINARY_VALUE)
            .withExtension("attempt", 3)
            .withExtension("success", true)
            .build();
        Message message = createWriter(TOPIC).writeBinary(event);
        Headers headers = message.getHeaders();
        assertThat(headers.getFirst("ce-subject")).isEqualTo("%E8%AE%A2%E5%8D%95%2042");
        assertThat(headers.getFirst("ce-datacontenttype")).isEqualTo("application/octet-stream");
        assertThat(headers.getFirst("ce-bytes")).isEqualTo("4P8ARKo=");
        assertThat(headers.getFirst("ce-attempt")).isEqualTo("3");
        assertThat(headers.getFirst("ce-success")).isEqualTo("true");
        assertThat(message.getData()).isEqualTo(Data.BINARY_VALUE);
    }

    @Test
    void readsMixedCaseHeadersAndMapsBinaryData() {
        Headers headers = new Headers().put("CE-SpecVersion", "%31.0").put("ce-ID", "a+b")
            .put("Ce-Source", "/items%252F1").put("Ce-Type", "order").put("CE-Tenant", "A%20B")
            .put("ce-datacontenttype", "text/plain").put("Content-Type", "application/json")
            .put("Nats-Msg-Id", "ignored");
        Message message = new NatsMessage(TOPIC, "reply", headers, Data.BINARY_VALUE);
        CloudEvent event = createReader(message).toEvent(data -> {
            assertThat(data.toBytes()).isEqualTo(Data.BINARY_VALUE);
            return BytesCloudEventData.wrap(Data.DATA_TEXT_SERIALIZED);
        });
        assertThat(event.getId()).isEqualTo("a+b");
        assertThat(event.getSource()).isEqualTo(URI.create("/items%2F1"));
        assertThat(event.getDataContentType()).isEqualTo("text/plain");
        assertThat(event.getData().toBytes()).isEqualTo(Data.DATA_TEXT_SERIALIZED);
        assertThat(event.getExtensionNames()).containsExactly("tenant");
        assertThat(event.getExtension("tenant")).isEqualTo("A B");
    }

    @Test
    void readsHeaderlessJsonFromTheOriginalNatsBinding() {
        Message message = new NatsMessage(TOPIC, null, JSON.serialize(Data.V1_MIN));
        assertThat(createReader(message).toEvent()).isEqualTo(Data.V1_MIN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPLICATION/CloudEvents+JSON; charset=utf-8", "application/cloudevents"})
    void structuredContentTakesPrecedenceOverBinaryHeaders(String type) {
        Headers headers = new Headers().put("content-type", type).put("ce-specversion", "unknown");
        Message message = new NatsMessage(TOPIC, null, headers, JSON.serialize(Data.V1_MIN));
        assertThat(createReader(message).toEvent()).isEqualTo(Data.V1_MIN);
    }

    @Test
    void forwardsAMessageWithoutReencodingTheStructuredPayload() {
        byte[] body = JSON.serialize(Data.V1_MIN);
        Message forwarded = createReader(new NatsMessage(TOPIC, null, body)).read(createWriter("next"));
        assertThat(forwarded.getSubject()).isEqualTo("next");
        assertThat(forwarded.getData()).isEqualTo(body);
    }

    @Test
    void reusingAWriterDoesNotLeakHeadersOrData() {
        var writer = createWriter(TOPIC);
        Message first = writer.writeBinary(Data.V1_WITH_JSON_DATA_WITH_EXT_STRING);
        Message second = writer.writeBinary(Data.V03_MIN);
        assertThat(createReader(first).toEvent()).isEqualTo(Data.V1_WITH_JSON_DATA_WITH_EXT_STRING);
        assertThat(second.getHeaders().keySet()).containsExactlyInAnyOrder("ce-id", "ce-type", "ce-source", "ce-specversion");
        assertThat(createReader(second).toEvent(data -> {
            throw new AssertionError("The mapper should not be invoked without a payload");
        })).isEqualTo(Data.V03_MIN);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"orders.*", "orders.>", "orders..created", "orders saved", "orders\r\ncreated"})
    void rejectsInvalidPublishSubjects(String subject) {
        assertThatThrownBy(() -> createWriter(subject)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonJsonStructuredWrites() {
        assertThatThrownBy(() -> createWriter(TOPIC).writeStructured(Data.V1_MIN, CSVFormat.INSTANCE))
            .isInstanceOf(CloudEventRWException.class);
    }

    @Test
    void doesNotInterpretAStatusMessageAsAnEvent() {
        Message status = new NatsMessage(TOPIC, null, JSON.serialize(Data.V1_MIN)) {
            @Override
            public boolean isStatusMessage() {
                return true;
            }
        };
        assertThatThrownBy(() -> createReader(status)).isInstanceOf(CloudEventRWException.class);
    }

    @Test
    void rejectsAmbiguousAttributesAndUnsupportedFormats() {
        assertInvalid(new Headers().put("ce-id", "missing version"));
        assertInvalid(new Headers().put("ce-specversion", "2.0"));
        assertInvalid(new Headers().put("ce-specversion", "1.0", "0.3"));
        assertInvalid(new Headers().put("ce-specversion", "1.0").put("Ce-ID", "a").put("ce-id", "b"));
        assertInvalid(new Headers().put("ce-specversion", "1.0").put("ce-id", "%FF"));
        assertInvalid(new Headers().put("ce-specversion", "1.0").put("ce-", "empty"));
        assertInvalid(new Headers().put("ce-specversion", "1.0").put("Content-Type", "application/cloudevents+unknown"));
        assertInvalid(new Headers().put("Content-Type", JsonFormat.CONTENT_TYPE, "text/plain"));
    }

    private static void assertInvalid(Headers headers) {
        assertThatThrownBy(() -> createReader(new NatsMessage(TOPIC, null, headers, Data.BINARY_VALUE)))
            .isInstanceOf(CloudEventRWException.class);
    }
}
