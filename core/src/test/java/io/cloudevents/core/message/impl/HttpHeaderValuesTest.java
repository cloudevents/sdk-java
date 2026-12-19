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

package io.cloudevents.core.message.impl;

import io.cloudevents.rw.CloudEventRWException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HttpHeaderValuesTest {

    @ParameterizedTest
    @MethodSource
    void encode(String value, String expected) {
        assertThat(HttpHeaderValues.encode("subject", value)).isEqualTo(expected);
    }

    private static Stream<Arguments> encode() {
        return Stream.of(
            Arguments.of("plain", "plain"),
            Arguments.of("", ""),
            Arguments.of("a b", "a b"),
            Arguments.of(" a b ", "%20a b%20"),
            Arguments.of("   ", "%20%20%20"),
            Arguments.of(" ", "%20"),
            Arguments.of("a  ", "a%20%20"),
            Arguments.of("100%", "100%25"),
            Arguments.of("say \"hi\"", "say %22hi%22"),
            Arguments.of("tab\there", "tab%09here"),
            Arguments.of("a\r\nb", "a%0D%0Ab"),
            Arguments.of("x\u007Fy", "x%7Fy"),
            Arguments.of("!~", "!~"),
            Arguments.of("Euro \u20AC \uD83D\uDE00", "Euro %E2%82%AC %F0%9F%98%80")
        );
    }

    @ParameterizedTest
    @MethodSource
    void decode(String value, String expected) {
        assertThat(HttpHeaderValues.decode("subject", value)).isEqualTo(expected);
    }

    private static Stream<Arguments> decode() {
        return Stream.of(
            Arguments.of("plain", "plain"),
            Arguments.of("a b", "a b"),
            Arguments.of("a%20b", "a b"),
            Arguments.of("%20lead", " lead"),
            Arguments.of("  padded\t", "padded"),
            Arguments.of("100%25", "100%"),
            Arguments.of("Euro %e2%82%ac", "Euro \u20AC"),
            Arguments.of("Euro %E2%82%AC %F0%9F%98%80", "Euro \u20AC \uD83D\uDE00"),
            Arguments.of("%41BC", "ABC"),
            Arguments.of("100%", "100%"),
            Arguments.of("100%4", "100%4"),
            Arguments.of("100%zz", "100%zz"),
            Arguments.of("%22quoted%22", "\"quoted\""),
            Arguments.of("\" a \"", " a "),
            Arguments.of("\"quoted value\"", "quoted value"),
            Arguments.of("\"a\\\"b\"", "a\"b"),
            Arguments.of("a\\b", "a\\b"),
            Arguments.of("\"\\%41\"", "A"),
            Arguments.of("%\"4\"1", "A"),
            Arguments.of("Gr\u00FC\u00DFe", "Gr\u00FC\u00DFe")
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"%C0%A0", "%FF", "%ED%A0%80", "%E2%82", "a%80b"})
    void decodeRejectsInvalidUtf8(String value) {
        CloudEventRWException exception = assertThrows(CloudEventRWException.class,
            () -> HttpHeaderValues.decode("subject", value));
        assertThat(exception.getKind()).isEqualTo(CloudEventRWException.CloudEventRWExceptionKind.INVALID_ATTRIBUTE_VALUE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"plain", " a b ", "100%", "say \"hi\"", "a\\b", "tab\there", "Euro \u20AC \uD83D\uDE00", "%41"})
    void roundTrip(String value) {
        assertThat(HttpHeaderValues.decode("subject", HttpHeaderValues.encode("subject", value))).isEqualTo(value);
    }

    @Test
    void encodeKeepsDataContentType() {
        assertThat(HttpHeaderValues.encode("datacontenttype", "text/plain; charset=\"utf-8\""))
            .isEqualTo("text/plain; charset=\"utf-8\"");
    }

    @Test
    void encodeRejectsLoneSurrogate() {
        CloudEventRWException exception = assertThrows(CloudEventRWException.class,
            () -> HttpHeaderValues.encode("subject", "a\uD800b"));
        assertThat(exception.getKind()).isEqualTo(CloudEventRWException.CloudEventRWExceptionKind.INVALID_ATTRIBUTE_VALUE);
    }

    @Test
    void nullValues() {
        assertThat(HttpHeaderValues.encode("subject", null)).isNull();
        assertThat(HttpHeaderValues.decode("subject", null)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {" 100% \"sure\" \u20AC ", "a%20b", "\"quoted\"", "\t1.0 ", "%C0%A0", "a\uD800b"})
    void percentEncodingOff(String value) {
        HttpHeaderValuesTestUtils.withoutPercentEncoding(() -> {
            assertThat(HttpHeaderValues.encode("subject", value)).isSameAs(value);
            assertThat(HttpHeaderValues.decode("subject", value)).isSameAs(value);
        });
    }

    @Test
    void percentEncodingProperty() {
        String previous = System.getProperty("io.cloudevents.http.percentEncoding");
        try {
            System.clearProperty("io.cloudevents.http.percentEncoding");
            assertThat(HttpHeaderValues.percentEncodingProperty()).isTrue();
            System.setProperty("io.cloudevents.http.percentEncoding", "true");
            assertThat(HttpHeaderValues.percentEncodingProperty()).isTrue();
            System.setProperty("io.cloudevents.http.percentEncoding", "FALSE");
            assertThat(HttpHeaderValues.percentEncodingProperty()).isFalse();
            System.setProperty("io.cloudevents.http.percentEncoding", "false ");
            assertThat(HttpHeaderValues.percentEncodingProperty()).isFalse();
        } finally {
            if (previous == null) {
                System.clearProperty("io.cloudevents.http.percentEncoding");
            } else {
                System.setProperty("io.cloudevents.http.percentEncoding", previous);
            }
        }
    }
}
