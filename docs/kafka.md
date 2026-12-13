---
title: CloudEvents Kafka
nav_order: 5
---

# CloudEvents Kafka

[![Javadocs](http://www.javadoc.io/badge/io.cloudevents/cloudevents-kafka.svg?color=green)](http://www.javadoc.io/doc/io.cloudevents/cloudevents-kafka)

Implementation of Kafka Protocol Binding to send and receive CloudEvents.

For Maven-based projects, use the following to configure the
[Kafka Protocol Binding](https://github.com/cloudevents/spec/blob/main/kafka-protocol-binding.md):

```xml
<dependency>
    <groupId>io.cloudevents</groupId>
    <artifactId>cloudevents-kafka</artifactId>
    <version>5.1.0</version>
</dependency>
```

### Producing CloudEvents

To produce CloudEvents in Kafka, configure the KafkaProducer to use the provided
`CloudEventSerializer`:

```java
import java.util.Properties;

import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.kafka.CloudEventSerializer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;

public class CloudEventProducer {

    public static void main(String[] args) {
        Properties props = new Properties();

        // Other config props
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, CloudEventSerializer.class);

        try (KafkaProducer<String, CloudEvent> producer = new KafkaProducer<>(props)) {

            // Build an event
            CloudEvent event = CloudEventBuilder.v1()
                .withId("hello")
                .withType("example.kafka")
                .withSource(URI.create("http://localhost"))
                .build();

            // Produce the event
            producer.send(new ProducerRecord<>("your.topic", event));
        }
    }
}
```

You can configure the Encoding and EventFormat to use to emit the event.

Check out the
[`CloudEventSerializer`](https://github.com/cloudevents/sdk-java/tree/main/kafka/src/main/java/io/cloudevents/kafka/CloudEventSerializer.java)
javadoc for more info.

### Partition key extension

If you want your producer to use the `partitionkey` extension, you can use the
PartitionKeyExtensionInterceptor.

```java
producerProps.put(
    ProducerConfig.INTERCEPTOR_CLASSES_CONFIG,
    io.cloudevents.kafka.PartitionKeyExtensionInterceptor.class
);
```

When using in your producer, this interceptor will pick the `partitionkey`
extension from the event and will set it as record key, regardless of the input record key.
Check out the [`PartitionKeyExtensionInterceptor`](https://github.com/cloudevents/sdk-java/tree/main/kafka/src/main/java/io/cloudevents/kafka/PartitionKeyExtensionInterceptor.java)
javadoc for more info.

## Consuming CloudEvents

To consume CloudEvents in Kafka, configure the KafkaConsumer to use the provided
`CloudEventDeserializer`:

```java
import java.time.Duration;
import java.util.Properties;

import io.cloudevents.CloudEvent;
import io.cloudevents.kafka.CloudEventDeserializer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

public class CloudEventConsumer {

    public static void main(String[] args) {
        Properties props = new Properties();

        // Other config props
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, CloudEventDeserializer.class);

        try (KafkaConsumer<String, CloudEvent> consumer = new KafkaConsumer<>(props)) {

            ConsumerRecords<String, CloudEvent> records = consumer.poll(Duration.ofSeconds(10));

            records.forEach(rec -> {
                System.out.println(rec.value().toString());
            });
        }
    }
}
```

## Structured JSON records and Kafka Streams

For a structured JSON record, include a JSON event format module such as
[Jackson 2](json-jackson.md) and preserve the Kafka `content-type` header
(`application/cloudevents+json`). The deserializer uses this header to select
the format. For a binary event with no data, the record value can be null and
the event attributes are in the headers. Consumers that discard null values
before deserialization will also discard these events.

### Materializing a table without record headers

The Kafka binding uses the serializer and deserializer methods that accept
headers. Some state stores call the two-argument methods instead. For example,
Kafka Streams 2.8.0 can throw `UnsupportedOperationException` from
`ValueAndTimestampSerializer` when a table uses `CloudEventSerializer`.

Keep the Kafka binding for the input topic. For the store, encode the entire
event as JSON so it can be read back without headers. Preserve nulls for
deletions. This example uses Jackson 2 and an in-memory store:

```java
import io.cloudevents.CloudEvent;
import io.cloudevents.jackson.JsonFormat;
import io.cloudevents.kafka.CloudEventDeserializer;
import io.cloudevents.kafka.CloudEventSerializer;
import org.apache.kafka.common.serialization.*;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.streams.state.Stores;

StreamsBuilder builder = new StreamsBuilder();
Serde<CloudEvent> wire = Serdes.serdeFrom(
    new CloudEventSerializer(), new CloudEventDeserializer());

JsonFormat json = new JsonFormat();
Serializer<CloudEvent> writer = (topic, event) ->
    event == null ? null : json.serialize(event);
Deserializer<CloudEvent> reader = (topic, bytes) ->
    bytes == null ? null : json.deserialize(bytes);
Serde<CloudEvent> state = Serdes.serdeFrom(writer, reader);

KTable<String, CloudEvent> table = builder
    .stream("events", Consumed.with(Serdes.String(), wire))
    .toTable(Materialized.<String, CloudEvent>as(Stores.inMemoryKeyValueStore("events-store"))
        .withKeySerde(Serdes.String())
        .withValueSerde(state));
```

Use `stream(...).toTable(...)` here so the source and store can use separate
Serdes. In Kafka Streams 2.8.0, `table(...)` can use the source Serde for the
store even when a different value Serde is supplied in `Materialized`.
