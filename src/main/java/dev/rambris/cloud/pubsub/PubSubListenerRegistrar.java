/*
 * SPDX-FileCopyrightText: 2026 Fredrik Rambris <fredrik@rambris.com>
 * SPDX-License-Identifier: Apache-2.0
 * See LICENSE in the project root.
 */

package dev.rambris.cloud.pubsub;

import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.util.ClassUtils;

class PubSubListenerRegistrar implements ImportBeanDefinitionRegistrar {

    @Override
    public void registerBeanDefinitions(
            AnnotationMetadata metadata,
            BeanDefinitionRegistry registry) {

        // Strip inner-class suffix before extracting package — "a.b.Outer$Inner" → "a.b"
        String className = metadata.getClassName();
        String outerClassName = className.contains("$") ? className.substring(0, className.indexOf('$')) : className;
        String basePackage = ClassUtils.getPackageName(outerClassName);

        BeanDefinitionBuilder builder = BeanDefinitionBuilder
                .genericBeanDefinition(PubSubListenerRegistry.class)
                .addConstructorArgValue(basePackage)
                .setAutowireMode(org.springframework.beans.factory.config.AutowireCapableBeanFactory.AUTOWIRE_CONSTRUCTOR);

        registry.registerBeanDefinition("pubSubListenerRegistry", builder.getBeanDefinition());
    }
}