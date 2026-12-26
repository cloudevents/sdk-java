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
import io.cloudevents.core.test.CloudEventCustomValidator;
import io.cloudevents.core.validator.CloudEventValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ServiceConfigurationError;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceDiscoveryTest {

    @Test
    void fallsBackWhenTheContextLoaderCannotSeeProviders() {
        withContextLoader(ClassLoader.getPlatformClassLoader(), () -> {
            assertThat(ServiceDiscovery.load(EventFormat.class))
                .hasExactlyElementsOfTypes(CSVFormat.class);
            assertThat(ServiceDiscovery.load(CloudEventValidator.class))
                .hasExactlyElementsOfTypes(CloudEventCustomValidator.class);
        });
    }

    @Test
    void preservesProvidersAndOrderingFromTheContextLoader(@TempDir Path directory) throws IOException {
        try (URLClassLoader loader = contextLoader(directory, CustomCSVFormat.class.getName())) {
            withContextLoader(loader, () -> assertThat(ServiceDiscovery.load(EventFormat.class))
                .hasExactlyElementsOfTypes(CSVFormat.class, CustomCSVFormat.class));
        }
    }

    @Test
    void reportsInvalidProviders(@TempDir Path directory) throws IOException {
        try (URLClassLoader loader = contextLoader(directory, "missing.Format")) {
            withContextLoader(loader, () -> assertThatThrownBy(() ->
                ServiceDiscovery.load(EventFormat.class).forEach(format -> {}))
                .isInstanceOf(ServiceConfigurationError.class));
        }
    }

    private URLClassLoader contextLoader(Path directory, String provider) throws IOException {
        Path services = Files.createDirectories(directory.resolve("META-INF/services"));
        Files.writeString(services.resolve(EventFormat.class.getName()), provider);
        return new URLClassLoader(new URL[]{directory.toUri().toURL()}, EventFormat.class.getClassLoader());
    }

    private void withContextLoader(ClassLoader loader, Runnable test) {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(loader);
            test.run();
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    public static class CustomCSVFormat extends CSVFormat {
    }
}
