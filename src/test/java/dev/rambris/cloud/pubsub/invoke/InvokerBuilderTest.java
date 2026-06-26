/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub.invoke;

import com.google.cloud.spring.pubsub.support.converter.PubSubMessageConverter;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import dev.rambris.cloud.pubsub.annotation.Header;
import dev.rambris.cloud.pubsub.annotation.MessageId;
import dev.rambris.cloud.pubsub.annotation.Payload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvokerBuilderTest {

    record Order(String id, int amount) {}

    // Fixture — all args captured into `captured` so tests can assert on them
    static List<Object[]> captured = new ArrayList<>();

    @SuppressWarnings("unused")
    static void withPayload(@Payload Order order) {
        captured.add(new Object[]{order});
    }

    @SuppressWarnings("unused")
    static void withHeader(@Header("order-id") String orderId) {
        captured.add(new Object[]{orderId});
    }

    @SuppressWarnings("unused")
    static void withOptionalHeader(@Header(value = "maybe", required = false) String maybe) {
        captured.add(new Object[]{maybe});
    }

    @SuppressWarnings("unused")
    static void withOptionalHeaderType(@Header("order-id") Optional<String> orderId) {
        captured.add(new Object[]{orderId});
    }

    @SuppressWarnings("unused")
    static void withHeaderWrongType(@Header("order-id") int orderId) {}

    @SuppressWarnings({"unused", "rawtypes"})
    static void withRawOptionalHeader(@Header("order-id") Optional orderId) {}

    @SuppressWarnings("unused")
    static void withMessageId(@MessageId("unused") String id) {
        captured.add(new Object[]{id});
    }

    @SuppressWarnings("unused")
    static void withRawMessage(PubsubMessage msg) {
        captured.add(new Object[]{msg});
    }

    @SuppressWarnings("unused")
    static void withAll(@Payload Order order,
                        @Header("order-id") String orderId,
                        @MessageId("unused") String msgId,
                        PubsubMessage raw) {
        captured.add(new Object[]{order, orderId, msgId, raw});
    }

    @SuppressWarnings("unused")
    static void withMessageIdWrongType(@MessageId("unused") int id) {}

    @SuppressWarnings("unused")
    static void unannotatedUnknownType(int x) {}

    // -----------------------------------------------------------------------

    PubSubMessageConverter converter;
    InvokerBuilder builder;

    PubsubMessage message;
    Order expectedOrder;

    @BeforeEach
    void setUp() {
        captured.clear();

        converter = mock(PubSubMessageConverter.class);
        builder = new InvokerBuilder(converter);

        expectedOrder = new Order("abc", 42);
        when(converter.fromPubSubMessage(any(), eq(Order.class))).thenReturn(expectedOrder);

        message = PubsubMessage.newBuilder()
                .setMessageId("msg-1")
                .setData(ByteString.copyFromUtf8("{\"id\":\"abc\",\"amount\":42}"))
                .putAttributes("order-id", "abc")
                .build();
    }

    private Invokable invokable(String methodName) throws NoSuchMethodException {
        for (Method m : InvokerBuilderTest.class.getDeclaredMethods()) {
            if (m.getName().equals(methodName)) {
                return builder.build(null, m);  // static methods — bean is null
            }
        }
        throw new NoSuchMethodException(methodName);
    }

    @Test
    void payloadIsDeserialized() throws Exception {
        invokable("withPayload").invoke(message);
        assertThat(captured).hasSize(1);
        assertThat(captured.getFirst()[0]).isEqualTo(expectedOrder);
    }

    @Test
    void requiredHeaderIsExtracted() throws Exception {
        invokable("withHeader").invoke(message);
        assertThat(captured.getFirst()[0]).isEqualTo("abc");
    }

    @Test
    void optionalHeaderReturnsNullWhenAbsent() throws Exception {
        invokable("withOptionalHeader").invoke(message);
        assertThat(captured.getFirst()[0]).isNull();
    }

    @Test
    void optionalHeaderTypeReturnsPresentWhenExists() throws Exception {
        invokable("withOptionalHeaderType").invoke(message);
        assertThat(captured.getFirst()[0]).isEqualTo(Optional.of("abc"));
    }

    @Test
    void optionalHeaderTypeReturnsEmptyWhenAbsent() throws Exception {
        PubsubMessage noHeaders = PubsubMessage.newBuilder().setMessageId("x").build();
        invokable("withOptionalHeaderType").invoke(noHeaders);
        assertThat(captured.getFirst()[0]).isEqualTo(Optional.empty());
    }

    @Test
    void headerWrongTypeThrowsAtBuildTime() throws NoSuchMethodException {
        Method m = InvokerBuilderTest.class.getDeclaredMethod("withHeaderWrongType", int.class);
        assertThatThrownBy(() -> builder.build(null, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be String or Optional<String>");
    }

    @Test
    @SuppressWarnings("rawtypes")
    void rawOptionalHeaderThrowsAtBuildTime() throws NoSuchMethodException {
        Method m = InvokerBuilderTest.class.getDeclaredMethod("withRawOptionalHeader", Optional.class);
        assertThatThrownBy(() -> builder.build(null, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be Optional<String>");
    }

    @Test
    void requiredHeaderThrowsWhenAbsent() throws Exception {
        PubsubMessage noHeaders = PubsubMessage.newBuilder().setMessageId("x").build();
        Invokable inv = invokable("withHeader");
        assertThatThrownBy(() -> inv.invoke(noHeaders))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("order-id");
    }

    @Test
    void messageIdIsExtracted() throws Exception {
        invokable("withMessageId").invoke(message);
        assertThat(captured.getFirst()[0]).isEqualTo("msg-1");
    }

    @Test
    void rawMessageIsPassedThrough() throws Exception {
        invokable("withRawMessage").invoke(message);
        assertThat(captured.getFirst()[0]).isSameAs(message);
    }

    @Test
    void allParameterTypesResolvedTogether() throws Exception {
        invokable("withAll").invoke(message);
        Object[] args = captured.getFirst();
        assertThat(args[0]).isEqualTo(expectedOrder);
        assertThat(args[1]).isEqualTo("abc");
        assertThat(args[2]).isEqualTo("msg-1");
        assertThat(args[3]).isSameAs(message);
    }

    @Test
    void messageIdOnWrongTypeThrowsAtBuildTime() throws NoSuchMethodException {
        Method m = InvokerBuilderTest.class.getDeclaredMethod("withMessageIdWrongType", int.class);
        assertThatThrownBy(() -> builder.build(null, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("MessageId must be a String");
    }

    @Test
    void unannotatedUnknownTypeThrowsAtBuildTime() throws NoSuchMethodException {
        Method m = InvokerBuilderTest.class.getDeclaredMethod("unannotatedUnknownType", int.class);
        assertThatThrownBy(() -> builder.build(null, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot resolve parameter");
    }

    @Test
    void payloadWithoutConverterThrowsAtBuildTime() throws NoSuchMethodException {
        InvokerBuilder noConverter = new InvokerBuilder(null);
        Method m = InvokerBuilderTest.class.getDeclaredMethod("withPayload", Order.class);
        assertThatThrownBy(() -> noConverter.build(null, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No PubSubMessageConverter");
    }
}
