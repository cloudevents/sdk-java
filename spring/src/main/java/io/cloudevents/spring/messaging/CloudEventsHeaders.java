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

import java.nio.charset.StandardCharsets;
import java.util.Map;

public class CloudEventsHeaders {

	public static final String CE_PREFIX = "ce-";

	public static final String SPEC_VERSION = CE_PREFIX + "specversion";

	public static final String CONTENT_TYPE = CE_PREFIX + "datacontenttype";

	// Header names of the Kafka protocol binding. Only CloudEventMessageConverter.forKafka() writes them.
	static final String KAFKA_CE_PREFIX = "ce_";

	static final String KAFKA_SPEC_VERSION = KAFKA_CE_PREFIX + "specversion";

	static final String KAFKA_CONTENT_TYPE = "content-type";

	/**
	 * Get the first of the named headers that is present, or null if there is none.
	 */
	static String firstValue(Map<String, Object> headers, String... names) {
		for (String name : names) {
			Object value = headers.get(name);
			if (value != null) {
				return stringValue(value);
			}
		}
		return null;
	}

	/**
	 * Spring Kafka passes the headers of other producers on as byte arrays.
	 */
	static String stringValue(Object value) {
		return value instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : value.toString();
	}

}
