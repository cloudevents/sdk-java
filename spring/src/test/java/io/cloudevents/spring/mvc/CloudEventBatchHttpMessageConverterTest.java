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
import io.cloudevents.core.test.Data;
import io.cloudevents.jackson.JsonFormat;
import org.junit.jupiter.api.Test;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.converter.GenericHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.http.MockHttpOutputMessage;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CloudEventBatchHttpMessageConverterTest {

    private final CloudEventBatchHttpMessageConverter converter = new CloudEventBatchHttpMessageConverter(new JsonFormat());
    private final MediaType batch = MediaType.parseMediaType(JsonFormat.BATCH_CONTENT_TYPE);
    private final ResolvableType events = ResolvableType.forClassWithGenerics(List.class, CloudEvent.class);

    @Test
    void handlesOnlyTypedEventListsWithTheBatchMediaType() {
        assertThat(converter.canRead(events, batch)).isTrue();
        assertThat(converter.canWrite(events, List.class, batch)).isTrue();
        assertThat(converter.canRead(events, MediaType.APPLICATION_JSON)).isFalse();
        assertThat(converter.canWrite(events, List.class, MediaType.APPLICATION_JSON)).isFalse();
        assertThat(converter.canRead(events, MediaType.parseMediaType(JsonFormat.CONTENT_TYPE))).isFalse();
        assertThat(converter.canRead(CloudEvent.class, batch)).isFalse();
        assertThat(converter.canRead(List.class, batch)).isFalse();
        assertThat(converter.canWrite(List.class, batch)).isFalse();
        ResolvableType iterable = ResolvableType.forClassWithGenerics(Iterable.class, CloudEvent.class);
        assertThat(converter.canWrite(iterable, Iterable.class, batch)).isFalse();
        ResolvableType strings = ResolvableType.forClassWithGenerics(List.class, String.class);
        assertThat(converter.canRead(strings, batch)).isFalse();
        assertThat(converter.canWrite(strings, List.class, batch)).isFalse();
    }

    @Test
    void roundTripsTypedBatchesThroughTheGenericConverterContract() throws IOException {
        GenericHttpMessageConverter<Collection<CloudEvent>> generic = converter;
        List<CloudEvent> body = List.of(Data.V1_MIN);
        Type type = events.getType();
        assertThat(generic.canWrite(type, body.getClass(), batch)).isTrue();
        assertThat(generic.canRead(type, null, batch)).isTrue();

        MockHttpOutputMessage output = new MockHttpOutputMessage();
        generic.write(body, type, batch, output);
        assertThat(output.getHeaders().getContentType()).isEqualTo(batch);
        assertThat(output.getBodyAsBytes()).isEqualTo(new JsonFormat().serializeBatch(body));
        MockHttpInputMessage input = new MockHttpInputMessage(output.getBodyAsBytes());
        assertThat(generic.read(type, null, input)).containsExactlyElementsOf(body);
    }

    @Test
    void ignoresErasedAndUnrelatedClientCollections() {
        GenericHttpMessageConverter<Collection<CloudEvent>> generic = converter;
        Type strings = ResolvableType.forClassWithGenerics(List.class, String.class).getType();
        assertThat(generic.canWrite(null, ArrayList.class, batch)).isFalse();
        assertThat(generic.canRead(List.class, null, batch)).isFalse();
        assertThat(generic.canWrite(strings, ArrayList.class, batch)).isFalse();
        assertThat(generic.canRead(strings, null, batch)).isFalse();
        assertThat(generic.canWrite(events.getType(), ArrayList.class, MediaType.APPLICATION_JSON)).isFalse();
    }

    @Test
    void resolvesTheElementTypeAgainstTheDeclaringContext() throws NoSuchFieldException {
        class Base<T> {
            List<T> body;
        }
        class EventRequest extends Base<CloudEvent> {}
        class StringRequest extends Base<String> {}

        Type type = Base.class.getDeclaredField("body").getGenericType();
        assertThat(converter.canRead(type, EventRequest.class, batch)).isTrue();
        assertThat(converter.canRead(type, StringRequest.class, batch)).isFalse();
        assertThat(converter.canRead(type, null, batch)).isFalse();
    }

    @Test
    void advertisesTheBatchMediaTypeAfterMvcErasesTheElementType() {
        assertThat(converter.canWrite(events, ArrayList.class, null)).isTrue();
        assertThat(converter.getSupportedMediaTypes(ArrayList.class)).containsExactly(batch);
        assertThat(converter.getSupportedMediaTypes(String.class)).isEmpty();
        assertThat(converter.canWrite(ArrayList.class, batch)).isFalse();
    }

    @Test
    void acceptsCollectionSubtypesOfCloudEvent() {
        ResolvableType collection = ResolvableType.forClassWithGenerics(Collection.class, CloudEvent.class);
        ResolvableType arrayList = ResolvableType.forClassWithGenerics(ArrayList.class, CloudEvent.class);
        ResolvableType set = ResolvableType.forClassWithGenerics(Set.class, CloudEvent.class);
        assertThat(converter.canRead(collection, batch)).isTrue();
        assertThat(converter.canWrite(collection, Collection.class, batch)).isTrue();
        assertThat(converter.canRead(arrayList, batch)).isTrue();
        assertThat(converter.canWrite(arrayList, ArrayList.class, batch)).isTrue();
        assertThat(converter.canWrite(set, Set.class, batch)).isTrue();
        assertThat(converter.canRead(set, batch)).isFalse();
        assertThat(converter.canRead(ResolvableType.forClass(ArrayList.class), batch)).isFalse();
        assertThat(converter.canWrite(ResolvableType.forClass(Collection.class), Collection.class, batch)).isFalse();
        ResolvableType stringCollection = ResolvableType.forClassWithGenerics(Collection.class, String.class);
        assertThat(converter.canRead(stringCollection, batch)).isFalse();
        assertThat(converter.canWrite(stringCollection, Collection.class, batch)).isFalse();
    }

    @Test
    void writesCollectionsWithAnInheritedCloudEventElementType() {
        class EventBatch extends ArrayList<CloudEvent> {}

        ResolvableType type = ResolvableType.forClass(EventBatch.class);
        assertThat(converter.canWrite(type, EventBatch.class, batch)).isTrue();
        assertThat(converter.getSupportedMediaTypes(EventBatch.class)).containsExactly(batch);
        assertThat(converter.canRead(type, batch)).isFalse();
    }

    @Test
    void ignoresUnrelatedGenericArgumentsOnCollectionSubclasses() {
        class Labels<T> extends ArrayList<String> {}

        ResolvableType type = ResolvableType.forClassWithGenerics(Labels.class, CloudEvent.class);
        assertThat(converter.canWrite(type, Labels.class, batch)).isFalse();
        assertThat(converter.getSupportedMediaTypes(Labels.class)).isEmpty();
    }

    @Test
    void rejectsMixedVersionsBeforeWritingAnyEvents() {
        assertInvalidResponse(List.of(Data.V1_MIN, Data.V03_MIN));
    }

    @Test
    void rejectsNullEventsBeforeWritingAnyEvents() {
        assertInvalidResponse(Arrays.asList(Data.V1_MIN, null));
    }

    private void assertInvalidResponse(List<CloudEvent> invalid) {
        MockHttpOutputMessage output = new MockHttpOutputMessage();
        assertThatThrownBy(() -> converter.write(invalid, events, batch, output, null))
            .isInstanceOf(HttpMessageNotWritableException.class);
        assertThat(output.getBodyAsBytes()).isEmpty();
    }
}
