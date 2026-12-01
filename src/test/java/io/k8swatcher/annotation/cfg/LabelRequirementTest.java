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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LabelRequirementTest {

    @Test
    void parse_keyValue() {
        assertEquals(new LabelRequirement("app", List.of("foo")), LabelRequirement.parse("app=foo"));
        assertEquals(
                new LabelRequirement("kubernetes.io/metadata.name", List.of("my-ns_1.0")),
                LabelRequirement.parse(" kubernetes.io/metadata.name = my-ns_1.0 "));
    }

    @Test
    void parse_in() {
        assertEquals(new LabelRequirement("app", List.of("foo", "bar")), LabelRequirement.parse("app in (foo,bar)"));
        assertEquals(
                new LabelRequirement("k8swatcher.io/env", List.of("dev", "test")),
                LabelRequirement.parse(" k8swatcher.io/env  in( dev , test ) "));
        assertEquals(new LabelRequirement("app", List.of("foo")), LabelRequirement.parse("app in (foo)"));
    }

    @Test
    void parse_in_removesRepeatedValues() {
        assertEquals(
                new LabelRequirement("app", List.of("foo", "bar")), LabelRequirement.parse("app in (foo,bar,foo)"));
    }

    @Test
    void parse_keyNamedIn() {
        assertEquals(new LabelRequirement("in", List.of("foo")), LabelRequirement.parse("in=foo"));
        assertEquals(new LabelRequirement("in", List.of("foo", "bar")), LabelRequirement.parse("in in (foo,bar)"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "app",
                "app:foo",
                "app=",
                "=foo",
                "app=foo=bar",
                "app=foo,bar",
                "app=foo,tier=backend",
                "app in ()",
                "app in (foo,)",
                "app in (foo bar)",
                "app in foo,bar",
                "appin (foo,bar)",
                "app in (foo,bar",
                "app in (foo),tier=backend",
                "app notin (foo,bar)",
                "app!=foo",
                "!app"
            })
    void parse_invalid(String label) {
        assertThrows(IllegalArgumentException.class, () -> LabelRequirement.parse(label));
    }
}
