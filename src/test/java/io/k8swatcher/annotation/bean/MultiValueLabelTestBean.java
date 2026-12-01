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
package io.k8swatcher.annotation.bean;

import io.k8swatcher.annotation.Informer;

@Informer(
        nsLabels = {"kubernetes.io/metadata.name=foo", "kubernetes.io/metadata.name=bar"},
        resLabels = {"app=foo", "app=bar"})
public class MultiValueLabelTestBean {}
