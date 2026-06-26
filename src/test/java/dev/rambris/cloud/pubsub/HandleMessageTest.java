/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub;

import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import dev.rambris.cloud.pubsub.invoke.Invokable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.StreamReadException;

import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HandleMessageTest {

    BasicAcknowledgeablePubsubMessage msg;
    PubsubMessage pubsubMessage;
    Invokable invoker;

    @BeforeEach
    void setUp() {
        pubsubMessage = PubsubMessage.newBuilder()
                .setMessageId("msg-1")
                .setData(ByteString.copyFromUtf8("{}"))
                .build();

        msg = mock(BasicAcknowledgeablePubsubMessage.class);
        when(msg.getPubsubMessage()).thenReturn(pubsubMessage);
        when(msg.ack()).thenReturn(CompletableFuture.completedFuture(null));

        invoker = mock(Invokable.class);
    }

    @Test
    void successAcksMessage() throws Exception {
        PubSubListenerRegistry.handleMessage("sub", invoker, msg);

        verify(invoker).invoke(pubsubMessage);
        verify(msg).ack();
        verify(msg, never()).nack();
    }

    @Test
    void listenerExceptionNacksMessage() throws Exception {
        var cause = new RuntimeException("business error");
        doThrow(new InvocationTargetException(cause)).when(invoker).invoke(any());

        PubSubListenerRegistry.handleMessage("sub", invoker, msg);

        verify(msg).nack();
        verify(msg, never()).ack();
    }

    @Test
    void jacksonExceptionAcksMessage() throws Exception {
        JacksonException jsonEx = mock(StreamReadException.class);
        doThrow(jsonEx).when(invoker).invoke(any());

        PubSubListenerRegistry.handleMessage("sub", invoker, msg);

        verify(msg).ack();
        verify(msg, never()).nack();
    }

    @Test
    void unexpectedExceptionAcksMessage() throws Exception {
        doThrow(new IllegalStateException("framework bug")).when(invoker).invoke(any());

        PubSubListenerRegistry.handleMessage("sub", invoker, msg);

        verify(msg).ack();
        verify(msg, never()).nack();
    }

    @Test
    void ackExecutionFailureContinuesWithoutThrowing() throws Exception {
        var failedFuture = new CompletableFuture<Void>();
        failedFuture.completeExceptionally(new ExecutionException("pubsub down", new RuntimeException()));
        when(msg.ack()).thenReturn(failedFuture);

        // must not throw — failed ack is logged and swallowed so Pub/Sub redelivers
        PubSubListenerRegistry.handleMessage("sub", invoker, msg);

        verify(msg).ack();
    }

    @Test
    void ackInterruptedContinuesAndSetsInterruptFlag() throws Exception {
        var future = mock(CompletableFuture.class);
        when(future.get()).thenThrow(new InterruptedException());
        when(msg.ack()).thenReturn(future);

        PubSubListenerRegistry.handleMessage("sub", invoker, msg);

        // interrupt flag must be restored
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        Thread.interrupted(); // clear for subsequent tests
    }
}
