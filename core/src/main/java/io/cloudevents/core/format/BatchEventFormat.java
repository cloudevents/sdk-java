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

package io.cloudevents.core.format;

import io.cloudevents.CloudEvent;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * An event format that also supports batches. Batch messages have their own
 * media type and never use the single-event serialization methods.
 */
@ParametersAreNonnullByDefault
public interface BatchEventFormat extends EventFormat {

    /**
     * @return the media type for batches of events
     */
    String batchContentType();

    /**
     * @param events events in wire order, possibly empty
     * @return the encoded batch
     * @throws EventSerializationException if the batch cannot be encoded
     */
    byte[] serializeBatch(List<CloudEvent> events);

    /**
     * @param bytes the encoded batch
     * @return all events in wire order, possibly empty
     * @throws EventDeserializationException if the batch or any event is invalid
     */
    List<CloudEvent> deserializeBatch(byte[] bytes);
}
