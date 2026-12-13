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
package io.cloudevents.spring.messaging;

import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

import io.cloudevents.SpecVersion;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.core.impl.StringUtils;
import io.cloudevents.core.message.impl.BaseGenericBinaryMessageReaderImpl;

import static io.cloudevents.spring.messaging.CloudEventsHeaders.CE_PREFIX;
import static io.cloudevents.spring.messaging.CloudEventsHeaders.KAFKA_CE_PREFIX;
import static io.cloudevents.spring.messaging.CloudEventsHeaders.KAFKA_CONTENT_TYPE;
import static org.springframework.messaging.MessageHeaders.CONTENT_TYPE;

/**
 * Utility for converting maps (message headers) to `CloudEvent` contexts.
 *
 * @author Dave Syer
 *
 */
class MessageBinaryMessageReader extends BaseGenericBinaryMessageReaderImpl<String, Object> {

	private final Map<String, Object> headers;

	private final String prefix;

	private final String contentTypeHeader;

	public MessageBinaryMessageReader(SpecVersion version, Map<String, Object> headers, byte[] payload, boolean kafka) {
		super(version, payload == null ? null : BytesCloudEventData.wrap(payload));
		this.headers = headers;
		this.prefix = kafka ? KAFKA_CE_PREFIX : CE_PREFIX;
		this.contentTypeHeader = kafka && headers.get(KAFKA_CONTENT_TYPE) != null ? KAFKA_CONTENT_TYPE : CONTENT_TYPE;
	}

	public MessageBinaryMessageReader(SpecVersion version, Map<String, Object> headers) {
		this(version, headers, null, false);
	}

	@Override
	protected boolean isContentTypeHeader(String key) {
		return contentTypeHeader.equalsIgnoreCase(key);
	}

	@Override
	protected boolean isCloudEventsHeader(String key) {
		return key != null && key.length() > prefix.length() && StringUtils.startsWithIgnoreCase(key, prefix);
	}

	@Override
	protected String toCloudEventsKey(String key) {
		return key.substring(prefix.length()).toLowerCase(Locale.ROOT);
	}

	@Override
	protected void forEachHeader(BiConsumer<String, Object> fn) {
		headers.forEach(fn);
	}

	@Override
	protected String toCloudEventsValue(Object value) {
		return CloudEventsHeaders.stringValue(value);
	}

}
