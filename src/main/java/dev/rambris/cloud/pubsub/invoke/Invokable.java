/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub.invoke;

import com.google.pubsub.v1.PubsubMessage;

import java.lang.reflect.InvocationTargetException;

public interface Invokable {
    void invoke(PubsubMessage message) throws InvocationTargetException, IllegalStateException;
}
