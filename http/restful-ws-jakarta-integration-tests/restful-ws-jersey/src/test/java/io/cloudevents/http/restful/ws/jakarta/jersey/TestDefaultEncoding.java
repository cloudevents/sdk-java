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
import io.cloudevents.core.mock.CSVFormat;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.core.test.Data;
import io.cloudevents.http.restful.ws.CloudEventsProvider;
import io.cloudevents.http.restful.ws.TestResource;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import org.glassfish.jersey.server.ResourceConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class TestDefaultEncoding {

    @RegisterExtension
    JerseyExtension jersey = new JerseyExtension(() -> new ResourceConfig(TestResource.class)
        .register(CloudEventsProvider.class)
        .property(CloudEventsProvider.DEFAULT_STRUCTURED_FORMAT, CSVFormat.INSTANCE.serializedContentType()));

    @BeforeAll
    static void registerFormat() {
        EventFormatProvider.getInstance().registerFormat(CSVFormat.INSTANCE);
    }

    @Test
    void unannotatedMethodUsesConfiguredFormat(WebTarget target) {
        try (Response response = target.path("getMinEvent").request().get()) {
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
