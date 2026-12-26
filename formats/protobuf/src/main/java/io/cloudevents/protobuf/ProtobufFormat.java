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
package io.cloudevents.protobuf;

import com.google.protobuf.InvalidProtocolBufferException;
import io.cloudevents.CloudEvent;
import io.cloudevents.CloudEventData;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.format.BatchEventFormat;
import io.cloudevents.core.format.EventDeserializationException;
import io.cloudevents.core.format.EventSerializationException;
import io.cloudevents.rw.CloudEventDataMapper;
import io.cloudevents.v1.proto.CloudEventBatch;

import java.util.ArrayList;
import java.util.List;

/**
 * The <a href="https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/formats/protobuf-format.md">Protobuf format</a>
 * for single events and batches. Resolve these with {@link io.cloudevents.core.provider.EventFormatProvider}
 * using {@link #PROTO_CONTENT_TYPE} and {@link #BATCH_CONTENT_TYPE}, respectively.
 * Use {@link ProtoCloudEventData#wrap} to carry a Protobuf message as event data.
 */
public class ProtobufFormat implements BatchEventFormat {

    /**
     * The content type for transports sending cloudevents in the protocol buffer format.
     */
    public static final String PROTO_CONTENT_TYPE = "application/cloudevents+protobuf";
    /**
     * The content type for a Protobuf {@link CloudEventBatch}.
     */
    public static final String BATCH_CONTENT_TYPE = "application/cloudevents-batch+protobuf";
    /**
     * The content type to set for the "datacontenttype" attribute if the data is stored in protocol buffer format.
     * Note that if this content type is used, the stored data must be wrapped in {@link com.google.protobuf.Any} as specified by the protobuf format spec.
     */
    public static final String PROTO_DATA_CONTENT_TYPE = "application/protobuf";


    @Override
    public byte[] serialize(CloudEvent event) throws EventSerializationException {
        try {
            final io.cloudevents.v1.proto.CloudEvent asProto = ProtoSerializer.toProto(event);
            return asProto.toByteArray();
        } catch (InvalidProtocolBufferException e) {
            throw new EventSerializationException(e);
        }
    }

    @Override
    public CloudEvent deserialize(byte[] bytes, CloudEventDataMapper<? extends CloudEventData> mapper)
	    throws EventDeserializationException {
        try {
            final io.cloudevents.v1.proto.CloudEvent ceProto = io.cloudevents.v1.proto.CloudEvent.parseFrom(bytes);
            return new ProtoDeserializer(ceProto).read(CloudEventBuilder::fromSpecVersion);
        } catch (InvalidProtocolBufferException e) {
            throw new EventDeserializationException(e);
        }
    }

    @Override
    public String serializedContentType() {
        return PROTO_CONTENT_TYPE;
    }

    @Override
    public String batchContentType() {
        return BATCH_CONTENT_TYPE;
    }

    @Override
    public byte[] serializeBatch(List<CloudEvent> events) {
        if (!BatchEventFormat.hasSameSpecVersion(events)) {
            throw new EventSerializationException(
                new IllegalArgumentException("Expected non-null CloudEvents with the same specversion"));
        }
        try {
            CloudEventBatch.Builder batch = CloudEventBatch.newBuilder();
            for (CloudEvent event : events) {
                io.cloudevents.v1.proto.CloudEvent proto = ProtoSerializer.toProto(event);
                checkRequiredAttributes(proto);
                batch.addEvents(proto);
            }
            return batch.build().toByteArray();
        } catch (InvalidProtocolBufferException | RuntimeException e) {
            throw new EventSerializationException(e);
        }
    }

    @Override
    public List<CloudEvent> deserializeBatch(byte[] bytes) {
        try {
            CloudEventBatch batch = CloudEventBatch.parseFrom(bytes);
            List<CloudEvent> events = new ArrayList<>(batch.getEventsCount());
            for (io.cloudevents.v1.proto.CloudEvent proto : batch.getEventsList()) {
                checkRequiredAttributes(proto);
                events.add(new ProtoDeserializer(proto).read(CloudEventBuilder::fromSpecVersion));
            }
            if (!BatchEventFormat.hasSameSpecVersion(events)) {
                throw new IllegalArgumentException("Expected CloudEvents with the same specversion");
            }
            return events;
        } catch (InvalidProtocolBufferException | RuntimeException e) {
            throw new EventDeserializationException(e);
        }
    }

    private static void checkRequiredAttributes(io.cloudevents.v1.proto.CloudEvent event) {
        // Proto3 returns empty strings for omitted scalar fields.
        if (event.getId().isEmpty() || event.getSource().isEmpty() || event.getType().isEmpty()
            || event.getSpecVersion().isEmpty()) {
            throw new IllegalArgumentException("Each CloudEvent requires id, source, type and specversion");
        }
    }
}
