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

package io.cloudevents.http.restful.ws.jakarta.jersey;

import com.github.hanleyt.JerseyExtension;
import io.cloudevents.CloudEvent;
import io.cloudevents.CloudEventData;
import io.cloudevents.core.format.EventFormat;
import io.cloudevents.core.mock.CSVFormat;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.core.test.Data;
import io.cloudevents.http.restful.ws.CloudEventsProvider;
import io.cloudevents.http.restful.ws.TestResource;
import io.cloudevents.rw.CloudEventDataMapper;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import org.glassfish.jersey.server.ResourceConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class TestDefaultEncoding {

    private static final EventFormat TEST_FORMAT = new EventFormat() {
        @Override
        public byte[] serialize(CloudEvent event) {
            String csv = new String(CSVFormat.INSTANCE.serialize(event), StandardCharsets.UTF_8);
            return ("test:" + csv).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public CloudEvent deserialize(byte[] bytes, CloudEventDataMapper<? extends CloudEventData> mapper) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String serializedContentType() {
            return "application/cloudevents+test";
        }
    };

    @RegisterExtension
    JerseyExtension jersey = new JerseyExtension(() -> new ResourceConfig(TestResource.class)
        .register(CloudEventsProvider.class)
        .property(CloudEventsProvider.DEFAULT_STRUCTURED_FORMAT, TEST_FORMAT.serializedContentType()));

    @BeforeAll
    static void registerFormats() {
        EventFormatProvider.getInstance().registerFormat(CSVFormat.INSTANCE);
        EventFormatProvider.getInstance().registerFormat(TEST_FORMAT);
    }

    @Test
    void unannotatedMethodUsesConfiguredFormat(WebTarget target) {
        try (Response response = target.path("getMinEvent").request().get()) {
            assertThat(response.getHeaderString(HttpHeaders.CONTENT_TYPE))
                .isEqualTo(TEST_FORMAT.serializedContentType());
            assertThat(response.getHeaderString("ce-specversion")).isNull();
            assertThat(response.readEntity(byte[].class)).isEqualTo(TEST_FORMAT.serialize(Data.V1_MIN));
        }
    }

    @Test
    void structuredAnnotationOverridesConfiguredFormat(WebTarget target) {
        try (Response response = target.path("getStructuredEvent").request().get()) {
            assertThat(response.getHeaderString(HttpHeaders.CONTENT_TYPE))
                .isEqualTo(CSVFormat.INSTANCE.serializedContentType());
            assertThat(response.getHeaderString("ce-specversion")).isNull();
            assertThat(response.readEntity(byte[].class)).isEqualTo(CSVFormat.INSTANCE.serialize(Data.V1_MIN));
        }
    }

    @Test
    void binaryAnnotationOverridesConfiguredFormat(WebTarget target) {
        try (Response response = target.path("getBinaryEvent").request().get()) {
            assertThat(response.getHeaderString("ce-specversion")).isEqualTo("1.0");
            assertThat(response.getHeaderString("ce-id")).isEqualTo(Data.V1_MIN.getId());
        }
    }
}
