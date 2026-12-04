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
package io.k8swatcher.annotation.cfg;

import java.util.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class InformerConfiguration {

    /**
     * Label key to its allowed values. Several values for one key mean "or", different keys mean "and".
     */
    private Map<String, List<String>> nsLabels = new HashMap<>();

    /**
     * Label key to its allowed values. Several values for one key mean "or", different keys mean "and".
     */
    private Map<String, List<String>> resLabels = new HashMap<>();

    private Long resyncPeriod;
    private String clientName = "";
    private Set<String> nsNames = new HashSet<>();
}
