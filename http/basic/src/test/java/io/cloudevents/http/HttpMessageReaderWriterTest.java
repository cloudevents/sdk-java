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
 */

package io.cloudevents.http;

import io.cloudevents.CloudEvent;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.message.Encoding;
import io.cloudevents.core.message.MessageReader;
import io.cloudevents.core.message.impl.GenericStructuredMessageReader;
import io.cloudevents.core.mock.CSVFormat;
import io.cloudevents.http.impl.HttpMessageWriter;
import io.cloudevents.rw.CloudEventRWException;
import io.cloudevents.types.Time;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static io.cloudevents.core.message.impl.HttpHeaderValuesTestUtils.withoutPercentEncoding;
import static io.cloudevents.core.test.Data.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class HttpMessageReaderWriterTest {

    @ParameterizedTest
    @MethodSource("io.cloudevents.core.test.Data#allEventsWithoutExtensions")
    void testWriteStructured(CloudEvent event) {

        final AtomicReference<byte[]> body = new AtomicReference<>();
        final Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        GenericStructuredMessageReader.from(event, CSVFormat.INSTANCE).read(
            HttpMessageFactory.createWriter(headers::put, body::set)
        );
        assertThat(headers.get("content-type"))
            .isEqualTo(CSVFormat.INSTANCE.serializedContentType());
        assertThat(body.get())
            .isEqualTo(CSVFormat.INSTANCE.serialize(event));
    }

    @ParameterizedTest
    @MethodSource("binaryTestArguments")
    void testWriteBinary(CloudEvent event, Map<String,String> expectedHeaders, byte[] expectedBody) {

        final AtomicReference<byte[]> body = new AtomicReference<>();
        final Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        new HttpMessageWriter(headers::put, body::set).writeBinary(event);

        expectedHeaders.forEach((k, v) -> {
            assertThat(headers.get(k)).isEqualTo(v);
        });
        if (expectedBody != null) {
            assertThat(body.get()).isEqualTo(expectedBody);
        }
    }

    @ParameterizedTest
    @MethodSource("io.cloudevents.core.test.Data#allEventsWithoutExtensions")
    public void testReadStructured(CloudEvent event) {
        byte[] serializedEvent = CSVFormat.INSTANCE.serialize(event);

        Map<String,String> headers = new HashMap<String,String>() {{
            put("content-type", CSVFormat.INSTANCE.serializedContentType() + "; charset=utf8");
        }};

        MessageReader message = HttpMessageFactory.createReader(
            headers,
            serializedEvent
        );

        assertThat(message.getEncoding())
            .isEqualTo(Encoding.STRUCTURED);
        assertThat(message.toEvent())
            .isEqualTo(event);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "application/cloudevents+csv",
        "APPLICATION/CLOUDEVENTS+CSV",
        "Application/CloudEvents+Csv; charset=UTF-8"
    })
    void testReadStructuredWithCaseInsensitiveContentType(String contentType) {
        Map<String, String> headers = new HashMap<>();
        headers.put("content-type", contentType);
        headers.put("ce-specversion", "1.0");

        MessageReader message = HttpMessageFactory.createReader(
            headers, CSVFormat.INSTANCE.serialize(V1_WITH_TEXT_DATA));

        assertThat(message.getEncoding()).isEqualTo(Encoding.STRUCTURED);
        assertThat(message.toEvent()).isEqualTo(V1_WITH_TEXT_DATA);
    }

    @ParameterizedTest
    @MethodSource("binaryTestArguments")
    public void testReadBinary(CloudEvent expectedEvent, Map<String,String> headers, byte[] body) {
        MessageReader message = HttpMessageFactory.createReader(headers::forEach, body);

        assertThat(message.getEncoding())
            .isEqualTo(Encoding.BINARY);
        assertThat(message.toEvent())
            .isEqualTo(expectedEvent);
    }

    @Test
    void testBinaryHeaderValuesArePercentEncoded() {
        CloudEvent event = CloudEventBuilder.v1()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withSubject(" 100% \"sure\" \u20AC")
            .withDataContentType("text/plain; charset=\"utf-8\"")
            .withExtension("note", "a b")
            .build();

        Map<String, String> headers = new HashMap<>();
        HttpMessageFactory.createWriter(headers::put, body -> {}).writeBinary(event);

        assertThat(headers)
            .containsEntry("ce-subject", "%20100%25 %22sure%22 %E2%82%AC")
            .containsEntry("ce-note", "a b")
            .containsEntry("Content-Type", "text/plain; charset=\"utf-8\"");
        assertThat(HttpMessageFactory.createReader(headers, null).toEvent())
            .isEqualTo(event);
    }

    @Test
    void testReadBinaryDecodesHeaderValues() {
        Map<String, String> headers = createHeaders()
            .add("ce-specversion", "\"1.0\"")
            .add("ce-id", ID)
            .add("ce-type", TYPE)
            .add("ce-source", SOURCE.toString())
            .add("ce-subject", "\"quoted\" a%20b %e2%82%ac");

        assertThat(HttpMessageFactory.createReader(headers, null).toEvent().getSubject())
            .isEqualTo("quoted a b \u20AC");
    }

    @Test
    void testReadBinaryRejectsInvalidUtf8() {
        Map<String, String> headers = createHeaders()
            .add("ce-specversion", SpecVersion.V1.toString())
            .add("ce-id", ID)
            .add("ce-type", TYPE)
            .add("ce-source", SOURCE.toString())
            .add("ce-subject", "%C0%A0");

        assertThatThrownBy(() -> HttpMessageFactory.createReader(headers, null).toEvent())
            .isInstanceOf(CloudEventRWException.class);
    }

    @Test
    void testBinaryHeaderValuesWithoutPercentEncoding() {
        withoutPercentEncoding(() -> {
            CloudEvent event = CloudEventBuilder.v1()
                .withId(ID)
                .withType(TYPE)
                .withSource(SOURCE)
                .withSubject(" 100% \"sure\" \u20AC")
                .build();

            Map<String, String> headers = new HashMap<>();
            HttpMessageFactory.createWriter(headers::put, body -> {}).writeBinary(event);

            assertThat(headers).containsEntry("ce-subject", " 100% \"sure\" \u20AC");
            assertThat(HttpMessageFactory.createReader(headers, null).toEvent())
                .isEqualTo(event);

            headers.put("ce-subject", "\"quoted\" a%20b %C0%A0");
            assertThat(HttpMessageFactory.createReader(headers, null).toEvent().getSubject())
                .isEqualTo("\"quoted\" a%20b %C0%A0");

            headers.put("ce-specversion", "\"1.0\"");
            assertThatThrownBy(() -> HttpMessageFactory.createReader(headers, null))
                .isInstanceOf(CloudEventRWException.class)
                .hasMessageContaining("\"1.0\"");
        });
    }

    public static Stream<Arguments> binaryTestArguments() {
        return Stream.of(
            // V03
            Arguments.of(
                V03_MIN,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V03.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString()),
                null
            ),
            Arguments.of(
                V03_WITH_JSON_DATA,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V03.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("ce-schemaurl", DATASCHEMA.toString())
                    .add("content-type", DATACONTENTTYPE_JSON)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME)),
                DATA_JSON_SERIALIZED
            ),
            Arguments.of(
                V03_WITH_JSON_DATA_WITH_EXT_STRING,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V03.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("ce-schemaurl", DATASCHEMA.toString())
                    .add("content-type", DATACONTENTTYPE_JSON)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME))
                    .add("ce-astring", "aaa")
                    .add("ce-aboolean", "true")
                    .add("ce-anumber", "10"),
                DATA_JSON_SERIALIZED
            ),
            Arguments.of(
                V03_WITH_XML_DATA,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V03.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("content-type", DATACONTENTTYPE_XML)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME)),
                DATA_XML_SERIALIZED
            ),
            Arguments.of(
                V03_WITH_TEXT_DATA,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V03.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("content-type", DATACONTENTTYPE_TEXT)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME)),
                DATA_TEXT_SERIALIZED
            ),
            // V1
            Arguments.of(
                V1_MIN,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V1.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString()),
                null
            ),
            Arguments.of(
                V1_WITH_JSON_DATA,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V1.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("ce-dataschema", DATASCHEMA.toString())
                    .add("content-type", DATACONTENTTYPE_JSON)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME)),
                DATA_JSON_SERIALIZED
            ),
            Arguments.of(
                V1_WITH_JSON_DATA_WITH_EXT_STRING,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V1.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("ce-dataschema", DATASCHEMA.toString())
                    .add("content-type", DATACONTENTTYPE_JSON)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME))
                    .add("ce-astring", "aaa")
                    .add("ce-aboolean", "true")
                    .add("ce-anumber", "10"),
                DATA_JSON_SERIALIZED
            ),
            Arguments.of(
                V1_WITH_XML_DATA,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V1.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("content-type", DATACONTENTTYPE_XML)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME)),
                DATA_XML_SERIALIZED
            ),
            Arguments.of(
                V1_WITH_TEXT_DATA,
                createHeaders()
                    .add("ce-specversion", SpecVersion.V1.toString())
                    .add("ce-id", ID)
                    .add("ce-type", TYPE)
                    .add("ce-source", SOURCE.toString())
                    .add("content-type", DATACONTENTTYPE_TEXT)
                    .add("ce-subject", SUBJECT)
                    .add("ce-time", Time.writeTime(TIME)),
                DATA_TEXT_SERIALIZED
            )
        );
    }

    private static Headers createHeaders() {
        return new Headers();
    }

    private static class Headers extends HashMap<String, String> {
        public Headers add(String k, String v) {
            this.put(k, v);
            return this;
        }
    }
}
