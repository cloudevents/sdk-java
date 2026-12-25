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

package io.cloudevents.xml;

import io.cloudevents.CloudEvent;
import io.cloudevents.CloudEventData;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.core.format.EventFormat;
import io.cloudevents.rw.CloudEventDataMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.xmlunit.builder.DiffBuilder;
import org.xmlunit.builder.Input;
import org.xmlunit.diff.*;

import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static io.cloudevents.core.test.Data.*;
import static org.assertj.core.api.Assertions.assertThat;

public class XMLFormatTest {

    private final EventFormat format = new XMLFormat();

    @Test
    public void testRegistration() {
        assertThat(format.serializedContentType()).isNotNull();
        assertThat(format.serializedContentType()).isEqualTo("application/cloudevents+xml");
    }

    @Test
    public void verifyExtensions() throws IOException {
        byte[] raw = TestUtils.getData("v1/with_extensions.xml");

        CloudEvent ce = format.deserialize(raw);
        assertThat(ce).isNotNull();

        assertExtension(ce, "myinteger", Integer.valueOf(42));
        assertExtension(ce, "mystring", "Greetings");
        assertExtension(ce, "myboolean", Boolean.FALSE);
    }

    @Test
    public void deserializeAppliesDataMapper() throws IOException {

        byte[] raw = TestUtils.getData("v1/text_data.xml");

        AtomicReference<CloudEventData> mapperInput = new AtomicReference<>();
        CloudEventDataMapper<BytesCloudEventData> mapper = data -> {
            mapperInput.set(data);
            return BytesCloudEventData.wrap("mapped".getBytes(StandardCharsets.UTF_8));
        };

        CloudEvent ce = format.deserialize(raw, mapper);

        assertThat(ce).isNotNull();
        CloudEventData originalData = mapperInput.get();
        assertThat(originalData).isNotNull();
        assertThat(new String(originalData.toBytes(), StandardCharsets.UTF_8)).isEqualTo("Hello World Lorena!");
        assertThat(ce.getData()).isNotNull();
        assertThat(new String(ce.getData().toBytes(), StandardCharsets.UTF_8)).isEqualTo("mapped");
    }

    @Test
    public void deserializeSkipsDataMapperForUnsupportedDataType() {
        byte[] raw = ("<event xmlns=\"http://cloudevents.io/xmlformat/V1\""
            + " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\""
            + " xmlns:xs=\"http://www.w3.org/2001/XMLSchema\""
            + " specversion=\"1.0\">"
            + "<id>1</id><source>http://localhost/source</source><type>mock.test</type>"
            + "<data xsi:type=\"xs:int\">5</data></event>").getBytes(StandardCharsets.UTF_8);
        AtomicInteger mapperCalls = new AtomicInteger();
        CloudEventDataMapper<BytesCloudEventData> mapper = data -> {
            mapperCalls.incrementAndGet();
            return BytesCloudEventData.wrap(data.toBytes());
        };

        CloudEvent ce = format.deserialize(raw, mapper);

        assertThat(ce).isNotNull();
        assertThat(ce.getData()).isNull();
        assertThat(mapperCalls.get()).isZero();
    }

    private void assertExtension(CloudEvent ce, String name, Object expected) {
        assertThat(ce.getExtension(name)).isNotNull();
        assertThat(ce.getExtension(name)).isInstanceOf(expected.getClass());
        assertThat(ce.getExtension(name)).isEqualTo(expected);
    }

    @ParameterizedTest
    @MethodSource("serializeTestArgumentsDefault")
    /**
     * 1. Serialized a CloudEvent object into XML.
     * 2. Compare the serialized output with the expected (control) content.
     */
    public void serialize(io.cloudevents.CloudEvent input, String xmlFile) throws IOException {

        System.out.println("Serialize(" + xmlFile + ")");

        // Serialize the event.
        byte[] raw = format.serialize(input);

        Assertions.assertNotNull(raw);
        Assertions.assertTrue(raw.length > 0);

        System.out.println("Serialized Size : " + raw.length + " bytes");

        if (xmlFile != null) {

            Source expectedSource = getTestSource(xmlFile);
            Source actualSource = Input.fromByteArray(raw).build();

            assertThat(expectedSource).isNotNull();
            assertThat(actualSource).isNotNull();

            // Now compare the documents

            Diff diff = DiffBuilder.compare(expectedSource)
                .withTest(actualSource)
                .ignoreComments()
                .ignoreElementContentWhitespace()
                .withNodeMatcher(new DefaultNodeMatcher(ElementSelectors.byName))
                .checkForSimilar()
                .build();

            if (diff.hasDifferences()) {

                // Dump what was actually generated.
                dumpXml(raw);

                for (Difference d : diff.getDifferences()) {
                    System.out.println(d);
                }
            }
            Assertions.assertFalse(diff.hasDifferences(), diff.toString());
        }

    }

