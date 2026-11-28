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

import io.fabric8.kubernetes.client.informers.SharedIndexInformer;
import io.k8swatcher.annotation.validate.AnnotationValidator;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@SuppressWarnings("rawtypes")
public class InformerEntrypoint {

    static final String KEEP_ALIVE_THREAD_NAME = "k8s-informer-keep-alive";

    private final AnnotationValidator validator;
    private final InformerCreator informerCreator;
    private List<SharedIndexInformer> informerList;
    private Thread keepAliveThread;

    public InformerEntrypoint(AnnotationValidator validator, InformerCreator informerCreator) {
        this.validator = validator;
        this.informerCreator = informerCreator;
        this.informerList = new ArrayList<>();
    }

    @EventListener
    public void onStartUp(ApplicationReadyEvent event) {
        validateAnnotations();
        this.informerList = informerCreator.createInformers();
        informerList.forEach(SharedIndexInformer::start);
        startKeepAliveThread();
    }

    private void startKeepAliveThread() {
        if (informerList.isEmpty()) {
            return;
        }
        CompletableFuture<?>[] stopped = informerList.stream()
                .map(informer -> informer.stopped().toCompletableFuture())
                .toArray(CompletableFuture[]::new);
        CompletableFuture<Void> allStopped = CompletableFuture.allOf(stopped);

        keepAliveThread = new Thread(
                () -> {
                    try {
                        allStopped.join();
                    } catch (CompletionException e) {
                        log.error("Informer stopped with an error", e.getCause());
                    }
                    log.info("All informers stopped");
                },
                KEEP_ALIVE_THREAD_NAME);
        keepAliveThread.setDaemon(false);
        keepAliveThread.start();
    }

    Thread getKeepAliveThread() {
        return keepAliveThread;
    }

    private void validateAnnotations() {
        validator.validateInformerAnnotations();
        validator.validateWatchAnnotations();
        validator.validateHasConfigName();
    }

    @PreDestroy
    public void shutdown() {
        log.info("Stopping informers");
        informerList.forEach(SharedIndexInformer::close);
    }
}
