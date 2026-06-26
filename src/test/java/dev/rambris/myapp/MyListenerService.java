/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.myapp;

import dev.rambris.cloud.pubsub.annotation.PubSubListener;
import org.springframework.stereotype.Component;

@Component
public class MyListenerService {

    @PubSubListener(subscription ="message-topic")
    public void handleMessages() {

    }
}
