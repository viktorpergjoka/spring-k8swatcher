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
package io.k8swatcher.annotation.processor;

import io.fabric8.kubernetes.api.model.KubernetesResource;
import io.fabric8.kubernetes.api.model.Namespace;
import io.fabric8.kubernetes.api.model.NamespaceList;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.dsl.FilterWatchListDeletable;
import io.fabric8.kubernetes.client.dsl.NonNamespaceOperation;
import io.fabric8.kubernetes.client.dsl.Resource;
import io.fabric8.kubernetes.client.informers.SharedIndexInformer;
import io.k8swatcher.annotation.Informer;
import io.k8swatcher.annotation.Watch;
import io.k8swatcher.annotation.cfg.InformerConfiguration;
import io.k8swatcher.annotation.cfg.InformerConfigurationProperty;
import io.k8swatcher.annotation.cfg.InformerContext;
import io.k8swatcher.annotation.cfg.LabelRequirement;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

@Component
@AllArgsConstructor
@Slf4j
@SuppressWarnings({"rawtypes", "unchecked"})
public class InformerCreator {

    /**
     * Smallest resync period the Fabric8 client accepts, apart from 0, which turns the resync off.
     */
    private static final long MIN_RESYNC_PERIOD_MILLIS = 1000L;

    private ApplicationContext ctx;
    private InformerConfigurationProperty cfg;
    private KubeClientFactory kubeClientFactory;

    List<SharedIndexInformer> createInformers() {
        List<InformerContext> informerContextList = getInformerContextList();
        List<SharedIndexInformer> informerList = new ArrayList<>();

        informerContextList.forEach(context -> {
            Class<?> beanClass = context.getBeanClass();
            Method[] methods = beanClass.getMethods();
            Map<? extends Class<? extends KubernetesResource>, List<Method>> watchMethods = Arrays.stream(methods)
                    .filter(method -> method.isAnnotationPresent(Watch.class))
                    .collect(Collectors.groupingBy(
                            method -> method.getAnnotation(Watch.class).resource()));

            InformerConfiguration informerConfiguration = context.getCfg();
            KubernetesClient client = context.getClient();
            Set<String> namespaces = getNamespaces(client, informerConfiguration);
            Map<String, List<String>> resLabels = informerConfiguration.getResLabels();

            watchMethods.keySet().forEach(resource -> {
                List<SharedIndexInformer> informers = namespaces.stream()
                        .map(nsName -> (NonNamespaceOperation)
                                client.resources((Class) resource).inNamespace(nsName))
                        .map(nsOperation -> createSharedIndexInformer(
                                nsOperation, resLabels, informerConfiguration.getResyncPeriod()))
                        .map(sharedIndexInformer -> sharedIndexInformer.addEventHandlerWithResyncPeriod(
                                new IndexInformerResHandler(ctx, watchMethods.get(resource), beanClass),
                                informerConfiguration.getResyncPeriod()))
                        .toList();
                informerList.addAll(informers);
            });
            String informerClassName = ClassUtils.getUserClass(beanClass).getName();
            if (namespaces.isEmpty()) {
                log.error(
                        "No namespaces found with labels {} for {}.",
                        informerConfiguration.getNsLabels(),
                        informerClassName);
            } else {
                log.info("{} is watching namespaces {}", informerClassName, namespaces);
            }
        });
        return informerList;
    }

    private Set<String> getNamespaces(KubernetesClient client, InformerConfiguration informerConfiguration) {
        Map<String, List<String>> nsLabels = informerConfiguration.getNsLabels();
        Set<String> nsNames = informerConfiguration.getNsNames();
        if (!nsNames.isEmpty()) {
            return nsNames;
        }

        log.debug("nsLabel={}", nsLabels);
        Function<Namespace, String> namespaceToStringName =
                namespace -> namespace.getMetadata().getName();
        if (nsLabels.isEmpty() && nsNames.isEmpty()) {
            return client.namespaces().list().getItems().stream()
                    .map(namespaceToStringName)
                    .collect(Collectors.toSet());
        }
        FilterWatchListDeletable<Namespace, NamespaceList, Resource<Namespace>> filteredNamespaces =
                filterByLabels(client.namespaces(), nsLabels);
        return filteredNamespaces.list().getItems().stream()
                .map(namespaceToStringName)
                .collect(Collectors.toSet());
    }

    private SharedIndexInformer createSharedIndexInformer(
            NonNamespaceOperation nsOperation, Map<String, List<String>> resLabels, long resyncPeriod) {
        log.debug("resLabels={}", resLabels);
        if (resLabels.isEmpty()) {
            return nsOperation.runnableInformer(resyncPeriod);
        }

        return filterByLabels(nsOperation, resLabels).runnableInformer(resyncPeriod);
    }

