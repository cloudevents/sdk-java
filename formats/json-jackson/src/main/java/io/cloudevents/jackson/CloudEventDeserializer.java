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

package io.cloudevents.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.cfg.PackageVersion;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.cloudevents.CloudEvent;
import io.cloudevents.CloudEventData;
import io.cloudevents.SpecVersion;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.core.data.BytesCloudEventData;
import io.cloudevents.rw.CloudEventRWException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Jackson {@link com.fasterxml.jackson.databind.JsonDeserializer} for {@link CloudEvent}
 */
class CloudEventDeserializer extends StdDeserializer<CloudEvent> {
    private final boolean forceExtensionNameLowerCaseDeserialization;
    private final boolean forceIgnoreInvalidExtensionNameDeserialization;
    private final boolean disableDataContentTypeDefaulting;

    protected CloudEventDeserializer() {
        this(false, false, false);
    }

    protected CloudEventDeserializer(
        boolean forceExtensionNameLowerCaseDeserialization,
        boolean forceIgnoreInvalidExtensionNameDeserialization,
        boolean disableDataContentTypeDefaulting
    ) {
        super(CloudEvent.class);
        this.forceExtensionNameLowerCaseDeserialization = forceExtensionNameLowerCaseDeserialization;
        this.forceIgnoreInvalidExtensionNameDeserialization = forceIgnoreInvalidExtensionNameDeserialization;
        this.disableDataContentTypeDefaulting = disableDataContentTypeDefaulting;
    }

    // Keep common fields in fixed slots and allocate a map only for extensions
    // and version-specific fields. Wait for the whole event before interpreting
    // them: specversion and datacontenttype can both follow data.
    private static final class EventFields {
        private JsonNode version;
        private JsonNode id;
        private JsonNode source;
        private JsonNode type;
        private JsonNode dataContentType;
        private JsonNode subject;
        private JsonNode time;
        private JsonNode data;
        private Map<String, JsonNode> remaining;

        private void put(String name, JsonNode value) {
            switch (name) {
                case "specversion" -> version = value;
                case "id" -> id = value;
                case "source" -> source = value;
                case "type" -> type = value;
                case "datacontenttype" -> dataContentType = value;
                case "subject" -> subject = value;
                case "time" -> time = value;
                case "data" -> data = value;
                default -> {
                    if (remaining == null) {
                        remaining = new LinkedHashMap<>();
                    }
                    remaining.put(name, value);
                }
            }
        }

        private JsonNode remove(String name) {
            return remaining == null ? null : remaining.remove(name);
        }
    }

    // Keep references to DatatypeFeature in a separate class. Jackson before 2.14
    // always reads null properties and cannot link the newer isEnabled overload.
    private static final class NodeFeatures {
        static boolean skipsNullProperties(DeserializationContext ctxt) {
            return !ctxt.isEnabled(JsonNodeFeature.READ_NULL_PROPERTIES);
        }
    }

    private static EventFields readFields(JsonParser p, DeserializationContext ctxt) throws IOException {
        EventFields fields = new EventFields();
        if (!p.isExpectedStartObjectToken() || ctxt.isEnabled(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            || (PackageVersion.VERSION.getMinorVersion() >= 14 && NodeFeatures.skipsNullProperties(ctxt))) {
            // Let Jackson handle non-standard input shapes and custom tree policies.
            ObjectNode node = ctxt.readValue(p, ObjectNode.class);
            if (node == null) {
                throw MismatchedInputException.from(p, CloudEvent.class, "Expected a CloudEvent object");
            }
            node.fieldNames().forEachRemaining(name -> fields.put(name, node.get(name)));
            return fields;
        }

        JsonNodeFactory factory = ctxt.getNodeFactory();
        String name;
        while ((name = p.nextFieldName()) != null) {
            // Avoid starting a separate tree reader for each ordinary scalar.
            JsonNode value = switch (p.nextToken()) {
                case VALUE_STRING -> factory.textNode(p.getText());
                case VALUE_TRUE -> factory.booleanNode(true);
                case VALUE_FALSE -> factory.booleanNode(false);
                case VALUE_NULL -> factory.nullNode();
                case VALUE_NUMBER_INT -> p.getNumberType() == JsonParser.NumberType.INT
                    && !ctxt.isEnabled(DeserializationFeature.USE_LONG_FOR_INTS)
                    && !ctxt.isEnabled(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS)
                    ? factory.numberNode(p.getIntValue()) : ctxt.readTree(p);
                default -> ctxt.readTree(p);
            };
            fields.put(name, value);
        }
        if (p.currentToken() != JsonToken.END_OBJECT) {
            throw MismatchedInputException.from(p, CloudEvent.class, "Expected end of CloudEvent object");
        }
        return fields;
    }

    @Override
    public CloudEvent deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        EventFields fields = readFields(p, ctxt);
        try {
            SpecVersion version = SpecVersion.parse(requiredString(p, "specversion", fields.version));
            CloudEventBuilder builder = CloudEventBuilder.fromSpecVersion(version);
            builder.withContextAttribute("id", requiredString(p, "id", fields.id));
            builder.withContextAttribute("source", requiredString(p, "source", fields.source));
            builder.withContextAttribute("type", requiredString(p, "type", fields.type));

            String contentType = optionalString(p, "datacontenttype", fields.dataContentType);
            if (!disableDataContentTypeDefaulting && contentType == null && fields.data != null) {
                contentType = "application/json";
            }
            if (contentType != null) {
                builder.withDataContentType(contentType);
            }
            writeOptional(p, builder, "subject", fields.subject);
            writeOptional(p, builder, "time", fields.time);
            String schema = version == SpecVersion.V1 ? "dataschema" : "schemaurl";
            writeOptional(p, builder, schema, fields.remove(schema));

            CloudEventData data = readData(p, fields, version, contentType);
            if (fields.remaining != null) {
                fields.remaining.forEach((name, value) -> addExtension(builder, name, value));
            }
            return data == null ? builder.end() : builder.end(data);
        } catch (RuntimeException e) {
            MismatchedInputException failure = MismatchedInputException.from(p, CloudEvent.class, e.getMessage());
            failure.initCause(e);
            throw failure;
        }
    }

