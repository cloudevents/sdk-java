package io.cloudevents.jackson3;

import io.cloudevents.CloudEvent;
import io.cloudevents.core.format.EventDeserializationException;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import static io.cloudevents.jackson3.JsonFormat.getCloudEventJacksonModule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void readsAdjacentEventsWithVersionAndContentTypeLast() {
        String json = """
            [
              {"data":"café","source":"/s","id":"a","type":"text","datacontenttype":"text/plain","specversion":"1.0"},
              {"data":"AAE=","source":"/s","id":"b","type":"bytes","datacontentencoding":"base64","specversion":"0.3"}
            ]
            """;
        CloudEvent[] events = getObjectMapper(false).readValue(json, CloudEvent[].class);
        assertThat(events).hasSize(2);
        assertThat(events[0].getData().toBytes()).isEqualTo("café".getBytes(StandardCharsets.UTF_8));
        assertThat(events[1].getData().toBytes()).containsExactly(0, 1);
    }

    @Test
    void preservesNestedDataAndExtensionValues() {
        String json = """
            {"data":{"items":[1,true,null]},"nested":{"x":1},"list":[2,3],"empty":null,
             "id":"a","type":"test","source":"/s","specversion":"1.0"}
            """;
        CloudEvent event = getObjectMapper(false).readValue(json, CloudEvent.class);
        assertThat(event.getData()).isInstanceOf(JsonCloudEventData.class);
        assertThat(new String(event.getData().toBytes(), StandardCharsets.UTF_8)).isEqualTo("{\"items\":[1,true,null]}");
        assertThat(event.getExtension("nested")).isEqualTo("{\"x\":1}");
        assertThat(event.getExtension("list")).isEqualTo("[2,3]");
        assertThat(event.getExtensionNames()).containsExactlyInAnyOrder("nested", "list");
    }

    @Test
    void distinguishesExplicitNullDataFromMissingData() {
        String json = """
            [{"id":"a","type":"test","source":"/s","specversion":"1.0","data":null},
             {"id":"b","type":"test","source":"/s","specversion":"1.0"}]
            """;
        CloudEvent[] events = getObjectMapper(false).readValue(json, CloudEvent[].class);
        assertThat(events[0].getDataContentType()).isEqualTo("application/json");
        assertThat(((JsonCloudEventData) events[0].getData()).getNode().isNull()).isTrue();
        assertThat(events[1].getDataContentType()).isNull();
        assertThat(events[1].getData()).isNull();
    }

    @Test
    void honorsReadersThatSkipNullProperties() {
        String json = """
            {"id":"a","type":"test","source":"/s","specversion":"1.0","data":null}
            """;
        CloudEvent event = getObjectMapper(false).readerFor(CloudEvent.class)
            .without(JsonNodeFeature.READ_NULL_PROPERTIES).readValue(json);
        assertThat(event.getData()).isNull();
        assertThat(event.getDataContentType()).isNull();
    }

    @Test
    void honorsDuplicateKeyHandling() {
        String json = """
            {"id":42,"specversion":"1.0","type":"test","source":"/s","x":false,"id":"last","x":3}
            """;
        ObjectMapper mapper = getObjectMapper(false);
        CloudEvent event = mapper.readValue(json, CloudEvent.class);
        assertThat(event.getId()).isEqualTo("last");
        assertThat(event.getExtension("x")).isEqualTo(3);
        assertThatThrownBy(() -> mapper.readerFor(CloudEvent.class)
            .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).readValue(json))
            .isInstanceOf(JacksonException.class);
    }

    @Test
    void usesReaderNumberSettingsForNestedData() {
        String json = """
            {"data":{"price":0.1234567890123456789},"id":"a","type":"test","source":"/s","specversion":"1.0"}
            """;
        CloudEvent event = getObjectMapper(false).readerFor(CloudEvent.class)
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).readValue(json);
        JsonCloudEventData data = (JsonCloudEventData) event.getData();
        assertThat(data.getNode().get("price").decimalValue()).isEqualByComparingTo("0.1234567890123456789");
    }

    @Test
    void preservesTheMappingErrorAndArrayIndex() {
        String json = """
            [{"specversion":"1.0","id":"a","type":"test","source":"/s"},
             {"specversion":"1.0","type":"test","source":"/s"}]
            """;

        assertThatThrownBy(() -> getObjectMapper(false).readValue(json, CloudEvent[].class))
            .isInstanceOfSatisfying(MismatchedInputException.class, error -> {
                assertThat(error.getOriginalMessage()).isEqualTo("Missing mandatory id attribute");
                assertThat(error.getPath()).singleElement().satisfies(ref -> assertThat(ref.getIndex()).isEqualTo(1));
            });
    }

    @Test
    void dataBase64IsNotADataFieldInV03() {
        byte[] payload = """
            {"specversion":"0.3","id":"a","source":"/s","type":"test","data_base64":"AAE="}
            """.getBytes(StandardCharsets.UTF_8);
        JsonFormat format = new JsonFormat();

        assertThatThrownBy(() -> format.deserialize(payload))
            .isInstanceOf(EventDeserializationException.class).hasMessageContaining("data_base64");
        CloudEvent event = format.withForceIgnoreInvalidExtensionNameDeserialization().deserialize(payload);
        assertThat(event.getData()).isNull();
        assertThat(event.getExtensionNames()).isEmpty();
    }

    @Test
    void ignoringInvalidExtensionsKeepsV03Data() {
        byte[] payload = """
            {"data":"text","data_base64":"AAE=","datacontenttype":"text/plain",
             "source":"/s","id":"a","type":"test","specversion":"0.3"}
            """.getBytes(StandardCharsets.UTF_8);
        JsonFormat format = new JsonFormat();

        assertThatThrownBy(() -> format.deserialize(payload))
            .isInstanceOf(EventDeserializationException.class).hasMessageContaining("data_base64");
        CloudEvent event = format.withForceIgnoreInvalidExtensionNameDeserialization().deserialize(payload);
        assertThat(event.getData().toBytes()).isEqualTo("text".getBytes(StandardCharsets.UTF_8));
        assertThat(event.getExtensionNames()).isEmpty();
    }

    @Test
    void validatesV03DataEvenWhenIgnoringInvalidExtensions() {
        byte[] payload = """
            {"data":123,"data_base64":"AAE=","datacontenttype":"text/plain",
             "source":"/s","id":"a","type":"test","specversion":"0.3"}
            """.getBytes(StandardCharsets.UTF_8);
        JsonFormat format = new JsonFormat().withForceIgnoreInvalidExtensionNameDeserialization();

        assertThatThrownBy(() -> format.deserialize(payload))
            .isInstanceOf(EventDeserializationException.class).hasMessageContaining("Wrong type NUMBER for attribute data");
    }

    @Test
    void honorsIntegerCoercionForScalarData() {
        String json = """
            {"data":42,"id":"a","type":"test","source":"/s","specversion":"1.0"}
            """;
        CloudEvent event = getObjectMapper(false).readerFor(CloudEvent.class)
            .with(DeserializationFeature.USE_LONG_FOR_INTS).readValue(json);
        JsonCloudEventData data = (JsonCloudEventData) event.getData();
        assertThat(data.getNode().numberValue()).isEqualTo(42L);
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
