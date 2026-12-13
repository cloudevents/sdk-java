---
title: CloudEvents Json Jackson 3
nav_order: 4
---

# CloudEvents JSON Jackson 3

[![Javadocs](http://www.javadoc.io/badge/io.cloudevents/cloudevents-json-jackson3.svg?color=green)](http://www.javadoc.io/doc/io.cloudevents/cloudevents-json-jackson3)

This module provides the JSON `EventFormat` implementation using Jackson 3 and a
`PojoCloudEventDataMapper` to convert `CloudEventData` to POJOs using the
Jackson `ObjectMapper`.

For Maven-based projects, use the following dependency:

```xml
<dependency>
    <groupId>io.cloudevents</groupId>
    <artifactId>cloudevents-json-jackson3</artifactId>
    <version>5.1.0</version>
</dependency>
```

## Using the JSON Event Format

You don't need to perform any operation to configure the module, more than
adding the dependency to your project:

```java
import io.cloudevents.CloudEvent;
import io.cloudevents.core.format.ContentType;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.core.builder.CloudEventBuilder;

CloudEvent event = CloudEventBuilder.v1()
    .withId("hello")
    .withType("example.vertx")
    .withSource(URI.create("http://localhost"))
    .build();

byte[]serialized = EventFormatProvider
    .getInstance()
    .resolveFormat(ContentType.JSON)
    .serialize(event);
```

The `EventFormatProvider` will resolve automatically the `JsonFormat` using the
`ServiceLoader` APIs.

## JSON batches

Use `application/cloudevents-batch+json` for a JSON array of events, including
an empty array. Resolve the batch format separately from a single event.

```java
import io.cloudevents.core.format.BatchEventFormat;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.jackson3.JsonFormat;
import java.util.List;

BatchEventFormat format = EventFormatProvider.getInstance()
    .resolveBatchFormat(JsonFormat.BATCH_CONTENT_TYPE);
byte[] batch = format.serializeBatch(List.of(event));
List<CloudEvent> events = format.deserializeBatch(batch);
```

Events retain their order. If any element is invalid, deserialization fails
for the whole batch. A configured `JsonFormat` also exposes these methods
and applies its options to each event.

## Mapping `CloudEventData` to POJOs using Jackson `ObjectMapper`

Using the Jackson `ObjectMapper`, you can easily extract a POJO starting from
any `CloudEventData`:

```java
import io.cloudevents.core.data.PojoCloudEventData;
import io.cloudevents.jackson3.PojoCloudEventDataMapper;

import static io.cloudevents.core.CloudEventUtils.mapData;

PojoCloudEventData<User> cloudEventData = mapData(
    inputEvent,
    PojoCloudEventDataMapper.from(objectMapper, User.class)
);
// check if cloudEventData is null
User user = cloudEventData.getValue();
```
