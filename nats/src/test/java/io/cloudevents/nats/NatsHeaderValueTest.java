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

import io.cloudevents.rw.CloudEventRWException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NatsHeaderValueTest {
    @Test
    void encodesTheUtf8BytesOfEachCodePoint() {
        String value = " Euro € 😀 + \"100%\" ";
        String encoded = "%20Euro%20%E2%82%AC%20%F0%9F%98%80%20+%20%22100%25%22%20";
        assertThat(NatsHeaderValue.encode("subject", value)).isEqualTo(encoded);
        assertThat(NatsHeaderValue.decode("subject", encoded)).isEqualTo(value);
    }

    @Test
    void unescapesQuotedStringsBeforeExactlyOneDecodingPass() {
        assertThat(NatsHeaderValue.decode("subject", " \"one \\\"two\\\" \\\\ \\%41\"%2b%2520 ")).isEqualTo("one \"two\" \\ A+%20");
        assertThat(NatsHeaderValue.decode("subject", "a+b%e2%82%ac")).isEqualTo("a+b€");
        assertThat(NatsHeaderValue.decode("subject", "%22quoted%22")).isEqualTo("\"quoted\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "a+b", "\\path\\to", "%2f", "a b", "a\tb\r\n", "测試", "𐐀", "~!@#$^&*()"})
    void roundTrips(String value) {
        assertThat(NatsHeaderValue.decode("extension", NatsHeaderValue.encode("extension", value))).isEqualTo(value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "%0", "%GG", "%C0%AF", "%F0%9F%98", "%ED%A0%80", "%FF", "\"open", "\"slash\\"})
    void rejectsMalformedHeaders(String value) {
        assertThatThrownBy(() -> NatsHeaderValue.decode("subject", value))
            .isInstanceOf(CloudEventRWException.class).hasMessageContaining("subject");
    }

    @Test
    void rejectsAnUnpairedSurrogateInsteadOfReplacingIt() {
        assertThatThrownBy(() -> NatsHeaderValue.encode("id", "\uD800"))
            .isInstanceOf(CloudEventRWException.class).hasMessageContaining("id");
    }
}
