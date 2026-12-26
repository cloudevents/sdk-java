/*
 * Copyright 2019-2019 the original author or authors.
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
package io.cloudevents.spring.mvc;

import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import io.cloudevents.jackson.JsonFormat;
import io.cloudevents.spring.http.CloudEventHttpUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * @author Dave Syer
 *
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class MvcRestControllerTests {

    private static final String BODY = "{\"value\":\"Dave\"}";

    private RestTestClient testClient;

    @LocalServerPort
    private int port;

    @BeforeEach
    void setUp() {
        testClient = RestTestClient
            .bindToServer()
            .baseUrl(String.format("http://localhost:%d/", port))
            .build();
    }

    @Test
    void echoWithCorrectHeaders() {
        testClient.post()
            .header("ce-id", "12345")
            .header("ce-specversion", "1.0")
            .header("ce-type", "io.spring.event")
            .header("ce-source", "https://spring.io/events")
            .contentType(MediaType.APPLICATION_JSON)
            .body(BODY)
            .exchange()
            .expectStatus().isOk()
            .expectHeader().exists("ce-id")
            .expectHeader().value("ce-id", value -> assertThat(value).isNotEqualTo("12345"))
            .expectHeader().valueEquals("ce-type", "io.spring.event.Foo")
            .expectHeader().valueEquals("ce-source", "https://spring.io/foos")
            .expectBody(String.class).isEqualTo(BODY);
    }

    @Test
    void structuredRequestResponseEvents() {
        testClient.post()
            .uri("event")
            .contentType(new MediaType("application", "cloudevents+json"))
            .body("""
                    {
                        "id": "12345",
                        "specversion": "1.0",
                        "type": "io.spring.event",
                        "source": "https://spring.io/events",
                        "data": %s
                    }
                    """.formatted(BODY))
            .exchange()
            .expectStatus().isOk()
            .expectHeader().exists("ce-id")
            .expectHeader().value("ce-id", value -> assertThat(value).isNotEqualTo("12345"))
            .expectHeader().valueEquals("ce-type", "io.spring.event.Foo")
            .expectHeader().valueEquals("ce-source", "https://spring.io/foos")
            .expectBody(String.class).isEqualTo(BODY);
    }

    @Test
    void requestResponseEvents() {
        testClient.post()
            .uri("event")
            .header("ce-id", "12345")
            .header("ce-specversion", "1.0")
            .header("ce-type", "io.spring.event")
            .header("ce-source", "https://spring.io/events")
            .contentType(MediaType.APPLICATION_JSON)
            .body(BODY)
            .exchange()
            .expectStatus().isOk()
            .expectHeader().exists("ce-id")
            .expectHeader().value("ce-id", value -> assertThat(value).isNotEqualTo("12345"))
            .expectHeader().valueEquals("ce-type", "io.spring.event.Foo")
            .expectHeader().valueEquals("ce-source", "https://spring.io/foos")
            .expectBody(String.class).isEqualTo(BODY);
    }

    @Test
    void readsBatchInOrder() {
        testClient.post().uri("batch")
            .contentType(MediaType.parseMediaType("application/cloudevents-batch+json; charset=UTF-8"))
            .body("""
                [{"specversion":"1.0","id":"b","type":"test","source":"/test","data":42},
                 {"specversion":"1.0","id":"a","type":"test","source":"/test"}]
                """)
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo("b,a");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", """
        [{"specversion":"1.0","type":"test","source":"/test","id":"1","data":42}]
        """})
    void echoesBatch(String batch) {
        MediaType mediaType = MediaType.parseMediaType(JsonFormat.BATCH_CONTENT_TYPE);
        JsonFormat format = new JsonFormat();
        List<CloudEvent> expected = format.deserializeBatch(batch.getBytes(StandardCharsets.UTF_8));
        testClient.post().uri("batch/echo").contentType(mediaType).accept(mediaType).body(batch)
            .exchange()
            .expectStatus().isOk()
            .expectHeader().contentTypeCompatibleWith(mediaType)
            .expectHeader().doesNotExist("ce-id")
            .expectBody(byte[].class).value(bytes ->
                assertThat(format.deserializeBatch(bytes)).containsExactlyElementsOf(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"batch", "batch/collection", "batch/array-list"})
    void readsBatchIntoCollectionTypes(String uri) {
        testClient.post().uri(uri)
            .contentType(MediaType.parseMediaType("application/cloudevents-batch+json; charset=UTF-8"))
            .body("""
                [{"specversion":"1.0","id":"b","type":"test","source":"/test","data":42},
                 {"specversion":"1.0","id":"a","type":"test","source":"/test"}]
                """)
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo("b,a");
    }

    @ParameterizedTest
    @ValueSource(strings = {"batch/echo", "batch/echo/collection", "batch/echo/array-list", "batch/echo/subclass"})
    void echoesBatchFromCollectionTypes(String uri) {
        String batch = """
            [{"specversion":"1.0","id":"b","type":"test","source":"/test","data":42},
             {"specversion":"1.0","id":"a","type":"test","source":"/test"}]
            """;
        MediaType mediaType = MediaType.parseMediaType(JsonFormat.BATCH_CONTENT_TYPE);
        JsonFormat format = new JsonFormat();
        List<CloudEvent> expected = format.deserializeBatch(batch.getBytes(StandardCharsets.UTF_8));
        testClient.post().uri(uri).contentType(mediaType).accept(mediaType).body(batch)
            .exchange()
            .expectStatus().isOk()
            .expectHeader().contentTypeCompatibleWith(mediaType)
            .expectHeader().doesNotExist("ce-id")
            .expectBody(byte[].class).value(bytes ->
                assertThat(format.deserializeBatch(bytes)).containsExactlyElementsOf(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "[null]", "[{}]", "[] []", """
        [{"specversion":"1.0","type":"test","source":"/test","id":"1"},
         {"specversion":"0.3","type":"test","source":"/test","id":"2"}]
        """})
    void rejectsInvalidBatch(String batch) {
        testClient.post().uri("batch").contentType(MediaType.parseMediaType(JsonFormat.BATCH_CONTENT_TYPE))
            .body(batch).exchange().expectStatus().isBadRequest();
    }

    @SpringBootApplication
    @RestController
    static class TestApplication {

        @PostMapping("/")
        public ResponseEntity<Foo> echo(@RequestBody Foo foo, @RequestHeader HttpHeaders headers) {
            CloudEvent attributes = CloudEventHttpUtils.fromHttp(headers) //
                .withId(UUID.randomUUID().toString()) //
                .withSource(URI.create("https://spring.io/foos")) //
                .withType("io.spring.event.Foo") //
                .build();
            HttpHeaders outgoing = CloudEventHttpUtils.toHttp(attributes);
            return ResponseEntity.ok().headers(outgoing).body(foo);
        }

        @PostMapping("/event")
        public CloudEvent ce(@RequestBody CloudEvent event) {
            return CloudEventBuilder.from(event) //
                .withId(UUID.randomUUID().toString()) //
                .withSource(URI.create("https://spring.io/foos")) //
                .withType("io.spring.event.Foo") //
                .withData(event.getData().toBytes()) //
                .build();
        }

        @PostMapping("/batch")
        public String batch(@RequestBody List<CloudEvent> events) {
            return String.join(",", events.stream().map(CloudEvent::getId).toList());
        }

        @PostMapping("/batch/collection")
        public String batchCollection(@RequestBody Collection<CloudEvent> events) {
            return ids(events);
        }

        @PostMapping("/batch/array-list")
        public String batchArrayList(@RequestBody ArrayList<CloudEvent> events) {
            return ids(events);
        }

        @PostMapping("/batch/echo")
        public List<CloudEvent> echoBatch(@RequestBody List<CloudEvent> events) {
            return events;
        }

        @PostMapping("/batch/echo/collection")
        public Collection<CloudEvent> echoBatchCollection(@RequestBody List<CloudEvent> events) {
            return new LinkedHashSet<>(events);
        }

        @PostMapping("/batch/echo/array-list")
        public ArrayList<CloudEvent> echoBatchArrayList(@RequestBody ArrayList<CloudEvent> events) {
            return events;
        }

        @PostMapping("/batch/echo/subclass")
        public EventBatch echoBatchSubclass(@RequestBody List<CloudEvent> events) {
            return new EventBatch(events);
        }

        static class EventBatch extends ArrayList<CloudEvent> {
            EventBatch(List<CloudEvent> events) {
                super(events);
            }
        }

        private static String ids(Collection<CloudEvent> events) {
            return String.join(",", events.stream().map(CloudEvent::getId).toList());
        }

        @Configuration
        public static class CloudEventHandlerConfiguration implements WebMvcConfigurer {

            @Override
            public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
                builder.addCustomConverter(new CloudEventHttpMessageConverter());
                builder.addCustomConverter(new CloudEventBatchHttpMessageConverter(new JsonFormat()));
            }
        }
    }
}

record Foo(
    String value
) {}
