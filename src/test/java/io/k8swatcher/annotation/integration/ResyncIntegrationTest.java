/*
 * Copyright (C) 2025 Viktor Pergjoka
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.k8swatcher.annotation.integration;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.PodBuilder;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.informers.SharedIndexInformer;
import io.fabric8.kubernetes.client.server.mock.EnableKubernetesMockClient;
import io.k8swatcher.annotation.EventType;
import io.k8swatcher.annotation.Informer;
import io.k8swatcher.annotation.Watch;
import io.k8swatcher.annotation.cfg.InformerConfigurationProperty;
import io.k8swatcher.annotation.processor.InformerCreator;
import io.k8swatcher.annotation.processor.KubeClientFactory;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Runs real Fabric8 informers against the mock server to check when the UPDATE methods are called by a resync.
 */
@EnableKubernetesMockClient(crud = true)
public class ResyncIntegrationTest {

    private static final String NAMESPACE = "test-ns";
    private static final String POD_NAME = "test-pod";

    private KubernetesClient client;

    private ApplicationContext ctx;
    private KubeClientFactory kubeClientFactory;
    private InformerConfigurationProperty cfgProp;
    private List<SharedIndexInformer<?>> informers = List.of();

    public static class PodEventCounter {
        final AtomicInteger added = new AtomicInteger();
        final AtomicInteger resyncs = new AtomicInteger();
        final AtomicInteger changes = new AtomicInteger();

        @Watch(event = EventType.ADD, resource = Pod.class)
        public void onAdd(Pod pod) {
            added.incrementAndGet();
        }

        @Watch(event = EventType.UPDATE, resource = Pod.class)
        public void onUpdate(Pod oldPod, Pod newPod) {
            boolean sameVersion = oldPod.getMetadata()
                    .getResourceVersion()
                    .equals(newPod.getMetadata().getResourceVersion());
            if (sameVersion) {
                resyncs.incrementAndGet();
            } else {
                changes.incrementAndGet();
            }
        }
    }

    @Informer(nsNames = {NAMESPACE})
    public static class DefaultResyncBean extends PodEventCounter {}

    @Informer(
            nsNames = {NAMESPACE},
            resyncPeriod = 0)
    public static class NoResyncBean extends PodEventCounter {}

    @BeforeEach
    void setUp() {
        ctx = mock(ApplicationContext.class);

        cfgProp = new InformerConfigurationProperty();
        cfgProp.postConstruct();

        kubeClientFactory = mock(KubeClientFactory.class);
        when(kubeClientFactory.getClient(anyString())).thenReturn(client);

        client.pods()
                .inNamespace(NAMESPACE)
                .resource(new PodBuilder()
                        .withNewMetadata()
                        .withName(POD_NAME)
                        .endMetadata()
                        .build())
                .create();
    }

    @AfterEach
    void tearDown() {
        informers.forEach(SharedIndexInformer::stop);
    }

    @Test
    void updateIsCalledByResync_whenResyncPeriodIsDefault() {
        DefaultResyncBean bean = new DefaultResyncBean();
        startInformers(bean);

        await().atMost(Duration.ofSeconds(5)).until(() -> bean.added.get() == 1);
        await().atMost(Duration.ofSeconds(5)).until(() -> bean.resyncs.get() >= 2);
        assertEquals(0, bean.changes.get());
    }

    @Test
    void updateIsNotCalledByResync_whenResyncPeriodIsZero() {
        NoResyncBean bean = new NoResyncBean();
        startInformers(bean);

        await().atMost(Duration.ofSeconds(5)).until(() -> bean.added.get() == 1);
        await().during(Duration.ofMillis(2500))
                .atMost(Duration.ofSeconds(4))
                .until(() -> bean.resyncs.get() == 0 && bean.changes.get() == 0);

        client.pods().inNamespace(NAMESPACE).withName(POD_NAME).edit(pod -> new PodBuilder(pod)
                .editMetadata()
                .addToLabels("changed", "true")
                .endMetadata()
                .build());

        await().atMost(Duration.ofSeconds(5)).until(() -> bean.changes.get() == 1);
        assertEquals(0, bean.resyncs.get());
    }

    private void startInformers(Object bean) {
        when(ctx.getBeansWithAnnotation(Informer.class)).thenReturn(Map.of("bean", bean));
        doReturn(bean).when(ctx).getBean(bean.getClass());

        InformerCreator informerCreator = new InformerCreator(ctx, cfgProp, kubeClientFactory);
        informers = ReflectionTestUtils.invokeMethod(informerCreator, "createInformers");
        informers.forEach(SharedIndexInformer::start);
    }
}
