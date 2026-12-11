## CHANGELOG

### 2.2.0

#### Bugs
* Fix #41: `resyncPeriod = 0` turns the resync off
  * With `0` the `UPDATE` methods are only called when a resource really changes. Before, `0` was raised to 1000
  * Values from 1 to 999 are still raised to 1000
  * This works in the annotation and in `application.yml`. See the README section "Watch methods"

#### Enhancement
* #41: The startup log line with the watched namespaces now contains the informer class, for example
  `com.example.MyInformer is watching namespaces [foo, bar]`

#### _**Note**_: Breaking changes
* `resyncPeriod = 0` no longer means a resync every second. If you set `0` and rely on the resync, use `1000`
* A negative `resyncPeriod` now stops the application at startup with an `IllegalArgumentException`. Before, it was
  raised to 1000

### 2.1.0

#### Enhancement
* Fix #39: Support several values for one label ("or")
  * `application.yml`: a label in `nsLabels` / `resLabels` can have a list of values. A resource (or namespace) matches
    if the label has one of them. A single value works as before
  * Annotation: use the Kubernetes `in` syntax, for example `resLabels = {"app in (foo,bar)"}`
  * Different labels still mean "and". See the README section "Several values for one label"

#### _**Note**_: Breaking changes
* `InformerConfiguration.nsLabels` and `InformerConfiguration.resLabels` are now `Map<String, List<String>>` instead of
  `Map<String, String>`. This only affects code that creates or reads an `InformerConfiguration` directly.
  `application.yml` and annotation configuration keep working without changes
* Labels in `@Informer(nsLabels = ...)` / `@Informer(resLabels = ...)` are checked more strictly at startup. A label
  has to be `key=value` or `key in (value1,value2)`. Labels like `"app=foo,bar"` were accepted before and now fail.
  Use `"app in (foo,bar)"`

### 2.0.0

* Fix #35: Dependency update

#### Dependency Upgrade
* Spring Boot upgrade from 3.5.11 to 4.2.0 (Spring Framework 7, Jackson 3, JUnit 6)
* fabric8 kubernetes-client upgrade from 7.7.0 to 8.0.0 (Jackson 3, Vert.x 5 as default HTTP client)
* Gradle upgrade from 8.10 to 9.9.3
* Spotless plugin upgrade from 7.2.1 to 8.9.0

#### _**Note**_: Breaking changes
* Requires Spring Boot 4.x. Spring Boot 3.x users should stay on 1.0.x. On Spring Boot 3 the application fails at
  startup with `NoClassDefFoundError` (Jackson/Netty version conflicts). See the README Prerequisites section
* Jackson 3: Custom Resource spec/status classes should be plain POJOs. If they implement `KubernetesResource` and use
  `@JsonDeserialize`, it must be imported from `tools.jackson.databind.annotation` instead of
  `com.fasterxml.jackson.databind.annotation`. See the README Custom Resource Definitions section
* fabric8 8.0.0 defaults to the Vert.x 5 HttpClient (`kubernetes-httpclient-vertx-5`). If you exclude the default
  HttpClient to use another one, change the exclusion from `kubernetes-httpclient-vertx` to `kubernetes-httpclient-vertx-5`.
  See the [fabric8 migration guide](https://github.com/fabric8io/kubernetes-client/blob/main/doc/MIGRATION-v8.md)

### 1.0.9 

* Fix #33: Dependency update


### 1.0.8 (2025-11-02)

#### Dependency Upgrade
* Fix #30: Dependency Upgrade

### Bugs
* Fix #29: Throw an exception if a config is not found

### 1.0.7 (2025-10-20)
* Fix#27 reverted changes to v1.0.5 for blocking informers from shutdown


### 1.0.6 (2025-08-09)

* Fix #25
  * refactored InformerEntrypoint to use SmartLifecycle
  * Spring boot upgrade to 3.5.4
  * fabric8 upgrade to 7.3.1

### 1.0.5 (2025-05-06)

#### Dependency Upgrade
* Fix #21: Dependency Upgrade

### 1.0.4 (2025-03-14)

#### Bugs
* Fix #14: informers are shutting down immediately when vert.x is used as http client 

### 1.0.3 (2025-01-19)

####  Bugs
* Fix #16: informers shutdown with no error message when no namespace with nsLabel exists

#### Enhancement
* Fix #17: improve informer creation when same resources are watched

### 1.0.2 (2025-01-08)

#### Dependency Downgrade
* Fix #14: downgrade fabric8 from 7.0.1 to 6.13.4

### 1.0.1 (2025-01-08)

* Fix #11: implement cache for the events

#### Dependency Upgrade
* Fix #12: Dependency Upgrade

####  Bugs
* Fix #9: Remove Exception when resyncPeriod

### 0.0.4 (2024-11-15)

#### Dependency Upgrade
* Fix #7: Dependency Upgrade

####  Bugs
* Fix #5: all informer should be started after all are constructed

### 0.0.3 (2024-10-15)

####  Bugs
* Fix #2: remove namespaces.list() with users with restricted roles

####  New Features
* Fix #2 Add nsNames to explicitly name the namespaces on which the watch should be done