    /**
     * A label with one value is matched with "key=value". A label with several values is matched with
     * "key in (value1,value2)", so any of the values is accepted. All labels have to match.
     */
    private FilterWatchListDeletable filterByLabels(
            FilterWatchListDeletable operation, Map<String, List<String>> labels) {
        Map<String, String> singleValueLabels = new LinkedHashMap<>();
        Map<String, List<String>> multiValueLabels = new LinkedHashMap<>();
        labels.forEach((key, values) -> {
            if (values.size() > 1) {
                multiValueLabels.put(key, values);
            } else {
                singleValueLabels.put(key, values.isEmpty() ? "" : values.get(0));
            }
        });

        FilterWatchListDeletable filtered = operation;
        if (!singleValueLabels.isEmpty()) {
            filtered = (FilterWatchListDeletable) filtered.withLabels(singleValueLabels);
        }
        for (Map.Entry<String, List<String>> label : multiValueLabels.entrySet()) {
            filtered = (FilterWatchListDeletable)
                    filtered.withLabelIn(label.getKey(), label.getValue().toArray(String[]::new));
        }
        return filtered;
    }

    private Map<String, List<String>> toLabelMap(String[] labels) {
        Map<String, List<String>> labelMap = new LinkedHashMap<>();
        for (String label : labels) {
            LabelRequirement requirement = LabelRequirement.parse(label);
            if (labelMap.putIfAbsent(requirement.key(), requirement.values()) != null) {
                throw new IllegalArgumentException("Duplicate label key '" + requirement.key() + "'");
            }
        }
        return labelMap;
    }

    private List<InformerContext> getInformerContextList() {
        Map<String, Object> informerBeansMap = ctx.getBeansWithAnnotation(Informer.class);
        return informerBeansMap.values().stream()
                .filter(bean -> Arrays.stream(AopUtils.getTargetClass(bean).getMethods())
                        .anyMatch(method -> method.isAnnotationPresent(Watch.class)))
                .map(bean -> {
                    Informer informer = AopUtils.getTargetClass(bean).getAnnotation(Informer.class);
                    Map<String, InformerConfiguration> configurationMap = cfg.getConfig();
                    InformerConfiguration informerConfiguration =
                            configurationMap.getOrDefault(informer.name(), configurationMap.get("default"));

                    return createInformerContext(bean, informer, informerConfiguration);
                })
                .toList();
    }

    private InformerContext createInformerContext(
            Object bean, Informer informer, InformerConfiguration informerConfiguration) {
        String clientName = informerConfiguration.getClientName();
        if (clientName.isEmpty()) {
            clientName = informer.clientName();
        }

        Map<String, List<String>> nsLabels = informerConfiguration.getNsLabels();
        if (nsLabels.isEmpty()) {
            nsLabels = toLabelMap(informer.nsLabels());
        }
        Map<String, List<String>> resLabels = informerConfiguration.getResLabels();
        if (resLabels.isEmpty()) {
            resLabels = toLabelMap(informer.resLabels());
        }
        Long resyncPeriod = informerConfiguration.getResyncPeriod();
        if (resyncPeriod == null) {
            resyncPeriod = informer.resyncPeriod();
        }
        String informerClassName = AopUtils.getTargetClass(bean).getName();
        if (resyncPeriod < 0) {
            throw new IllegalArgumentException("Invalid resyncPeriod " + resyncPeriod + " for class "
                    + informerClassName + ". It has to be 0 (no resync) or at least " + MIN_RESYNC_PERIOD_MILLIS);
        }
        if (resyncPeriod == 0) {
            log.debug("Resync is turned off for class {}", informerClassName);
        } else if (resyncPeriod < MIN_RESYNC_PERIOD_MILLIS) {
            log.warn(
                    "Resync period {} for class {} is too small. Changing it to minimal allowed value of {}",
                    resyncPeriod,
                    informerClassName,
                    MIN_RESYNC_PERIOD_MILLIS);
            resyncPeriod = MIN_RESYNC_PERIOD_MILLIS;
        }
        Set<String> nsNames = informerConfiguration.getNsNames();
        if (nsNames.isEmpty()) {
            nsNames = Set.of(informer.nsNames());
        }
        InformerConfiguration newCfg =
                new InformerConfiguration(nsLabels, resLabels, resyncPeriod, clientName, nsNames);

        return new InformerContext(bean.getClass(), informer, newCfg, kubeClientFactory.getClient(clientName));
    }
}
