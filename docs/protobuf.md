---
title: CloudEvents Protocol Buffers
nav_order: 4
---

# CloudEvents Protocol Buffers

[![Javadocs](http://www.javadoc.io/badge/io.cloudevents/cloudevents-protobuf.svg?color=green)](http://www.javadoc.io/doc/io.cloudevents/cloudevents-protobuf)

This module provides the Protocol Buffer (protobuf) `EventFormat` implementation using the Java
Protobuf runtime and classes generated from the CloudEvents
[proto spec](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/formats/cloudevents.proto).

# Setup
For Maven-based projects, use the following dependency:

```xml
<dependency>
    <groupId>io.cloudevents</groupId>
    <artifactId>cloudevents-protobuf</artifactId>
    <version>5.1.0</version>
</dependency>
```

If a framework BOM manages `protobuf-java`, check that it selects a
[compatible runtime](https://protobuf.dev/support/cross-version-runtime-guarantee/).
A runtime older than the code generator used by `cloudevents-protobuf` can
fail when loading the generated classes. Align the Protobuf BOM with the
version in the [module POM](https://github.com/cloudevents/sdk-java/blob/main/formats/protobuf/pom.xml)
for your SDK release.

## Using the Protobuf Event Format

### Event serialization

```java
import io.cloudevents.CloudEvent;
import io.cloudevents.core.format.ContentType;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.core.builder.CloudEventBuilder;
import java.net.URI;

CloudEvent event = CloudEventBuilder.v1()
    .withId("hello")
    .withType("example.vertx")
    .withSource(URI.create("http://localhost"))
    .build();

byte[] serialized = EventFormatProvider
    .getInstance()
    .resolveFormat(ContentType.PROTO)
    .serialize(event);
```

The `EventFormatProvider` will automatically resolve the `ProtobufFormat` using the
`ServiceLoader` APIs.

### Event batches

Use `cloudevents-protobuf` 5.2.0 or later for batches. The 5.1.0 dependency
above supports single events.

The [Protobuf Batch Format](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/formats/protobuf-format.md#5-batch-format)
uses `application/cloudevents-batch+protobuf`. Resolve this media type separately
and pass the event from the previous example in a list.

```java
import io.cloudevents.core.format.BatchEventFormat;
import io.cloudevents.protobuf.ProtobufFormat;
import java.util.List;

BatchEventFormat format = EventFormatProvider.getInstance()
    .resolveBatchFormat(ProtobufFormat.BATCH_CONTENT_TYPE);
byte[] batch = format.serializeBatch(List.of(event));
List<CloudEvent> events = format.deserializeBatch(batch);
```

The `CloudEventBatch` message preserves event order. Events may have different
sources and payloads, but must share a `specversion`. An invalid event fails
the whole batch. An empty batch encodes to zero bytes. If an HTTP framework
treats a zero-length body as missing, make the request body optional and
map an absent body to an empty list when the batch media type is present.

## Passing Protobuf messages as CloudEvent data.

The `ProtoCloudEventData` capability provides a convenience mechanism to handle Protobuf message object data.

### Building

```java
// Build my business event message.
com.google.protobuf.Message myMessage = ..... ;

// Wrap the protobuf message as CloudEventData.
CloudEventData ceData = ProtoCloudEventData.wrap(myMessage);

// Build the CloudEvent
CloudEvent event = CloudEventBuilder.v1()
    .withId("hello")
    .withType("example.protodata")
    .withSource(URI.create("http://localhost"))
    .withData(ceData)
    .build();
```

### Reading

If the `ProtobufFormat` is used to deserialize a CloudEvent that contains a protobuf message object as data you can use
the `ProtoCloudEventData` to access it as an 'Any' directly.

```java

// Deserialize the event.
CloudEvent myEvent = eventFormat.deserialize(raw);

// Get the Data
CloudEventData eventData = myEvent.getData();

if (ceData instanceOf ProtoCloudEventData) {

    // Obtain the protobuf 'any'
    Any anAny = ((ProtoCloudEventData) eventData).getAny();

    ...
}

```

