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
package io.cloudevents.protobuf;

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.StringValue;
import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.format.EventDeserializationException;
import io.cloudevents.core.format.EventSerializationException;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.core.test.Data;
import io.cloudevents.v1.proto.CloudEventBatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.net.URI;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProtobufBatchFormatTest {

    private final ProtobufFormat format = new ProtobufFormat();

    @Test
    void resolvesSingleAndBatchFormatsSeparately() {
        EventFormatProvider provider = EventFormatProvider.getInstance();
        assertThat(provider.resolveBatchFormat("Application/CloudEvents-Batch+Protobuf; charset=UTF-8"))
            .isInstanceOf(ProtobufFormat.class);
        assertThat(provider.resolveFormat("application/cloudevents-batch+protobuf")).isNull();
        assertThat(provider.resolveBatchFormat(ProtobufFormat.PROTO_CONTENT_TYPE)).isNull();
        assertThat(provider.resolveFormat(ProtobufFormat.PROTO_CONTENT_TYPE)).isInstanceOf(ProtobufFormat.class);
    }

    @Test
    void matchesThePublishedWireFormat() {
        // Encoded with protoc and the CloudEvents v1.0.2 cloudevents.proto schema.
        byte[] bytes = HexFormat.of().parseHex("0a0f0a016112022f781a03312e30220174");
        CloudEvent event = CloudEventBuilder.v1().withId("a").withSource(URI.create("/x")).withType("t").build();
        assertThat(format.serializeBatch(List.of(event))).isEqualTo(bytes);
        assertThat(format.deserializeBatch(bytes)).containsExactly(event);
    }

    @Test
    void roundTripsEmptyBatch() {
        assertThat(format.serializeBatch(List.of())).isEmpty();
        assertThat(format.deserializeBatch(new byte[0])).isEmpty();
    }

    @Test
    void preservesEventOrderAndDataRepresentations() throws InvalidProtocolBufferException {
        CloudEvent binary = CloudEventBuilder.v1(Data.V1_MIN)
            .withId("binary").withData("application/octet-stream", Data.BINARY_VALUE).build();
        StringValue value = StringValue.of("hello");
        CloudEvent typed = CloudEventBuilder.v1(Data.V1_MIN).withId("typed")
            .withSource(URI.create("/another")).withData(ProtoCloudEventData.wrap(value)).build();
        List<CloudEvent> events = List.of(Data.V1_WITH_JSON_DATA_WITH_EXT, binary, typed, Data.V1_MIN);
        byte[] bytes = format.serializeBatch(events);
        CloudEventBatch batch = CloudEventBatch.parseFrom(bytes);

        assertThat(batch.getEvents(0).hasTextData()).isTrue();
        assertThat(batch.getEvents(1).getBinaryData().toByteArray()).isEqualTo(Data.BINARY_VALUE);
        assertThat(batch.getEvents(2).getProtoData().unpack(StringValue.class)).isEqualTo(value);

        // Protobuf timestamps preserve the instant and decode in UTC.
        CloudEvent json = CloudEventBuilder.v1(Data.V1_WITH_JSON_DATA_WITH_EXT)
            .withTime(Data.TIME.withOffsetSameInstant(ZoneOffset.UTC)).build();
        List<CloudEvent> decoded = format.deserializeBatch(bytes);
        assertThat(decoded).containsExactly(json, binary, typed, Data.V1_MIN);
        assertThat(decoded.get(3).getData()).isNull();
        assertThat(format.deserializeBatch(format.serializeBatch(decoded))).containsExactlyElementsOf(decoded);
    }

    @Test
    void acceptsEventsWithTheSameOlderSpecVersion() {
        List<CloudEvent> events = List.of(Data.V03_MIN, CloudEventBuilder.v03(Data.V03_MIN).withId("second").build());
        assertThat(format.deserializeBatch(format.serializeBatch(events))).containsExactlyElementsOf(events);
    }

    @Test
    void rejectsNullEventsAndMixedSpecVersionsOnWrite() {
        assertThatThrownBy(() -> format.serializeBatch(Arrays.asList(Data.V1_MIN, null)))
            .isInstanceOf(EventSerializationException.class);
        assertThatThrownBy(() -> format.serializeBatch(List.of(Data.V1_MIN, Data.V03_MIN)))
            .isInstanceOf(EventSerializationException.class);
    }

    @Test
    void rejectsAnEmptyRequiredAttributeOnWrite() {
        CloudEvent invalid = CloudEventBuilder.v1(Data.V1_MIN).withId("").build();
        assertThatThrownBy(() -> format.serializeBatch(List.of(invalid)))
            .isInstanceOf(EventSerializationException.class);
    }

    @Test
    void rejectsAnInvalidPayloadInALaterEvent() {
        CloudEvent invalid = CloudEventBuilder.v1(Data.V1_MIN)
            .withData(ProtobufFormat.PROTO_DATA_CONTENT_TYPE, new byte[]{0x0a, 0x02}).build();
        assertThatThrownBy(() -> format.serializeBatch(List.of(Data.V1_MIN, invalid)))
            .isInstanceOf(EventSerializationException.class);
    }

    @Test
    void rejectsTruncatedMessages() {
        assertThatThrownBy(() -> format.deserializeBatch(new byte[]{0x0a, 0x02, 0x01}))
            .isInstanceOf(EventDeserializationException.class)
            .hasCauseInstanceOf(InvalidProtocolBufferException.class);
    }

    static Stream<io.cloudevents.v1.proto.CloudEvent> invalidEvents() throws InvalidProtocolBufferException {
        io.cloudevents.v1.proto.CloudEvent valid = ProtoSerializer.toProto(Data.V1_MIN);
        return Stream.of(
            valid.toBuilder().clearId().build(),
            valid.toBuilder().clearSource().build(),
            valid.toBuilder().clearType().build(),
            valid.toBuilder().clearSpecVersion().build(),
            valid.toBuilder().setSource("invalid uri").build(),
            valid.toBuilder().setSpecVersion("9.9").build(),
            ProtoSerializer.toProto(Data.V03_MIN)
        );
    }

    @ParameterizedTest
    @MethodSource("invalidEvents")
    void failsTheWholeBatchOnAnInvalidLaterEvent(io.cloudevents.v1.proto.CloudEvent invalid)
        throws InvalidProtocolBufferException {
        byte[] bytes = CloudEventBatch.newBuilder()
            .addEvents(ProtoSerializer.toProto(Data.V1_MIN)).addEvents(invalid).build().toByteArray();
        assertThatThrownBy(() -> format.deserializeBatch(bytes)).isInstanceOf(EventDeserializationException.class);
    }
}
