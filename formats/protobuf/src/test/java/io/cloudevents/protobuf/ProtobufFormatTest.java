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

import com.google.protobuf.Message;
import com.google.protobuf.util.JsonFormat;
import io.cloudevents.CloudEventData;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.core.format.EventFormat;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.rw.CloudEventDataMapper;
import io.cloudevents.v1.proto.CloudEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static com.google.common.truth.extensions.proto.ProtoTruth.assertThat;
import static io.cloudevents.core.test.Data.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProtobufFormatTest {

    EventFormat format = new ProtobufFormat();

    public static Stream<Arguments> serializeTestArgumentsDefault() {
        return Stream.of(
            Arguments.of(V1_MIN, "v1/min.proto.json"),
            Arguments.of(V1_WITH_JSON_DATA, "v1/json_data.proto.json"),
            Arguments.of(V1_WITH_TEXT_DATA, "v1/text_data.proto.json"),
            Arguments.of(V1_WITH_JSON_DATA_WITH_EXT, "v1/json_data_with_ext.proto.json"),
            Arguments.of(V1_WITH_XML_DATA, "v1/xml_data.proto.json"),
            Arguments.of(V1_WITH_BINARY_EXT, "v1/binary_ext.proto.json"),

            Arguments.of(V03_MIN, "v03/min.proto.json")

        );
    }

    public static Stream<String> roundTripTestArguments() {
        return Stream.of(
            "v1/min.proto.json",
            "v1/json_data.proto.json",
            "v1/text_data.proto.json",
            "v1/json_data_with_ext.proto.json",
            "v1/xml_data.proto.json",
            "v1/binary_ext.proto.json",

            "v03/min.proto.json"
        );
    }

    private static Message loadProto(String filename) throws IOException {
        CloudEvent.Builder b = CloudEvent.newBuilder();
        JsonFormat.parser().ignoringUnknownFields().merge(getReader(filename), b);
        return b.build();
    }

    private static Reader getReader(String filename) throws IOException {
        URL file = Thread.currentThread().getContextClassLoader().getResource(filename);
        assertThat(file).isNotNull();
        File dataFile = new File(file.getFile());
        return new FileReader(dataFile);
    }

    @Test
    public void deserializeAppliesDataMapper() {
        byte[] raw = format.serialize(V1_WITH_TEXT_DATA);
        BytesCloudEventData mappedData = BytesCloudEventData.wrap("mapped".getBytes(StandardCharsets.UTF_8));
        AtomicReference<CloudEventData> mapperInput = new AtomicReference<>();
        CloudEventDataMapper<BytesCloudEventData> mapper = data -> {
            mapperInput.set(data);
            return mappedData;
        };

        io.cloudevents.CloudEvent actual = format.deserialize(raw, mapper);
        io.cloudevents.CloudEvent expected = CloudEventBuilder.v1(V1_WITH_TEXT_DATA)
            .withTime(V1_WITH_TEXT_DATA.getTime().withOffsetSameInstant(ZoneOffset.UTC))
            .withData(mappedData)
            .build();

        assertThat(mapperInput).hasValue(V1_WITH_TEXT_DATA.getData());
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    public void testRegistration() {
        EventFormat act = EventFormatProvider.getInstance().resolveFormat("application/cloudevents+protobuf");

        assertThat(act).isNotNull();
        assertThat(act).isInstanceOf(ProtobufFormat.class);
    }

    @Test
    public void testDateConversionsDifferentTimezones() {
        ProtobufFormat format = new ProtobufFormat();
        OffsetDateTime inputTime = OffsetDateTime.now(ZoneId.of("America/Los_Angeles"));
        final io.cloudevents.CloudEvent input = CloudEventBuilder.v1()
            .withId("foo")
            .withType("test")
            .withSource(URI.create("test"))
            .withTime(inputTime)
            .build();

        io.cloudevents.CloudEvent output = format.deserialize(format.serialize(input));
        final OffsetDateTime outputTime = output.getTime();
        // assertj compares that the instants underneath the dates are equal, i.e. occurred
        // at the same time on the timeline, regardless of offset.
        assertThat(outputTime).isEqualTo(inputTime);
    }

    @ParameterizedTest
    @MethodSource("serializeTestArgumentsDefault")
    public void serialize(io.cloudevents.CloudEvent input, String jsonFile) throws IOException {
        // Serialize the event.
        byte[] raw = format.serialize(input);

        System.out.println("Serialized Size : " + raw.length + " bytes");

        // re-Load the protobuf wire payload
        CloudEvent actualProto = CloudEvent.parseFrom(raw);

        // Load the expected representation
        Message expectedProto = loadProto(jsonFile);

        // Compare.
        assertThat(actualProto).ignoringRepeatedFieldOrder().isEqualTo(expectedProto);

    }

    // ----------------------------------------------------------------

    /**
     * RoundTrip Test
     * <p>
     * Steps:
     * (1) Load the raw proto representation.
     * (2) Deserialize into a CE using the ProtoFormat
     * (3) Serialize the CE into a buffer using the ProtoFormat
     * (4) re-hydrate the protobuf that was serialized in step (3)
     * (5) Ensure the proto from (1) equals the proto from (4)
     *
     * @param filename
     * @throws IOException
     */
    @ParameterizedTest
    @MethodSource("roundTripTestArguments")
    public void roundTripTest(String filename) throws IOException {
        // Load the source (expected) raw proto wire represention.
        byte[] rawData = getProtoData(filename);

        // Create the CloudEvent
        io.cloudevents.CloudEvent expEvent = format.deserialize(rawData);

        // Sanity
        assertThat(expEvent).isNotNull();

        // Serialise it back out.
        byte[] raw = format.serialize(expEvent);

        // Sanity
        assertThat(raw).isNotNull();
        assertThat(raw).hasSizeGreaterThan(0);

        // Now read it back
        CloudEvent newProto = CloudEvent.parseFrom(raw);

        // Now hopefully these will match
        CloudEvent expectedProto = CloudEvent.parseFrom(rawData);
        assertThat(newProto).ignoringRepeatedFieldOrder().isEqualTo(expectedProto);

    }

    /**
     * This test verifies the fix for Issue #523 that reported the Data
     * portion was being corrupted during multi-step round trips if the
     * data was a Protobuf Message.
     */
    @Test
    public void verifyMultiRoundTrip() {

        io.cloudevents.CloudEvent event = CloudEventBuilder.v1()
            .withId(UUID.randomUUID().toString())
            .withSource(SOURCE)
            .withType(TYPE)
            .withData(ProtoCloudEventData.wrap(io.cloudevents.test.v1.proto.Test.Quote.newBuilder()
                .setHigh(io.cloudevents.test.v1.proto.Test.Decimal.newBuilder().setScale(2).setUnscaled(4200).build())
                .setPrice(io.cloudevents.test.v1.proto.Test.Decimal.newBuilder().setScale(2).setUnscaled(1000).build())
                .setSymbol("PYPL")
                .build()))
            .build();

        // 1st Round Trip
        byte[] raw1 = format.serialize(event);
        io.cloudevents.CloudEvent act1 = format.deserialize(raw1);
        assertThat(event).withFailMessage("Mismatch on 1st round trip").isEqualTo(act1);

        // 2nd Round Trip
        byte[] raw2 = format.serialize(act1);
        io.cloudevents.CloudEvent act2 = format.deserialize(raw2);
        assertThat(event).withFailMessage("Mismatch on 2nd round trip").isEqualTo(act2);

        // 3rd Time's a charm
        byte[] raw3 = format.serialize(act2);
        io.cloudevents.CloudEvent act3 = format.deserialize(raw3);
        assertThat(event).withFailMessage("Mismatch on 3rd round trip").isEqualTo(act3);

    }

    private byte[] getProtoData(String filename) throws IOException {
        Message m = loadProto(filename);
        return m.toByteArray();
    }
}
