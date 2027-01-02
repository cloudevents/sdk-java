---
title: CloudEvents NATS
nav_order: 5
---

# CloudEvents with NATS and JetStream

`NatsMessageFactory` reads and writes [jnats](https://github.com/nats-io/nats.java)
messages. Use the same factory for Core NATS and JetStream. Your application
manages connections, subscriptions and acknowledgements.

## Dependencies

Use the SDK version you built from this branch. Add one JSON event format for
structured messages. Binary mode only needs `cloudevents-nats`.

```xml
<dependency>
    <groupId>io.cloudevents</groupId>
    <artifactId>cloudevents-nats</artifactId>
    <version>5.2.0-SNAPSHOT</version>
</dependency>
<dependency>
    <groupId>io.cloudevents</groupId>
    <artifactId>cloudevents-json-jackson</artifactId>
    <version>5.2.0-SNAPSHOT</version>
</dependency>
```

## Publish and receive events

The writer takes the NATS routing subject. An event's optional `subject`
attribute travels with the event independently. The reader determines the
encoding from the incoming message.

The Core NATS example subscribes before publishing a binary event.
The JetStream example publishes a structured JSON event and reads from an
existing pull consumer named `reader` on stream `ORDERS`. Configure the stream
to capture `orders.saved` and the consumer to require explicit acknowledgements.

```java
import io.cloudevents.CloudEvent;
import io.cloudevents.core.format.ContentType;
import io.cloudevents.nats.NatsMessageFactory;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.Message;
import io.nats.client.Subscription;

import java.time.Duration;
import java.util.function.Consumer;

public class NatsExample {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    public static void core(Connection nc, CloudEvent event, Consumer<CloudEvent> handle) throws Exception {
        String subject = "orders.created";
        Subscription subscription = nc.subscribe(subject);
        try {
            nc.publish(NatsMessageFactory.createWriter(subject).writeBinary(event));
            Message message = subscription.nextMessage(TIMEOUT);
            if (message != null) {
                handle.accept(NatsMessageFactory.createReader(message).toEvent());
            }
        } finally {
            subscription.unsubscribe();
        }
    }

    public static void jetStream(Connection nc, CloudEvent event, Consumer<CloudEvent> handle) throws Exception {
        JetStream js = nc.jetStream();
        var writer = NatsMessageFactory.createWriter("orders.saved");
        js.publish(writer.writeStructured(event, ContentType.JSON.value()));

        var consumer = js.getConsumerContext("ORDERS", "reader");
        Message message = consumer.next(TIMEOUT);
        if (message != null) {
            handle.accept(NatsMessageFactory.createReader(message).toEvent());
            message.ackSync(TIMEOUT);
        }
    }
}
```

The JetStream consumer acknowledges a message only after the handler returns
successfully. If decoding or processing fails, JetStream can redeliver it.

## Wire format

The writer uses NATS headers (NATS 2.2 or later) following the
[draft NATS binding](https://github.com/cloudevents/spec/blob/main/cloudevents/bindings/nats-protocol-binding.md).

* **Binary** carries the original data bytes in the payload. Each attribute,
  including `ce-datacontenttype`, has a `ce-` header. Extensions are read as
  strings. A zero-length payload is read as absent data because NATS cannot
  distinguish the two cases.
* **Structured** carries the entire event as UTF-8 JSON with
  `Content-Type: application/cloudevents+json`. Either the
  [Jackson 2](json-jackson.md) or [Jackson 3](json-jackson3.md) module can
  supply the JSON format.
* **Headerless** messages are read as JSON for compatibility with the
  [1.0.2 binding](https://github.com/cloudevents/spec/blob/v1.0.2/cloudevents/bindings/nats-protocol-binding.md).
  For a server without header support, publish the JSON format's serialized
  event bytes directly with `nc.publish(subject, bytes)`.
