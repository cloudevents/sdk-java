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

import io.cloudevents.SpecVersion;
import io.cloudevents.core.message.Encoding;
import io.cloudevents.core.message.MessageReader;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static io.cloudevents.core.test.Data.*;
import static org.assertj.core.api.Assertions.assertThat;

public class LocaleTest {

    @Test
    void testReadBinaryWithCapitalizedHeaderNamesInTurkishLocale() {
        Locale defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            Map<String, String> headers = new HashMap<>();
            headers.put("Ce-Specversion", SpecVersion.V1.toString());
            headers.put("Ce-Id", ID);
            headers.put("Ce-Type", TYPE);
            headers.put("Ce-Source", SOURCE.toString());
            MessageReader message = HttpMessageFactory.createReader(headers::forEach, null);
            assertThat(message.getEncoding())
                .isEqualTo(Encoding.BINARY);
            assertThat(message.toEvent())
                .isEqualTo(V1_MIN);
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }
}