    private static CloudEventData readData(JsonParser p, EventFields fields, SpecVersion version, String contentType)
        throws IOException {
        boolean encoded = version == SpecVersion.V03
            && "base64".equals(optionalString(p, "datacontentencoding", fields.remove("datacontentencoding")));
        JsonNode base64 = version == SpecVersion.V1 ? fields.remove("data_base64") : null;
        if (base64 != null) {
            if (fields.data != null) {
                throw MismatchedInputException.from(p, CloudEvent.class,
                    "CloudEvent cannot have both 'data' and 'data_base64' fields");
            }
            return BytesCloudEventData.wrap(base64.binaryValue());
        }
        JsonNode data = fields.data;
        if (data == null) {
            return null;
        }
        if (encoded) {
            return BytesCloudEventData.wrap(data.binaryValue());
        }
        if (JsonFormat.dataIsJsonContentType(contentType)) {
            return JsonCloudEventData.wrap(data);
        }
        if (!data.isTextual()) {
            throw MismatchedInputException.from(p, CloudEvent.class,
                "Wrong type " + data.getNodeType() + " for attribute data, expecting STRING. "
                    + "Because content type is not a json, only a string is accepted as data");
        }
        return BytesCloudEventData.wrap(data.asText().getBytes(StandardCharsets.UTF_8));
    }

    private static void writeOptional(JsonParser p, CloudEventBuilder builder, String name, JsonNode node) throws IOException {
        String value = optionalString(p, name, node);
        if (value != null) {
            builder.withContextAttribute(name, value);
        }
    }

    private static String requiredString(JsonParser p, String name, JsonNode node) throws IOException {
        String value = optionalString(p, name, node);
        if (value == null) {
            throw MismatchedInputException.from(p, CloudEvent.class, "Missing mandatory " + name + " attribute");
        }
        return value;
    }

    private static String optionalString(JsonParser p, String name, JsonNode node) throws IOException {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw MismatchedInputException.from(p, CloudEvent.class,
                "Wrong type " + node.getNodeType() + " for attribute " + name + ", expecting STRING");
        }
        return node.asText();
    }

    private void addExtension(CloudEventBuilder builder, String name, JsonNode value) {
        if (forceExtensionNameLowerCaseDeserialization) {
            name = name.toLowerCase(Locale.ROOT);
        }
        if (value.isNull() || (forceIgnoreInvalidExtensionNameDeserialization && !isValidExtensionName(name))) {
            return;
        }
        switch (value.getNodeType()) {
            case BOOLEAN -> builder.withContextAttribute(name, value.booleanValue());
            case NUMBER -> {
                if (!(value.numberValue() instanceof Integer integer)) {
                    throw CloudEventRWException.newInvalidAttributeType(name, value.numberValue());
                }
                builder.withContextAttribute(name, integer);
            }
            case STRING -> builder.withContextAttribute(name, value.asText());
            default -> builder.withContextAttribute(name, value.toString());
        }
    }

    private static boolean isValidExtensionName(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c < 'a' || c > 'z') && (c < '0' || c > '9')) {
                return false;
            }
        }
        return true;
    }
}
