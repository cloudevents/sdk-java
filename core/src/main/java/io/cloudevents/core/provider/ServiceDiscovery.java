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

import java.util.ServiceLoader;

final class ServiceDiscovery {
    private ServiceDiscovery() {
    }

    static <T> ServiceLoader<T> load(Class<T> service) {
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        ServiceLoader<T> providers = ServiceLoader.load(service, contextLoader);
        // The first caller may be a worker that cannot see application services.
        // Preserve the context loader's provider set and ordering when it finds any.
        ClassLoader definingLoader = service.getClassLoader();
        if (contextLoader != definingLoader && !providers.iterator().hasNext()) {
            return ServiceLoader.load(service, definingLoader);
        }
        return providers;
    }
}
