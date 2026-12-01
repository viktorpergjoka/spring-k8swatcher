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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.fabric8.kubernetes.client.informers.SharedIndexInformer;
import io.k8swatcher.annotation.validate.AnnotationValidator;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.context.event.ApplicationReadyEvent;

@ExtendWith(MockitoExtension.class)
class InformerEntrypointTest {

    private static final long JOIN_TIMEOUT_MS = 5_000;

    @Mock
    private AnnotationValidator validator;

    @Mock
    private InformerCreator informerCreator;

    @Mock
    private SharedIndexInformer informer1;

    @Mock
    private SharedIndexInformer informer2;

    @Mock
    private ApplicationReadyEvent applicationReadyEvent;

    private final CompletableFuture<Void> informer1Stopped = new CompletableFuture<>();
    private final CompletableFuture<Void> informer2Stopped = new CompletableFuture<>();

    private InformerEntrypoint informerEntrypoint;

    @BeforeEach
    void setUp() {
        informerEntrypoint = new InformerEntrypoint(validator, informerCreator);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        informer1Stopped.complete(null);
        informer2Stopped.complete(null);
        Thread keepAlive = informerEntrypoint.getKeepAliveThread();
        if (keepAlive != null) {
            keepAlive.join(JOIN_TIMEOUT_MS);
        }
    }

    private void givenInformers(SharedIndexInformer... informers) {
        when(informerCreator.createInformers()).thenReturn(Arrays.asList(informers));
        lenient().when(informer1.stopped()).thenReturn(informer1Stopped);
        lenient().when(informer2.stopped()).thenReturn(informer2Stopped);
    }

    @Test
    void onStartUp_validatesAnnotations() {
        when(informerCreator.createInformers()).thenReturn(Collections.emptyList());

        informerEntrypoint.onStartUp(applicationReadyEvent);

        verify(validator).validateInformerAnnotations();
        verify(validator).validateWatchAnnotations();
        verify(validator).validateHasConfigName();
    }

    @Test
    void onStartUp_createsAndStartsInformers() {
        givenInformers(informer1, informer2);

        informerEntrypoint.onStartUp(applicationReadyEvent);

        verify(informerCreator).createInformers();
        verify(informer1).start();
        verify(informer2).start();
    }

    @Test
    void onStartUp_executesInCorrectOrder() {
        givenInformers(informer1);

        informerEntrypoint.onStartUp(applicationReadyEvent);

        InOrder inOrder = inOrder(validator, informerCreator, informer1);
        inOrder.verify(validator).validateInformerAnnotations();
        inOrder.verify(validator).validateWatchAnnotations();
        inOrder.verify(validator).validateHasConfigName();
        inOrder.verify(informerCreator).createInformers();
        inOrder.verify(informer1).start();
    }

    @Test
    void onStartUp_returnsWithoutBlockingAndStartsNonDaemonKeepAliveThread() {
        givenInformers(informer1, informer2);

        assertTimeoutPreemptively(
                Duration.ofMillis(JOIN_TIMEOUT_MS), () -> informerEntrypoint.onStartUp(applicationReadyEvent));

        Thread keepAlive = informerEntrypoint.getKeepAliveThread();
        assertNotNull(keepAlive);
        assertEquals(InformerEntrypoint.KEEP_ALIVE_THREAD_NAME, keepAlive.getName());
        assertFalse(keepAlive.isDaemon());
        assertTrue(keepAlive.isAlive());
    }

    @Test
    void keepAliveThread_runsUntilAllInformersStopped() throws InterruptedException {
        givenInformers(informer1, informer2);

        informerEntrypoint.onStartUp(applicationReadyEvent);
        Thread keepAlive = informerEntrypoint.getKeepAliveThread();

        informer1Stopped.complete(null);
        keepAlive.join(200);
        assertTrue(keepAlive.isAlive(), "must stay alive while an informer is still running");

        informer2Stopped.complete(null);
        keepAlive.join(JOIN_TIMEOUT_MS);
        assertFalse(keepAlive.isAlive());
    }

    @Test
    void keepAliveThread_endsWhenInformerStopsExceptionally() throws InterruptedException {
        givenInformers(informer1);

        informerEntrypoint.onStartUp(applicationReadyEvent);
        Thread keepAlive = informerEntrypoint.getKeepAliveThread();

        informer1Stopped.completeExceptionally(new IllegalStateException("watch failed"));
        keepAlive.join(JOIN_TIMEOUT_MS);
        assertFalse(keepAlive.isAlive());
    }

    @Test
    void onStartUp_handlesEmptyInformerList() {
        when(informerCreator.createInformers()).thenReturn(Collections.emptyList());

        informerEntrypoint.onStartUp(applicationReadyEvent);

        verify(validator).validateInformerAnnotations();
        verify(validator).validateWatchAnnotations();
        verify(informerCreator).createInformers();
        assertNull(informerEntrypoint.getKeepAliveThread());
        verifyNoMoreInteractions(informer1, informer2);
    }

    @Test
    void shutdown_closesAllInformers() {
        givenInformers(informer1, informer2);

        informerEntrypoint.onStartUp(applicationReadyEvent);
        informerEntrypoint.shutdown();

        verify(informer1).close();
        verify(informer2).close();
    }

    @Test
    void shutdown_handlesEmptyInformerList() {
        when(informerCreator.createInformers()).thenReturn(Collections.emptyList());

        informerEntrypoint.onStartUp(applicationReadyEvent);
        informerEntrypoint.shutdown();

        verifyNoInteractions(informer1, informer2);
    }
}
