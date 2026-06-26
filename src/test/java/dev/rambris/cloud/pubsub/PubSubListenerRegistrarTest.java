/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.core.type.AnnotationMetadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.*;

class PubSubListenerRegistrarTest {

    @Test
    void registersRegistryBeanWithBasePackageFromAnnotatedClass() {
        var metadata = mock(AnnotationMetadata.class);
        when(metadata.getClassName()).thenReturn("com.example.myapp.Application");

        var registry = mock(BeanDefinitionRegistry.class);
        var bdCaptor = forClass(BeanDefinition.class);

        new PubSubListenerRegistrar().registerBeanDefinitions(metadata, registry);

        verify(registry).registerBeanDefinition(eq("pubSubListenerRegistry"), bdCaptor.capture());

        AbstractBeanDefinition bd = (AbstractBeanDefinition) bdCaptor.getValue();
        assertThat(bd.getBeanClassName()).isEqualTo(PubSubListenerRegistry.class.getName());
        assertThat(bd.getConstructorArgumentValues().getArgumentValue(0, String.class).getValue())
                .isEqualTo("com.example.myapp");
        assertThat(bd.getAutowireMode()).isEqualTo(AutowireCapableBeanFactory.AUTOWIRE_CONSTRUCTOR);
    }

    @Test
    void extractsPackageCorrectlyWhenAnnotationIsOnInnerClass() {
        var metadata = mock(AnnotationMetadata.class);
        when(metadata.getClassName()).thenReturn("com.example.myapp.Application$Config");

        var registry = mock(BeanDefinitionRegistry.class);
        var bdCaptor = forClass(BeanDefinition.class);

        new PubSubListenerRegistrar().registerBeanDefinitions(metadata, registry);

        verify(registry).registerBeanDefinition(eq("pubSubListenerRegistry"), bdCaptor.capture());

        AbstractBeanDefinition bd = (AbstractBeanDefinition) bdCaptor.getValue();
        assertThat(bd.getConstructorArgumentValues().getArgumentValue(0, String.class).getValue())
                .isEqualTo("com.example.myapp");
    }
}
