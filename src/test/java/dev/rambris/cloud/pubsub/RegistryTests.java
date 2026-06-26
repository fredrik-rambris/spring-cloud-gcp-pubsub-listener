/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub;

import dev.rambris.cloud.pubsub.annotation.PubSubListener;
import dev.rambris.myapp.Application;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = Application.class)
public class RegistryTests {
    @Autowired
    PubSubListenerRegistry registry;

    @Test
    void scanTest() {
        var result = registry.scan();
        assertThat(result).isNotEmpty();
        assertThat(result.getFirst().annotation()).isInstanceOf(PubSubListener.class);
        assertThat(result.getFirst().annotation().subscription()).isEqualTo("message-topic");
    }
}
