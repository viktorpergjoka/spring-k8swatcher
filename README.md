Spring-K8sWatcher
=========
[![Build](https://github.com/viktorpergjoka/spring-k8swatcher/actions/workflows/build.yml/badge.svg)](https://github.com/viktorpergjoka/spring-k8swatcher/actions/workflows/build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.k8swatcher/spring-k8swatcher?label=Maven%20Central)](https://central.sonatype.com/artifact/io.k8swatcher/spring-k8swatcher)

![Fabric8](https://img.shields.io/badge/Fabric8-8.0.0-blue?logo=kubernetes)

Spring-K8sWatcher is a small Spring Boot library for reacting to Kubernetes resource events.
Annotate a class with `@Informer` and its methods with `@Watch`, and they are called whenever a resource is
added, updated or deleted. This works for built-in resources and for your own custom resources (CRDs).

It is built on the [Fabric8 Kubernetes Client](https://github.com/fabric8io/kubernetes-client) informer API,
so you can write Kubernetes controllers and operators without the boilerplate.


## Contents

- [Requirements](#requirements)
- [Installation](#installation)
- [Quick Start](#quick-start)
- [Watch methods](#watch-methods)
- [Configuration](#configuration)
  - [In the annotation](#in-the-annotation)
  - [In application.yml](#in-applicationyml)
  - [Several values for one label](#several-values-for-one-label)
  - [Rules](#rules)
- [Using your own Kubernetes client](#using-your-own-kubernetes-client)
- [Custom Resource Definitions (CRD)](#custom-resource-definitions-crd)
- [Permissions](#permissions)
- [Examples](#examples)


## Requirements

| spring-k8swatcher | Spring Boot | Fabric8 Kubernetes Client | Java |
|-------------------|-------------|---------------------------|------|
| 2.x               | 4.x         | 8.x                       | 17+  |
| 1.0.x             | 3.x         | 7.x                       | 17+  |

> **Still on Spring Boot 3?** Use spring-k8swatcher 1.0.x. Version 2.x fails at startup on Spring Boot 3 with
> `NoClassDefFoundError: com/fasterxml/jackson/annotation/JsonSerializeAs` or
> `NoClassDefFoundError: io/netty/channel/MultiThreadIoEventLoopGroup`, because Fabric8 8 needs newer Jackson
> and Netty versions than Spring Boot 3 provides.

<details>
<summary>Using 2.x on Spring Boot 3 anyway (not officially supported)</summary>

Override the versions that Spring Boot 3 manages:

```groovy
ext['jackson-bom.version'] = '2.22.0'
ext['netty.version'] = '4.2.18.Final'
```

This also upgrades the Jackson 2 libraries of your own application.

</details>


## Installation

Gradle:

```groovy
implementation 'org.springframework.boot:spring-boot-starter'
implementation 'io.k8swatcher:spring-k8swatcher:2.2.0'
```

Maven:

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter</artifactId>
</dependency>

<dependency>
  <groupId>io.k8swatcher</groupId>
  <artifactId>spring-k8swatcher</artifactId>
  <version>2.2.0</version>
</dependency>
```

You don't need a web server. `spring-boot-starter` is enough, `spring-boot-starter-web` is not required.

<details>
<summary>Using a different Fabric8 Kubernetes Client version</summary>

The Fabric8 Kubernetes Client is included. To use your own version, exclude the included one and add yours.

Gradle:

```groovy
implementation('io.k8swatcher:spring-k8swatcher:2.2.0') {
    exclude group: 'io.fabric8', module: 'kubernetes-client'
}
```

Maven:

```xml
<dependency>
  <groupId>io.k8swatcher</groupId>
  <artifactId>spring-k8swatcher</artifactId>
  <version>2.2.0</version>
  <exclusions>
    <exclusion>
      <groupId>io.fabric8</groupId>
      <artifactId>kubernetes-client</artifactId>
    </exclusion>
  </exclusions>
</dependency>
```

</details>


## Quick Start

**1. Add `@EnableInformer` to your application:**

```java
@SpringBootApplication
@EnableInformer
public class WatchApplication {

    public static void main(String[] args) {
        SpringApplication.run(WatchApplication.class, args);
    }
}
```

**2. Write a class with `@Informer` and add one `@Watch` method per event:**

```java
import io.fabric8.kubernetes.api.model.ConfigMap;
import io.fabric8.kubernetes.api.model.Pod;
import io.fabric8.kubernetes.api.model.Service;
import io.k8swatcher.annotation.EventType;
import io.k8swatcher.annotation.Informer;
import io.k8swatcher.annotation.Watch;

@Informer
public class MyInformer {

    @Watch(event = EventType.ADD, resource = Pod.class)
    public void podAdded(Pod pod) {
        // your logic
    }

    @Watch(event = EventType.UPDATE, resource = ConfigMap.class)
    public void configMapUpdated(ConfigMap oldConfigMap, ConfigMap newConfigMap) {
        // your logic
    }

    @Watch(event = EventType.DELETE, resource = Service.class)
    public void serviceDeleted(Service service) {
        // your logic
    }
}
```

That's it. The informers start when the application is ready and run until it shuts down.

An `@Informer` class is a normal Spring bean, so you can inject other beans into it.

> **Note:** Without any configuration, an informer watches **all namespaces**. This needs cluster-wide
> permissions and is usually more than you want. See [Configuration](#configuration) to limit it.


## Watch methods

The method name does not matter. The parameters do:

| Event    | Parameters                                                             | Called when                                                                                  |
|----------|------------------------------------------------------------------------|----------------------------------------------------------------------------------------------|
| `ADD`    | `(Pod pod)`                                                            | A resource is created. Also called once for every resource that already exists at startup.   |
| `UPDATE` | `(Pod oldPod, Pod newPod)`                                             | A resource changes. Also called on every resync (see below).                                 |
| `DELETE` | `(Pod pod)` or<br>`(Pod pod, boolean deletedFinalStateUnknown)`         | A resource is deleted.                                                                       |

- The parameter type must match the `resource` of the `@Watch` annotation (`Pod` is just the example here).
- The methods must be `public`.
- `deletedFinalStateUnknown` is `true` if the delete event itself was missed. The passed resource is then the
  last known state and may be outdated.
- If the parameters are wrong, the application fails at startup with a message that tells you what to fix.

**UPDATE is also called on every resync.** Every `resyncPeriod` (by default every second) your `UPDATE` methods
are called for each watched resource, even if nothing changed. To react only to real changes, compare the
resource versions:

```java
@Watch(event = EventType.UPDATE, resource = Pod.class)
public void podUpdated(Pod oldPod, Pod newPod) {
    if (oldPod.getMetadata().getResourceVersion().equals(newPod.getMetadata().getResourceVersion())) {
        return; // resync, nothing changed
    }
    // your logic
}
```

If you don't need the resync, turn it off with `resyncPeriod = 0`. Then `UPDATE` methods are only called when
a resource really changes:

```java
@Informer(resyncPeriod = 0)
public class MyInformer {

    @Watch(event = EventType.UPDATE, resource = Pod.class)
    public void podUpdated(Pod oldPod, Pod newPod) { }
}
```

In `application.yml` it is `resyncPeriod: 0` (see [Configuration](#configuration)).

Values from 1 to 999 are too small and are raised to 1000. With a negative value the application fails at startup.


## Configuration

You can limit what an informer watches. These options exist:

| Option         | Description                                                                              | Default                |
|----------------|------------------------------------------------------------------------------------------|------------------------|
| `nsNames`      | Watch only the namespaces with these names.                                              | all namespaces         |
| `nsLabels`     | Watch only the namespaces that have all of these labels. Ignored if `nsNames` is set.    | all namespaces         |
| `resLabels`    | Watch only the resources that have all of these labels.                                  | all resources          |
| `resyncPeriod` | How often `UPDATE` methods are called again for all watched resources, in milliseconds. `0` turns the resync off. Values from 1 to 999 are raised to 1000. | `1000` |
| `clientName`   | Bean name of the `KubernetesClient` to use. See [Using your own Kubernetes client](#using-your-own-kubernetes-client). | the default client |

You can set them in the `@Informer` annotation or in `application.yml`.

### In the annotation

Labels are written like Kubernetes label selectors: `"key=value"`, or `"key in (value1,value2)"` for
[several values](#several-values-for-one-label).

```java
@Informer(nsNames = {"foo", "bar"}, resLabels = {"app=foo"}, resyncPeriod = 2000)
public class MyInformer {

    @Watch(event = EventType.ADD, resource = Pod.class)
    public void podAdded(Pod pod) { }
}
```

This watches Pods with the label `app=foo` in the namespaces `foo` and `bar`.

To select the namespaces by label instead of by name, use `nsLabels`:

```java
@Informer(nsLabels = {"k8swatcher.io/watched=true"}, resLabels = {"app=foo"})
```

This watches Pods with the label `app=foo` in all namespaces that have the label `k8swatcher.io/watched=true`.

### In application.yml

Give the informer a `name` and put the options under `k8swatcher.config.<name>`:

```java
@Informer(name = "myConfig")
public class MyInformer {

    @Watch(event = EventType.ADD, resource = Pod.class)
    public void podAdded(Pod pod) { }
}
```

```yaml
k8swatcher:
  config:
    myConfig:
      nsNames:
        - foo
        - bar
      resLabels:
        app: foo
      resyncPeriod: 2000
```

This does the same as the first annotation example above. With `nsLabels` it looks like this:

```yaml
k8swatcher:
  config:
    myConfig:
      nsLabels:
        "[k8swatcher.io/watched]": true
      resLabels:
        app: foo
```

If you don't set a `name`, the informer uses the config named `default`. So this configures **all** informers
without a name at once:

```yaml
k8swatcher:
  config:
    default:
      nsNames:
        - foo
```

### Several values for one label

To watch resources where a label has **one of** several values, give the label a list of values:

```yaml
k8swatcher:
  config:
    myConfig:
      resLabels:
        app:
          - foo
          - bar
          - baz
```

This watches resources with the label `app=foo`, `app=bar` **or** `app=baz`. It is the same as the Kubernetes
label selector `app in (foo,bar,baz)`. The short form `app: foo,bar,baz` does the same.

In the annotation, use the Kubernetes `in` syntax:

```java
@Informer(resLabels = {"app in (foo,bar,baz)"})
```

Do not write the key several times instead. The application fails at startup:

```yaml
resLabels:
  app: foo
  app: bar    # does not work: duplicate key
```

```java
@Informer(resLabels = {"app=foo", "app=bar"})    // does not work: duplicate key
```

Different labels still mean "and":

```yaml
resLabels:
  app:
    - foo
    - bar
  tier: backend
```

```java
@Informer(resLabels = {"app in (foo,bar)", "tier=backend"})
```

Both watch resources that have `app=foo` or `app=bar`, **and** also `tier=backend`.

"Or" between different labels (`app=foo` or `tier=backend`) is not possible. Other selector operators
(`notin`, `!=`, `!key`) are not supported.

The same works for `nsLabels`.

### Rules

- **application.yml wins.** If an option is set in both places, the value from `application.yml` is used.
  Options that are not set in `application.yml` are taken from the annotation.
- **A `name` must exist in application.yml.** `@Informer(name = "myConfig")` without a
  `k8swatcher.config.myConfig` entry fails at startup.
- **`nsNames` wins over `nsLabels`.** If both are set, `nsLabels` is ignored.
- **Several labels mean "and".** A resource (or namespace) must have all of them.
- **Several values for one label mean "or".** See [Several values for one label](#several-values-for-one-label).
- **Label keys with a `/` need `"[...]"` in application.yml.** Otherwise Spring Boot removes the `/` from the key:

  ```yaml
  nsLabels:
    kubernetes.io/metadata.name: foo        # does not work
    "[kubernetes.io/metadata.name]": foo    # works
  ```

- **Namespaces are looked up once, at startup.** With `nsLabels` (or without any namespace option), namespaces
  that are created or labeled later are only watched after a restart.


## Using your own Kubernetes client

By default a client is created with `new KubernetesClientBuilder().build()`. It picks up your kubeconfig or the
service account inside a cluster
(see [Fabric8: creating a client](https://github.com/fabric8io/kubernetes-client?tab=readme-ov-file#creating-a-client)).

To use your own client, define it as a bean:

```java
@Bean("myClient")
public KubernetesClient myKubernetesClient() {
    return new KubernetesClientBuilder().withConfig(...).build();
}
```

Then reference the bean name in the annotation:

```java
@Informer(clientName = "myClient")
```

or in `application.yml`:

```yaml
k8swatcher:
  config:
    default:
      clientName: myClient
```

If you name the bean `default`, it replaces the default client and you don't need to set `clientName` at all.


## Custom Resource Definitions (CRD)

Custom resources work like any other resource. You only need a Java class for them.

For the `CronTab` example from the
[Kubernetes docs](https://kubernetes.io/docs/tasks/extend-kubernetes/custom-resources/custom-resource-definitions/)
the classes look like this:

```java
@Group("stable.example.com")
@Version("v1")
public class CronTab extends CustomResource<CronTabSpec, CronTabStatus> implements Namespaced { }

public class CronTabSpec {

    private String cronSpec;
    private String image;
    private int replicas;

    // getters and setters
}

public class CronTabStatus {

    private String labelSelector;
    private int replicas;

    // getters and setters
}
```

The spec and status classes are plain Java classes. They don't need to implement `KubernetesResource` and
don't need `@JsonDeserialize`.

Then watch it:

```java
@Watch(event = EventType.ADD, resource = CronTab.class)
public void cronTabAdded(CronTab cronTab) {
    String cronSpec = cronTab.getSpec().getCronSpec();
}
```


## Permissions

The Kubernetes user (or service account) of your application needs:

- **`get`, `list` and `watch`** on every resource type you watch, in every namespace you watch.
- **`list` on namespaces for the whole cluster** (a `ClusterRole`), unless you use `nsNames`. The library has to
  list the namespaces to find the ones matching `nsLabels`, or to find all namespaces if nothing is configured.

If your application runs inside the cluster with a service account that may only access its own namespace,
use `nsNames`. Then no cluster-wide permission is needed.


## Examples

Two example projects are in the [example](example) folder:

- [PodInformerExample](example/PodInformerExample) – sends a message to a webhook when a Pod is added, running or completed.
- [k8s-mcp-server](example/k8s-mcp-server) – an MCP server that gives an AI assistant a live view of the Pods in a cluster.

Both examples still use spring-k8swatcher 1.0.x with Spring Boot 3.
