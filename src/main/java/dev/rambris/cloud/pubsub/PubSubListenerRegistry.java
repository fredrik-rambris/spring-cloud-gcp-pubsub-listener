/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub;

import com.google.cloud.pubsub.v1.Subscriber;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.cloud.spring.pubsub.support.converter.PubSubMessageConverter;
import dev.rambris.cloud.pubsub.annotation.PubSubListener;
import dev.rambris.cloud.pubsub.invoke.Invokable;
import dev.rambris.cloud.pubsub.invoke.InvokerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.annotation.AnnotationUtils;
import tools.jackson.core.JacksonException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

class PubSubListenerRegistry implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(PubSubListenerRegistry.class);

    private volatile boolean running = false;

    private final String basePackage;
    private final ApplicationContext ctx;
    private final List<PubsubListenerContext> contexts = new ArrayList<>();

    public PubSubListenerRegistry(String basePackage, ApplicationContext ctx) {
        this.basePackage = basePackage;
        this.ctx = ctx;
    }

    @Override
    public void start() {
        PubSubTemplate pubsub = ctx.getBean(PubSubTemplate.class);
        PubSubMessageConverter converter = ctx.getBeanProvider(PubSubMessageConverter.class).getIfAvailable();
        if (converter == null) {
            log.warn("No PubSubMessageConverter bean found in application context. Cannot convert payload");
        }

        var invokerBuilder = new InvokerBuilder(converter);

        scan()
                .stream()
                .map(listenerContext -> {
                    var invoker = invokerBuilder.build(listenerContext.bean(), listenerContext.method());
                    var subscription = listenerContext.annotation().subscription();
                    var subscriber = pubsub.subscribe(subscription, msg -> handleMessage(subscription, invoker, msg));

                    return listenerContext.withSubscriber(subscriber);
                })
                .forEach(this.contexts::add);

        running = true;
    }

    @Override
    public void stop() {
        contexts.stream()
                .map(c -> c.subscriber.stopAsync())
                .toList()
                .forEach(s -> {
                    try {
                        s.awaitTerminated(30, TimeUnit.SECONDS);
                    } catch (IllegalStateException|TimeoutException e) {
                        log.atWarn()
                                .addKeyValue("state", s.state())
                                .log("Subscriber did not terminate cleanly: {}", e.getMessage(), e);
                    }
                });

        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    // Anropas vid scanning — kan testas utan Pub/Sub
    List<PubsubListenerContext> scan() {
        return Arrays.stream(ctx.getBeanDefinitionNames())
                .map(ctx::getBean)
                .filter(bean -> AopUtils.getTargetClass(bean).getPackageName().startsWith(basePackage))
                .flatMap(bean -> {
                    Class<?> targetClass = AopUtils.getTargetClass(bean);
                    return Arrays.stream(targetClass.getDeclaredMethods())
                            .filter(method -> AnnotationUtils.findAnnotation(method, PubSubListener.class) != null)
                            .map(method -> new PubsubListenerContext(
                                    bean,
                                    method,
                                    AnnotationUtils.findAnnotation(method, PubSubListener.class)
                            ));
                })
                .toList();
    }

    static void handleMessage(String subscription, Invokable invoker, BasicAcknowledgeablePubsubMessage msg) {
        try (
                var m1 = MDC.putCloseable("pubsub.messageId", msg.getPubsubMessage().getMessageId());
                var m2 = MDC.putCloseable("pubsub.subscription", subscription)
        ) {
            try {
                invoker.invoke(msg.getPubsubMessage());
                synchronousAck(msg);
            } catch (InvocationTargetException ie) {
                var e = ie.getCause();
                log.atWarn()
                        .addKeyValue("error", e.getMessage())
                        .addKeyValue("exception", e.getClass())
                        .log("Error during handling of message. {}", e.getMessage(), e);
                msg.nack();
            } catch (JacksonException e) {
                log.atWarn()
                        .addKeyValue("error", e.getMessage())
                        .addKeyValue("exception", e.getClass())
                        .addKeyValue("message", msg.getPubsubMessage().getData().toStringUtf8())
                        .log("Could not parse message. {}", e.getMessage(), e);
                msg.ack();
            } catch (Exception e) {
                log.atError()
                        .addKeyValue("error", e.getMessage())
                        .addKeyValue("exception", e.getClass())
                        .log(e.getMessage(), e);
                msg.ack();
            }
        }
    }

    private static void synchronousAck(BasicAcknowledgeablePubsubMessage msg) {
        try {
            msg.ack().get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.atWarn().log("Interrupted while waiting for ack");
        } catch (ExecutionException ee) {
            var e = ee.getCause();
            log.atWarn()
                    .addKeyValue("error", e.getMessage())
                    .addKeyValue("exception", e.getClass())
                    .log("Ack failed, Pub/Sub will redeliver message", e);
        }
    }


    record PubsubListenerContext(Object bean, Method method, PubSubListener annotation, Subscriber subscriber) {
        PubsubListenerContext(Object bean, Method method, PubSubListener annotation) {
            this(bean, method, annotation, null);
        }

        PubsubListenerContext withSubscriber(Subscriber subscriber) {
            return new PubsubListenerContext(bean, method, annotation, subscriber);
        }
    }
}