    public static Stream<Arguments> serializeTestArgumentsDefault() {
        return Stream.of(
            Arguments.of(V1_MIN, "v1/min.xml"),
            Arguments.of(V1_WITH_JSON_DATA, "v1/json_data.xml"),
            Arguments.of(V1_WITH_TEXT_DATA, "v1/text_data.xml"),
            Arguments.of(V1_WITH_JSON_DATA_WITH_EXT, "v1/json_data_with_ext.xml"),
            Arguments.of(V1_WITH_XML_DATA, "v1/xml_data.xml"),
            Arguments.of(V1_WITH_BINARY_EXT, "v1/binary_attr.xml"),

            Arguments.of(V03_MIN, "v03/min.xml")

        );
    }

    @ParameterizedTest
    @MethodSource("deserializeArgs")
    /**
     * Basic test to deserialize an XML representation into
     * a CloudEvent - no correctness checks.
     */
    public void deserialize(String xmlFile) throws IOException {

        // Get the test data
        byte[] data = TestUtils.getData(xmlFile);

        assertThat(data).isNotNull();
        assertThat(data).isNotEmpty();

        // Attempt deserialize
        CloudEvent ce = format.deserialize(data);

        // Did we return something
        assertThat(ce).isNotNull();
    }

    @ParameterizedTest
    @MethodSource("deserializeArgs")
    /**
     * Round-trip test starting with an XML Formated event
     * 1. Deserialize an XML Formated Event into a CE
     * 2. Serialize the CE back into XML
     * 3. Compare the original (expected) and new XML document
     */
    public void roundTrip(String fileName) throws IOException {

        byte[] inputData = TestUtils.getData(fileName);

        // (1) DeSerialize
        CloudEvent ce = format.deserialize(inputData);
        assertThat(ce).isNotNull();

        // (2) Serialize
        byte[] outputData = format.serialize(ce);
        assertThat(outputData).isNotNull();
        assertThat(outputData).isNotEmpty();

        // (3) Compare the two XML Documents
        Source expectedSource = getStreamSource(inputData);
        Source actualSource = getStreamSource(outputData);

        Diff diff = DiffBuilder.compare(expectedSource)
            .withTest(actualSource)
            .ignoreComments()
            .ignoreElementContentWhitespace()
            .checkForSimilar()
            .withNodeMatcher(new DefaultNodeMatcher(ElementSelectors.byName))
            .build();

        if (diff.hasDifferences()) {
            dumpXml(outputData);

            if (diff.hasDifferences()) {
                for (Difference d : diff.getDifferences()) {
                    System.out.println(d);
                }
            }
        }
        Assertions.assertFalse(diff.hasDifferences());

    }

    public static Stream<Arguments> deserializeArgs() {
        return Stream.of(

            Arguments.of("v1/min.xml"),
            Arguments.of("v1/text_data.xml"),
            Arguments.of("v1/json_data.xml"),
            Arguments.of("v1/binary_attr.xml"),
            Arguments.of("v1/json_data_with_ext.xml"),
            Arguments.of("v1/xml_data.xml"),
            Arguments.of("v1/xml_data_with_ns1.xml"),
            Arguments.of("v1/xml_data_with_ns2.xml"),
            Arguments.of("v1/xml_data_with_ns3.xml")
        );
    }

    //-------------------------------------------------------

    private StreamSource getStreamSource(byte[] data) {
        ByteArrayInputStream bais = new ByteArrayInputStream(data);
        return new StreamSource(bais);
    }

    private Source getTestSource(String filename) throws IOException {
        return Input.fromFile(TestUtils.getFile(filename)).build();
    }

    private void dumpXml(byte[] data) {
        System.out.println(dumpAsString(data));
    }

    private String dumpAsString(byte[] data) {
        ByteBuffer bb = ByteBuffer.wrap(data);
        return StandardCharsets.UTF_8.decode(bb).toString();
    }


    static class CustomComparisonFormatter extends DefaultComparisonFormatter {

        @Override
        public String getDetails(Comparison.Detail difference, ComparisonType type, boolean formatXml) {
            return super.getDetails(difference, type, formatXml);
        }
    }
}
