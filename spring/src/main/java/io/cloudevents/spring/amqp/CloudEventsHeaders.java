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

import io.cloudevents.rw.CloudEventRWException;
import io.cloudevents.types.Time;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.Date;

/**
 * AMQP application property names may use either CloudEvents prefix.
 */
final class CloudEventsHeaders {
	static final String PREFIX = "cloudEvents:";
	static final String ALTERNATE = "cloudEvents_";

	private CloudEventsHeaders() {
	}

	static boolean isEventHeader(String key) {
		return key != null && (key.startsWith(PREFIX) || key.startsWith(ALTERNATE));
	}

	static String attributeName(String key) {
		if (key.startsWith(PREFIX)) {
			return key.substring(PREFIX.length());
		}
		return key.substring(ALTERNATE.length());
	}

	static String attribute(MessageProperties properties, String name) {
		String primary = asString(properties.getHeader(PREFIX + name));
		String alternate = asString(properties.getHeader(ALTERNATE + name));
		if (primary != null && alternate != null && !primary.equals(alternate)) {
			throw CloudEventRWException.newOther("Conflicting AMQP values for " + name);
		}
		return primary != null ? primary : alternate;
	}

	static String asString(Object value) {
		if (value instanceof Date timestamp) {
			return Time.writeTime(timestamp.toInstant().atOffset(ZoneOffset.UTC));
		}
		if (value instanceof byte[] bytes) {
			return new String(bytes, StandardCharsets.UTF_8);
		}
		return value == null ? null : value.toString();
	}
}
