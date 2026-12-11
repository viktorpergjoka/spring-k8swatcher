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
package io.k8swatcher.annotation;

import java.lang.annotation.*;
import org.springframework.stereotype.Component;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Component
@Documented
public @interface Informer {

    String name() default "default";

    String clientName() default "default";

    String[] nsNames() default {};

    /**
     * Labels a namespace must have, written like Kubernetes label selectors: {@code "key=value"} or
     * {@code "key in (value1,value2)"}. A namespace has to match all of them. Ignored if {@link #nsNames()} is set.
     */
    String[] nsLabels() default {};

    /**
     * Labels a resource must have, written like Kubernetes label selectors: {@code "key=value"} or
     * {@code "key in (value1,value2)"}. A resource has to match all of them.
     */
    String[] resLabels() default {};

    /**
     * How often the {@code UPDATE} methods are called again for all watched resources, in milliseconds.
     * {@code 0} turns the resync off. Values from 1 to 999 are raised to 1000. A negative value stops the
     * application at startup.
     */
    long resyncPeriod() default 1000L;
}
