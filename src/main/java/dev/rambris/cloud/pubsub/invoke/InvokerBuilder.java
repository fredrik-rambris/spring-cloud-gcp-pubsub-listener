/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub.invoke;

import com.google.cloud.spring.pubsub.support.converter.PubSubMessageConverter;
import com.google.pubsub.v1.PubsubMessage;
import dev.rambris.cloud.pubsub.annotation.Header;
import dev.rambris.cloud.pubsub.annotation.MessageId;
import dev.rambris.cloud.pubsub.annotation.Payload;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public class InvokerBuilder {
    private final PubSubMessageConverter converter;

    public InvokerBuilder(PubSubMessageConverter converter) {
        this.converter = converter;
    }

    ArgumentResolver buildResolver(Parameter param) {
        // @Payload
        if (param.isAnnotationPresent(Payload.class)) {
            if (converter == null) {
                throw new IllegalArgumentException("No PubSubMessageConverter configured, cannot accept handlers with @Payload");
            }
            Class<?> type = param.getType();
            return msg -> converter.fromPubSubMessage(msg, type);
        }

        // @Header("order_id")
        if (param.isAnnotationPresent(Header.class)) {
            var headerName = param.getAnnotation(Header.class).value();
            var required = param.getAnnotation(Header.class).required();
            var type = param.getType();
            if (type == Optional.class) {
                if (!(param.getParameterizedType() instanceof ParameterizedType pt)
                        || pt.getActualTypeArguments()[0] != String.class) {
                    throw new IllegalArgumentException(
                            "@Header parameter '%s' must be Optional<String>".formatted(param.getName()));
                }
                return msg -> Optional.ofNullable(msg.getAttributesMap().get(headerName));
            } else if (type == String.class) {
                return msg -> {
                    String val = msg.getAttributesMap().get(headerName);
                    if (val == null && required) {
                        throw new IllegalArgumentException("Missing required header: " + headerName);
                    }
                    return val;
                };
            } else {
                throw new IllegalArgumentException(
                        "@Header parameter '%s' must be String or Optional<String>".formatted(param.getName()));
            }
        }

        // @MessageId
        if (param.isAnnotationPresent(MessageId.class)) {
            if(param.getType().isAssignableFrom(String.class)) {
                return PubsubMessage::getMessageId;
            } else {
                throw new IllegalArgumentException("MessageId must be a String");
            }
        }

        // PubSubMessage direkt — ingen annotation krävs
        if (PubsubMessage.class.isAssignableFrom(param.getType())) {
            return msg -> msg;
        }

        throw new IllegalArgumentException(
                "Cannot resolve parameter '%s' in method %s — saknar @Payload eller @Header"
                        .formatted(param.getName(), param.getDeclaringExecutable().getName()));
    }

    public Invokable build(Object bean, Method method) {
        List<ArgumentResolver> resolvers = Arrays.stream(method.getParameters())
                .map(this::buildResolver)  // kastar vid okänd parameter
                .toList();

        method.setAccessible(true);
        return new CompiledMethod(bean, method, resolvers);
    }
}
