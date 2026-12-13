package io.cloudevents.jackson3;

import io.cloudevents.CloudEvent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.io.StringReader;

import static io.cloudevents.jackson3.JsonFormat.getCloudEventJacksonModule;
import static org.assertj.core.api.Assertions.assertThat;

class CloudEventDeserializerTest {
    private static final String NON_BINARY_PAYLOAD = """
        {
            "specversion" : "1.0",
            "type" : "com.example.someevent",
            "source" : "/mycontext",
            "subject": null,
            "id" : "D234-1234-1234",
            "time" : "2018-04-05T17:31:00Z",
            "comexampleextension1" : "value",
            "comexampleothervalue" : 5,
            "data" : "I'm just a string"
        }""";

    private static final String BINARY_PAYLOAD = """
        {
            "specversion" : "1.0",
            "type" : "com.example.someevent",
            "source" : "/mycontext",
            "id" : "D234-1234-1234",
            "data_base64" : "eyAieHl6IjogMTIzIH0="
        }""";

    private static final String NULL_EXTENSION_PAYLOAD = """
        {
            "specversion" : "1.0",
            "type" : "com.example.someevent",
            "source" : "/mycontext",
            "id" : "D234-1234-1234",
            "comexampleextension1" : "value",
            "nullvalue" : null
        }""";

    @Test
    void impliedDataContentTypeNonBinaryData() {
        ObjectMapper mapper = getObjectMapper(false);
        StringReader reader = new StringReader(NON_BINARY_PAYLOAD);
        CloudEvent ce = mapper.readValue(reader, CloudEvent.class);
        assertThat(ce.getDataContentType()).isEqualTo("application/json");

        mapper = getObjectMapper(true);
        reader = new StringReader(NON_BINARY_PAYLOAD);
        ce = mapper.readValue(reader, CloudEvent.class);
        assertThat(ce.getDataContentType()).isNull();
    }

    @Test
    void impliedDataContentTypeBinaryData() {
        final ObjectMapper mapper = getObjectMapper(false);
        StringReader reader = new StringReader(BINARY_PAYLOAD);
        CloudEvent ce = mapper.readValue(reader, CloudEvent.class);
        assertThat(ce.getDataContentType()).isNull();
    }

    @Test
    void nullExtensionValueIsIgnored() {
        final ObjectMapper mapper = getObjectMapper(false);
        CloudEvent ce = mapper.readValue(new StringReader(NULL_EXTENSION_PAYLOAD), CloudEvent.class);
        assertThat(ce.getExtensionNames()).containsExactly("comexampleextension1");
        assertThat(ce.getExtension("nullvalue")).isNull();
        assertThat(ce.getExtension("comexampleextension1")).isEqualTo("value");
    }

    private static ObjectMapper getObjectMapper(boolean disableDataContentTypeDefaulting) {
        final SimpleModule module = getCloudEventJacksonModule(
            JsonFormatOptions
                .builder()
                .disableDataContentTypeDefaulting(disableDataContentTypeDefaulting)
                .build()
        );
        return JsonMapper.builder()
            .addModule(module)
            .build();
    }
}
