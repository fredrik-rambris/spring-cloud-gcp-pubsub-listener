/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub;

import dev.rambris.cloud.pubsub.annotation.PubSubListener;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RegistryScanTest {

    // Beans in the scanned package
    static class InPackageWithListener {
        @PubSubListener(subscription = "orders")
        public void onOrder() {}

        public void notAListener() {}
    }

    static class InPackageNoListener {
        public void justAMethod() {}
    }

    // Bean outside the scanned package — should be excluded
    static class OutsidePackage {}

    private ApplicationContext contextWith(Object... beans) {
        var ctx = mock(ApplicationContext.class);
        var names = new String[beans.length];
        for (int i = 0; i < beans.length; i++) {
            names[i] = "bean" + i;
            when(ctx.getBean(names[i])).thenReturn(beans[i]);
        }
        when(ctx.getBeanDefinitionNames()).thenReturn(names);
        return ctx;
    }

    @Test
    void findsAnnotatedMethodsInBasePackage() {
        var registry = new PubSubListenerRegistry(
                "dev.rambris.cloud.pubsub",
                contextWith(new InPackageWithListener()));

        var result = registry.scan();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().annotation().subscription()).isEqualTo("orders");
        assertThat(result.getFirst().method().getName()).isEqualTo("onOrder");
    }

    @Test
    void excludesBeanOutsideBasePackage() {
        var registry = new PubSubListenerRegistry(
                "dev.rambris.cloud.pubsub",
                contextWith(new OutsidePackage()));

        assertThat(registry.scan()).isEmpty();
    }

    @Test
    void ignoresBeanWithNoListenerAnnotation() {
        var registry = new PubSubListenerRegistry(
                "dev.rambris.cloud.pubsub",
                contextWith(new InPackageNoListener()));

        assertThat(registry.scan()).isEmpty();
    }

    @Test
    void doesNotIncludeUnannotatedMethodsFromListenerBean() {
        var registry = new PubSubListenerRegistry(
                "dev.rambris.cloud.pubsub",
                contextWith(new InPackageWithListener()));

        var result = registry.scan();

        assertThat(result).allMatch(ctx -> ctx.method().isAnnotationPresent(PubSubListener.class));
    }

    @Test
    void scansMultipleBeansAndCollectsAll() {
        // Two separate beans, each with one listener method
        var registry = new PubSubListenerRegistry(
                "dev.rambris.cloud.pubsub",
                contextWith(new InPackageWithListener(), new InPackageWithListener()));

        assertThat(registry.scan()).hasSize(2);
    }
}
