/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub.invoke;

import com.google.pubsub.v1.PubsubMessage;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

record CompiledMethod(Object bean, Method method, List<ArgumentResolver> resolvers) implements Invokable {

    public void invoke(PubsubMessage message) throws InvocationTargetException {
        Object[] args = new Object[resolvers.size()];
        for (int i = 0; i < resolvers.size(); i++) {
            args[i] = resolvers.get(i).resolve(message);
        }
        try {
            method.invoke(bean, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Method " + method.getName() + " is not accessible.", e);
        }
    }
}