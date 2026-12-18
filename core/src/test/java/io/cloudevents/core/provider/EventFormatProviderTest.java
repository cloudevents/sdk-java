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

package io.cloudevents.core.provider;

import io.cloudevents.core.format.EventFormat;
import io.cloudevents.core.mock.CSVFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

public class EventFormatProviderTest {

    @Test
    void resolveCSV() {
        assertThat(EventFormatProvider.getInstance().resolveFormat(CSVFormat.INSTANCE.serializedContentType()))
            .isInstanceOf(CSVFormat.class);
    }

    @Test
    void resolveCSVWithParams() {
        assertThat(EventFormatProvider.getInstance().resolveFormat(CSVFormat.INSTANCE.serializedContentType() + "; charset=utf8"))
            .isInstanceOf(CSVFormat.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "APPLICATION/CLOUDEVENTS+CSV",
        "Application/CloudEvents+Csv",
        "application/CLOUDEVENTS+csv; charset=UTF-8",
        "application/cloudevents+csv ; charset=UTF-8",
        "APPLICATION/CLOUDEVENTS+CSV\t; charset=UTF-8"
    })
    void resolveCSVWithCaseInsensitiveContentType(String contentType) {
        assertThat(EventFormatProvider.getInstance().resolveFormat(contentType))
            .isInstanceOf(CSVFormat.class);
    }

    @Test
    void registerFormatWithMixedCaseContentType() {
        EventFormatProvider provider = EventFormatProvider.getInstance();
        EventFormat original = provider.resolveFormat(CSVFormat.INSTANCE.serializedContentType());
        CSVFormat format = new CSVFormat() {
            @Override
            public String serializedContentType() {
                return "Application/CloudEvents+CSV";
            }
        };

        try {
            provider.registerFormat(format);
            assertThat(provider.resolveFormat("application/cloudevents+csv")).isSameAs(format);
            assertThat(provider.resolveFormat("APPLICATION/CLOUDEVENTS+CSV")).isSameAs(format);
        } finally {
            provider.registerFormat(original);
        }
    }

    @Test
    void listTypes() {
        assertThat(EventFormatProvider.getInstance().getContentTypes()).hasSize(1);
    }

}
