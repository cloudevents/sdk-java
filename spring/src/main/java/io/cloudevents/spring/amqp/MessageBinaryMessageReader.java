/*
 * Copyright 2020-Present The CloudEvents Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.cloudevents.spring.amqp;

import io.cloudevents.SpecVersion;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.core.message.impl.BaseBinaryMessageReader;
import io.cloudevents.rw.CloudEventDataMapper;
import io.cloudevents.rw.CloudEventWriter;
import io.cloudevents.rw.CloudEventWriterFactory;
import org.springframework.amqp.core.MessageProperties;

/**
 * Reads application headers and the AMQP content type property.
 *
 * @author Lars Michele
 */
final class MessageBinaryMessageReader extends BaseBinaryMessageReader {

	private final SpecVersion version;
	private final MessageProperties properties;
	private final byte[] body;
	private final String contentType;

	MessageBinaryMessageReader(SpecVersion version, MessageProperties properties, byte[] body, String contentType) {
		this.version = version;
		this.properties = properties;
		this.body = body;
		this.contentType = contentType;
	}

	@Override
	public <W extends CloudEventWriter<R>, R> R read(CloudEventWriterFactory<W, R> factory,
													CloudEventDataMapper<?> mapper) {
		W writer = factory.create(version);
		if (contentType != null) {
			writer.withContextAttribute("datacontenttype", contentType);
		}
		properties.getHeaders().forEach((key, value) -> {
			if (value == null || !CloudEventsHeaders.isEventHeader(key)) {
				return;
			}
			String name = CloudEventsHeaders.attributeName(key);
			if (name.isEmpty() || name.equals("specversion") || name.equals("datacontenttype")) {
				return;
			}
			// Check conflicting aliases once, regardless of map iteration order.
			if (key.startsWith(CloudEventsHeaders.ALTERNATE)
				&& properties.getHeader(CloudEventsHeaders.PREFIX + name) != null) {
				return;
			}
			writer.withContextAttribute(name, CloudEventsHeaders.attribute(properties, name));
		});
		if (body != null && body.length > 0) {
			return writer.end(mapper.map(BytesCloudEventData.wrap(body)));
		}
		return writer.end();
	}
}
