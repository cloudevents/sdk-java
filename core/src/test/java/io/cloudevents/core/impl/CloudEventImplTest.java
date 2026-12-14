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

package io.cloudevents.core.impl;

import io.cloudevents.CloudEvent;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.builder.CloudEventBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static io.cloudevents.core.test.Data.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class CloudEventImplTest {

    @ParameterizedTest
    @EnumSource(SpecVersion.class)
    void reusingBuilderDoesNotChangePreviouslyBuiltEvent(SpecVersion version) {
        CloudEventBuilder builder = CloudEventBuilder.fromSpecVersion(version)
            .withId(ID)
            .withSource(SOURCE)
            .withType(TYPE)
            .withExtension("color", "red")
            .withExtension("size", 1);

        CloudEvent first = builder.build();
        CloudEvent second = builder.withExtension("color", "blue")
            .withoutExtension("size")
            .withExtension("active", true)
            .build();

        assertThat(first.getExtensionNames()).containsExactlyInAnyOrder("color", "size");
        assertThat(first.getExtension("color")).isEqualTo("red");
        assertThat(first.getExtension("size")).isEqualTo(1);
        assertThat(second.getExtensionNames()).containsExactlyInAnyOrder("color", "active");
        assertThat(second.getExtension("color")).isEqualTo("blue");
    }

    @Test
    public void testEqualityV03() {
        CloudEvent event1 = CloudEventBuilder.v03()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withData(DATACONTENTTYPE_JSON, DATASCHEMA, DATA_JSON_SERIALIZED)
            .withSubject(SUBJECT)
            .withTime(TIME)
            .build();

        CloudEvent event2 = CloudEventBuilder.v03()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withData(DATACONTENTTYPE_JSON, DATASCHEMA, DATA_JSON_SERIALIZED)
            .withSubject(SUBJECT)
            .withTime(TIME)
            .build();

        assertThat(event1).isEqualTo(event2);
    }

    @Test
    public void testEqualityV1() {
        CloudEvent event1 = CloudEventBuilder.v1()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withData(DATACONTENTTYPE_JSON, DATASCHEMA, DATA_JSON_SERIALIZED)
            .withSubject(SUBJECT)
            .withTime(TIME)
            .build();

        CloudEvent event2 = CloudEventBuilder.v1()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withData(DATACONTENTTYPE_JSON, DATASCHEMA, DATA_JSON_SERIALIZED)
            .withSubject(SUBJECT)
            .withTime(TIME)
            .build();

        assertThat(event1).isEqualTo(event2);
    }

    @ParameterizedTest
    @EnumSource(SpecVersion.class)
    void extensionNamesAreUnmodifiable(SpecVersion version) {
        CloudEvent event = CloudEventBuilder.fromSpecVersion(version)
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withExtension("custom", "value")
            .build();

        assertThrows(UnsupportedOperationException.class, () -> event.getExtensionNames().remove("custom"));
        assertThat(event.getExtensionNames()).containsExactly("custom");
        assertThat(event.getExtension("custom")).isEqualTo("value");
    }

    @Test
    public void testGetAttributeNames() {
        CloudEvent event = CloudEventBuilder.v1()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .withTime(TIME)
            .build();

        assertThat(event.getAttributeNames())
            .containsExactlyInAnyOrder(
                "specversion",
                "id",
                "type",
                "source",
                "time"
            );
    }

    @Test
    public void testToStringV1() {
        CloudEvent event = CloudEventBuilder.v1()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .build();

        assertThat(event.toString())
            .doesNotContain("time");
    }

    @Test
    public void testToStringV03() {
        CloudEvent event = CloudEventBuilder.v03()
            .withId(ID)
            .withType(TYPE)
            .withSource(SOURCE)
            .build();

        assertThat(event.toString())
            .doesNotContain("time");
    }

}
