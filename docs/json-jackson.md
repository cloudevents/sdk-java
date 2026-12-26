---
title: CloudEvents Json Jackson 2
nav_order: 4
---

# CloudEvents JSON Jackson 2

[![Javadocs](http://www.javadoc.io/badge/io.cloudevents/cloudevents-json-jackson.svg?color=green)](http://www.javadoc.io/doc/io.cloudevents/cloudevents-json-jackson)

This module provides the JSON `EventFormat` implementation using Jackson 2 and a
`PojoCloudEventDataMapper` to convert `CloudEventData` to POJOs using the
Jackson `ObjectMapper`.

For Maven-based projects, use the following dependency:

```xml
<dependency>
    <groupId>io.cloudevents</groupId>
    <artifactId>cloudevents-json-jackson</artifactId>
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

byte[] serialized = EventFormatProvider
    .getInstance()
    .resolveFormat(ContentType.JSON)
    .serialize(event);
```

The `EventFormatProvider` will resolve automatically the `JsonFormat` using the
`ServiceLoader` APIs.

If you use your own Jackson mapper to write the entire event, register
the CloudEvents module when building the mapper. A plain bean serializer
can produce `"specVersion":"V1"` where the JSON event format requires
`"specversion":"1.0"` for a v1 event.

```java
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.cloudevents.jackson.JsonFormat;

JsonMapper objectMapper = JsonMapper.builder()
    .addModule(JsonFormat.getCloudEventJacksonModule())
    .build();
```

## JSON batches

Use `application/cloudevents-batch+json` for a JSON array of events, including
an empty array. Resolve the batch format separately from a single event.

```java
import io.cloudevents.core.format.BatchEventFormat;
import io.cloudevents.core.provider.EventFormatProvider;
import io.cloudevents.jackson.JsonFormat;
import java.util.List;

BatchEventFormat format = EventFormatProvider.getInstance()
    .resolveBatchFormat(JsonFormat.BATCH_CONTENT_TYPE);
byte[] batch = format.serializeBatch(List.of(event));
List<CloudEvent> events = format.deserializeBatch(batch);
```

Events retain their order and must all have the same `specversion`. An
invalid event fails the whole batch. A configured `JsonFormat` also exposes
these methods and applies its options to each event.

These batch APIs require version 5.2.0 or later. The dependency example above
pins the latest published release; update its version when using batches.

## Mapping `CloudEventData` to POJOs using Jackson `ObjectMapper`

Using the Jackson `ObjectMapper`, you can easily extract a POJO starting from
any `CloudEventData`:

```java
import io.cloudevents.core.data.PojoCloudEventData;
import io.cloudevents.jackson.PojoCloudEventDataMapper;

import static io.cloudevents.core.CloudEventUtils.mapData;

PojoCloudEventData<User> cloudEventData = mapData(
    inputEvent,
    PojoCloudEventDataMapper.from(objectMapper, User.class)
);
if (cloudEventData != null) {
    User user = cloudEventData.getValue();
}
```

### Selecting a payload class from the event type

The mapper sees only `data`. If the discriminator is the CloudEvent's
`type` attribute, select a known payload class before calling `mapData`.
The payload itself needs no type field.

```java
sealed interface Payload permits Created, Deleted {}
record Created(String name) implements Payload {}
record Deleted(int id) implements Payload {}

static Payload readPayload(CloudEvent event, JsonMapper mapper) {
    Class<? extends Payload> target = switch (event.getType()) {
        case "example.created" -> Created.class;
        case "example.deleted" -> Deleted.class;
        default -> throw new IllegalArgumentException("Unknown event type " + event.getType());
    };
    var data = mapData(event, PojoCloudEventDataMapper.from(mapper, target));
    return data == null ? null : data.getValue();
}
```

### Reading typed extensions

JSON represents timestamp and binary extensions as strings. An arbitrary
string could also look like a timestamp or Base64. Decode only the names
whose types are defined by your extension contract. For example, for an
event with required `expires` and `digest` extensions:

```java
import io.cloudevents.types.Time;
import java.time.OffsetDateTime;
import java.util.Base64;

OffsetDateTime expires = Time.parseTime((String) event.getExtension("expires"));
byte[] digest = Base64.getDecoder().decode((String) event.getExtension("digest"));
```
