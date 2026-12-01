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

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One label of {@code @Informer(nsLabels = ...)} / {@code @Informer(resLabels = ...)}, written like a Kubernetes label
 * selector: {@code key=value} or {@code key in (value1,value2)}.
 *
 * @param key    the label key
 * @param values the allowed values, at least one. Several values mean "or"
 */
public record LabelRequirement(String key, List<String> values) {

    public static final String FORMAT = "key=value or key in (value1,value2)";

    private static final String KEY = "[A-Za-z0-9._/-]+";
    private static final String VALUE = "[A-Za-z0-9._-]+";
    private static final Pattern EQUALS = Pattern.compile("\\s*(" + KEY + ")\\s*=\\s*(" + VALUE + ")\\s*");
    private static final Pattern IN = Pattern.compile("\\s*(" + KEY + ")\\s+in\\s*\\(([^()]*)\\)\\s*");
    private static final Pattern SINGLE_VALUE = Pattern.compile(VALUE);

    /**
     * @throws IllegalArgumentException if the label is neither {@code key=value} nor {@code key in (value1,value2)}
     */
    public static LabelRequirement parse(String label) {
        Matcher equals = EQUALS.matcher(label);
        if (equals.matches()) {
            return new LabelRequirement(equals.group(1), List.of(equals.group(2)));
        }
        Matcher in = IN.matcher(label);
        if (in.matches()) {
            List<String> values = Arrays.stream(in.group(2).split(",", -1))
                    .map(String::trim)
                    .distinct()
                    .toList();
            if (values.stream().allMatch(value -> SINGLE_VALUE.matcher(value).matches())) {
                return new LabelRequirement(in.group(1), values);
            }
        }
        throw new IllegalArgumentException("Invalid label '" + label + "'. Format has to be " + FORMAT);
    }
}
