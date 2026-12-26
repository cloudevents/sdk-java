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

package io.cloudevents.jackson3;

import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.format.EventDeserializationException;
import io.cloudevents.core.format.EventSerializationException;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.core.test.Data;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonBatchFormatTest {
    private final JsonFormat format = new JsonFormat();

    @Test
    void resolvesBatchAndSingleFormatsSeparately() {
        EventFormatProvider provider = EventFormatProvider.getInstance();
        assertThat(provider.resolveBatchFormat("Application/CloudEvents-Batch+Json; charset=UTF-8"))
            .isInstanceOf(JsonFormat.class);
        assertThat(provider.resolveBatchFormat("Application/CloudEvents-Batch+Json \t; charset=UTF-8"))
            .isInstanceOf(JsonFormat.class);
        assertThat(provider.resolveFormat(JsonFormat.BATCH_CONTENT_TYPE)).isNull();
        assertThat(provider.resolveBatchFormat(JsonFormat.CONTENT_TYPE)).isNull();
        assertThat(provider.resolveFormat(JsonFormat.CONTENT_TYPE)).isInstanceOf(JsonFormat.class);
    }

    @Test
    void roundTripsEmptyBatch() {
        assertThat(format.serializeBatch(List.of())).isEqualTo("[]".getBytes(UTF_8));
        assertThat(format.deserializeBatch("[]".getBytes(UTF_8))).isEmpty();
    }

    @Test
    void roundTripsEventsInOrderWithDifferentDataTypes() {
        CloudEvent binary = CloudEventBuilder.v1(Data.V1_MIN)
            .withId("binary").withData("application/octet-stream", Data.BINARY_VALUE).build();
        List<CloudEvent> events = List.of(binary, Data.V1_WITH_JSON_DATA_WITH_EXT, Data.V1_MIN);
        byte[] bytes = format.serializeBatch(events);

        assertThat(new String(bytes, UTF_8)).startsWith("[{").contains("\"data_base64\":\"4P8ARKo=\"");
        List<CloudEvent> decoded = format.deserializeBatch(bytes);
        CloudEvent json = format.deserialize(format.serialize(Data.V1_WITH_JSON_DATA_WITH_EXT));
        assertThat(decoded).containsExactly(binary, json, Data.V1_MIN);
        assertThat(decoded.get(1).getData().toBytes()).containsExactly(Data.DATA_JSON_SERIALIZED);
        assertThat(decoded.get(1).getExtension("anumber")).isEqualTo(10);
    }

    @Test
    void appliesConfiguredFormatOptions() {
        JsonFormat configured = format.withForceJsonDataToBase64();
        byte[] bytes = configured.serializeBatch(List.of(Data.V1_WITH_JSON_DATA));
        assertThat(new String(bytes, UTF_8)).contains("\"data_base64\"");
        assertThat(configured.deserializeBatch(bytes)).containsExactly(Data.V1_WITH_JSON_DATA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "[null]", "[42]", "[{}]", "[[]]", "[", "[] []"})
    void rejectsInvalidBatches(String json) {
        assertThatThrownBy(() -> format.deserializeBatch(json.getBytes(UTF_8)))
            .isInstanceOf(EventDeserializationException.class);
    }

    @Test
    void failsTheWholeBatchIfALaterEventIsInvalid() {
        String json = "[" + new String(format.serialize(Data.V1_MIN), UTF_8) + ",{}]";
        assertThatThrownBy(() -> format.deserializeBatch(json.getBytes(UTF_8)))
            .isInstanceOf(EventDeserializationException.class);
    }

    @Test
    void roundTripsEventsWithTheSameOlderSpecVersion() {
        List<CloudEvent> events = List.of(Data.V03_MIN, Data.V03_WITH_TEXT_DATA);
        assertThat(format.deserializeBatch(format.serializeBatch(events))).containsExactlyElementsOf(events);
    }

    @Test
    void rejectsMixedSpecVersionsOnWrite() {
        assertThatThrownBy(() -> format.serializeBatch(List.of(Data.V1_MIN, Data.V03_MIN)))
            .isInstanceOf(EventSerializationException.class);
    }

    @Test
    void rejectsMixedSpecVersionsOnRead() {
        String json = "[" + new String(format.serialize(Data.V03_MIN), UTF_8) + ","
            + new String(format.serialize(Data.V1_MIN), UTF_8) + "]";
        assertThatThrownBy(() -> format.deserializeBatch(json.getBytes(UTF_8)))
            .isInstanceOf(EventDeserializationException.class);
    }

    @Test
    void rejectsNullElementsOnWrite() {
        assertThatThrownBy(() -> format.serializeBatch(Arrays.asList(Data.V1_MIN, null)))
            .isInstanceOf(EventSerializationException.class);
    }
}
