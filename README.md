# spring-cloud-gcp-pubsub-listener

Annotation-driven Google Cloud Pub/Sub listener for Spring Boot 4, modelled after `@RabbitListener` and `@KafkaListener`.

Spring Cloud GCP has no `@PubSubListener` equivalent. The official approach — wiring `PubSubInboundChannelAdapter` with `@ServiceActivator` — requires Spring Integration boilerplate for every subscription. This library removes that boilerplate: annotate a method, and it receives messages.

> **Status:** pre-release — not yet published to Maven Central.

---

## Requirements

- Java 21+
- Spring Boot 4.x (Spring Framework 7)
- `spring-cloud-gcp-starter-pubsub`

Spring Boot 3.x is untested.

---

## Installation

Until the library is published to Maven Central, build and install it locally:

```bash
git clone https://github.com/fredrik-rambris/spring-cloud-gcp-pubsub-listener.git
cd spring-cloud-gcp-pubsub-listener
mvn install
```

Then add the dependency to your project:

```xml
<dependency>
    <groupId>dev.rambris.cloud</groupId>
    <artifactId>spring-cloud-gcp-pubsub-listener</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

You also need `spring-cloud-gcp-starter-pubsub` in your project if it is not already there:

```xml
<dependency>
    <groupId>com.google.cloud</groupId>
    <artifactId>spring-cloud-gcp-starter-pubsub</artifactId>
</dependency>
```

---

## Quick start

### 1. Enable the listener scanner

Add `@EnablePubSubListeners` to your `@SpringBootApplication` class:

```java
@SpringBootApplication
@EnablePubSubListeners
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
```

### 2. Annotate listener methods

Add `@PubSubListener` to any method in a Spring-managed bean (`@Component`, `@Service`, etc.):

```java
@Service
public class OrderService {

    @PubSubListener(subscription = "orders-sub")
    public void onOrder(@Payload Order order) {
        // called for every message on orders-sub
    }
}
```

The library handles subscribing, acking, and nacking automatically.

---

## Parameter types

Each parameter of a listener method is resolved by its annotation or type. Any combination is supported.

### `@Payload` — deserialize the message body

Deserializes the Pub/Sub message data (UTF-8 JSON) into any Java type using Jackson:

```java
@PubSubListener(subscription = "orders-sub")
public void onOrder(@Payload Order order) { ... }
```

Requires a `PubSubMessageConverter` bean in the application context. You must declare one explicitly — see [Configuration](#configuration) below.

### `@Header` — read a message attribute

Reads a named entry from the Pub/Sub message attributes map:

```java
@PubSubListener(subscription = "orders-sub")
public void onOrder(@Header("x-source") String source) { ... }
```

By default the header is required and an `IllegalArgumentException` is thrown if absent. Use `required = false` to allow `null`, or declare the parameter as `Optional<String>` to get an `Optional` instead:

```java
// nullable
@PubSubListener(subscription = "orders-sub")
public void onOrder(@Header(value = "x-source", required = false) String source) { ... }

// Optional
@PubSubListener(subscription = "orders-sub")
public void onOrder(@Header("x-source") Optional<String> source) { ... }
```

### `@MessageId` — the Pub/Sub message ID

Injects the message ID assigned by Pub/Sub as a `String`:

```java
@PubSubListener(subscription = "orders-sub")
public void onOrder(@MessageId String messageId) { ... }
```

### `PubsubMessage` — raw message

Injects the raw protobuf message for full control:

```java
@PubSubListener(subscription = "orders-sub")
public void onOrder(PubsubMessage message) { ... }
```

### Combining parameters

All parameter types can be mixed freely:

```java
@PubSubListener(subscription = "orders-sub")
public void onOrder(
        @Payload Order order,
        @Header("x-source") String source,
        @MessageId String messageId) {
    ...
}
```

---

## Configuration

### `PubSubMessageConverter` (required for `@Payload`)

Spring Cloud GCP does not auto-configure a `PubSubMessageConverter`. If any of your listener methods use `@Payload`, declare a converter bean in your application:

```java
@Bean
public PubSubMessageConverter pubSubMessageConverter(ObjectMapper objectMapper) {
    return new JacksonPubSubMessageConverter(objectMapper);
}
```

`JacksonPubSubMessageConverter` is provided by `spring-cloud-gcp-pubsub`. It uses Jackson 3's `tools.jackson.databind.ObjectMapper`. If you use `spring-boot-starter-web` or `spring-boot-starter-json`, an `ObjectMapper` bean is already auto-configured and can be injected directly. Otherwise declare one yourself.

Startup will fail fast with a clear error if a `@Payload` parameter is found but no converter bean is present.

---

## Ack / nack behaviour

| Outcome | Action |
|---|---|
| Method returns normally | `ack` — message is consumed |
| Method throws any exception | `nack` — Pub/Sub redelivers the message |
| Message cannot be deserialized (malformed JSON) | `ack` — message is discarded to avoid an infinite retry loop |

---

## How it works

On startup the library scans all Spring beans in the base package of the class annotated with `@EnablePubSubListeners`. Every method annotated with `@PubSubListener` gets its own `Subscriber`, started as part of the normal Spring lifecycle (`SmartLifecycle`). Parameter resolvers are compiled once at startup, not on every message.

---

## License

Apache 2.0
