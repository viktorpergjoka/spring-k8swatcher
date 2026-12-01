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

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ByteArrayResource;

class InformerConfigurationPropertyTest {

    @Test
    void postConstruct_createsDefaultConfiguration_whenNotPresent() {
        InformerConfigurationProperty property = new InformerConfigurationProperty();

        property.postConstruct();

        assertNotNull(property.getConfig());
        assertTrue(property.getConfig().containsKey("default"));
        assertNotNull(property.getConfig().get("default"));
    }

    @Test
    void postConstruct_doesNotOverwriteExistingDefaultConfiguration() {
        InformerConfigurationProperty property = new InformerConfigurationProperty();
        InformerConfiguration customDefault = new InformerConfiguration(
                Map.of("key", List.of("value")),
                Map.of("label", List.of("test")),
                5000L,
                "customClient",
                Set.of("namespace1"));

        property.getConfig().put("default", customDefault);
        property.postConstruct();

        assertSame(customDefault, property.getConfig().get("default"));
        assertEquals("customClient", property.getConfig().get("default").getClientName());
    }

    @Test
    void postConstruct_preservesExistingConfigurations() {
        InformerConfigurationProperty property = new InformerConfigurationProperty();

        InformerConfiguration custom = new InformerConfiguration();
        property.getConfig().put("custom", custom);

        property.postConstruct();

        assertEquals(2, property.getConfig().size());
        assertTrue(property.getConfig().containsKey("custom"));
        assertTrue(property.getConfig().containsKey("default"));
        assertSame(custom, property.getConfig().get("custom"));
    }

    private InformerConfiguration bindDefaultConfig(String yaml) throws IOException {
        List<PropertySource<?>> sources =
                new YamlPropertySourceLoader().load("test", new ByteArrayResource(yaml.getBytes()));
        return new Binder(ConfigurationPropertySources.from(sources))
                .bind("k8swatcher", InformerConfigurationProperty.class)
                .get()
                .getConfig()
                .get("default");
    }

    @Test
    void binding_singleLabelValue_isBoundAsOneValue() throws IOException {
        InformerConfiguration cfg = bindDefaultConfig("""
                k8swatcher:
                  config:
                    default:
                      nsLabels:
                        "[kubernetes.io/metadata.name]": foo
                      resLabels:
                        app: myApp
                        watched: true
                """);

        assertEquals(Map.of("kubernetes.io/metadata.name", List.of("foo")), cfg.getNsLabels());
        assertEquals(Map.of("app", List.of("myApp"), "watched", List.of("true")), cfg.getResLabels());
    }

    @Test
    void binding_listOfLabelValues_isBoundToOneKey() throws IOException {
        InformerConfiguration cfg = bindDefaultConfig("""
                k8swatcher:
                  config:
                    default:
                      nsLabels:
                        "[kubernetes.io/metadata.name]":
                          - foo
                          - bar
                      resLabels:
                        "[mylabel]":
                          - 123
                          - 345
                          - 678
                        app: myApp
                """);

        assertEquals(Map.of("kubernetes.io/metadata.name", List.of("foo", "bar")), cfg.getNsLabels());
        assertEquals(Map.of("mylabel", List.of("123", "345", "678"), "app", List.of("myApp")), cfg.getResLabels());
    }

    @Test
    void binding_commaSeparatedLabelValues_isBoundToOneKey() throws IOException {
        InformerConfiguration cfg = bindDefaultConfig("""
                k8swatcher:
                  config:
                    default:
                      resLabels:
                        app: foo,bar
                """);

        assertEquals(Map.of("app", List.of("foo", "bar")), cfg.getResLabels());
    }
}
