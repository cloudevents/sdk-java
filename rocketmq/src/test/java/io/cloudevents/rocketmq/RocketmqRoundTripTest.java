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

package io.cloudevents.rocketmq;

import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.message.Encoding;
import io.cloudevents.core.message.MessageReader;
import io.cloudevents.core.message.MessageWriter;
import io.cloudevents.jackson.JsonFormat;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.apache.rocketmq.client.apis.message.Message;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Round-trip tests: a {@link CloudEvent} written into a RocketMQ message must be readable
 * back as an equivalent {@link CloudEvent}.
 */
public class RocketmqRoundTripTest {

    @Test
    public void binaryRoundTripKeepsStringExtension() {
        final CloudEvent event = CloudEventBuilder.v1()
            .withId("1234")
            .withType("type")
            .withSource(URI.create("/source"))
            .withData(Data.CONTENT_TYPE, Data.PAYLOAD)
            .withExtension("myext", "myvalue")
            .build();

        final MessageWriter<?, Message> writer = RocketMqMessageFactory.createWriter("topic");
        final Message message = writer.writeBinary(event);
        assertThat(message.getProperties()).containsEntry("CE_myext", "myvalue").doesNotContainKey("myext");

        final CloudEvent read = readerFor(message).toEvent();

        assertThat(read).isEqualTo(event);
    }

    @Test
    public void binaryRoundTripKeepsExtensionWithoutData() {
        final CloudEvent event = CloudEventBuilder.v1()
            .withId("1234")
            .withType("type")
            .withSource(URI.create("/source"))
            .withExtension("myext", "myvalue")
            .build();

        final Message message = RocketMqMessageFactory.createWriter("topic").writeBinary(event);

        assertThat(message.getProperties()).containsEntry("CE_myext", "myvalue").doesNotContainKey("myext");
        assertThat(readerFor(message).toEvent()).isEqualTo(event);
    }

    @Test
    public void structuredRoundTripKeepsContenttypeExtension() {
        final CloudEvent event = CloudEventBuilder.v1()
            .withId("1234")
            .withType("type")
            .withSource(URI.create("/source"))
            .withDataContentType(Data.CONTENT_TYPE)
            .withExtension("contenttype", "text/plain")
            .build();

        final Message message = RocketMqMessageFactory.createWriter("topic").writeStructured(event, JsonFormat.CONTENT_TYPE);

        assertThat(message.getProperties()).containsExactlyEntriesOf(Map.of("CE_contenttype", JsonFormat.CONTENT_TYPE));
        final MessageReader reader = readerFor(message);
        assertThat(reader.getEncoding()).isEqualTo(Encoding.STRUCTURED);
        assertThat(reader.toEvent()).isEqualTo(event);
    }

    private static MessageReader readerFor(final Message message) {
        return RocketMqMessageFactory.createReader(
            message.getProperties().get(RocketmqConstants.PROPERTY_CONTENT_TYPE),
            message.getProperties(),
            bodyOf(message)
        );
    }

    private static byte[] bodyOf(final Message message) {
        final ByteBuffer buffer = message.getBody();
        final byte[] body = new byte[buffer.remaining()];
        buffer.get(body);
        return body;
    }

    private static final class Data {
        static final String CONTENT_TYPE = "application/json";
        static final byte[] PAYLOAD = "{}".getBytes(StandardCharsets.UTF_8);
    }
}
