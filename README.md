# SmartCart Order Service

## Project Overview

The SmartCart Order Service is a microservice in the SmartCart AI e-commerce platform. It is intended to manage the order lifecycle. The project currently includes the initial Order persistence model and a read-only order lookup endpoint; checkout orchestration and the rest of the order lifecycle are not implemented.

## Responsibilities

The service is intended to support:

- Order creation and lifecycle management.
- Checkout orchestration.
- Coordination with the Cart, Product, and Inventory services.
- Order status management.
- Persistence of order information and product price snapshots.
- Event-driven communication through Apache Kafka.

These are planned service responsibilities, not implemented features.

## Technology Stack

- Java 21
- Spring Boot 4.2.0
- Maven, with the Maven Wrapper
- Spring WebMVC
- Spring Data JPA and Hibernate
- PostgreSQL
- Flyway database migrations
- Spring Boot Actuator
- Spring Validation
- JUnit 5 and Mockito test support
- Testcontainers for PostgreSQL-backed persistence tests

Kafka, Spring Security, Lombok, and MapStruct are not currently dependencies.

## Architecture

The Order Service is part of SmartCart AI's microservices architecture. Services are intended to coordinate through REST and asynchronous events. This service currently exposes a single order lookup endpoint; Kafka-based communication and service integrations are not implemented yet.

## Available API

- `GET /api/v1/orders/{orderId}` retrieves an order and its item snapshots by UUID. It returns `404 Not Found` when the order does not exist and `400 Bad Request` when the path value is not a valid UUID.

## Database

The local database configuration targets PostgreSQL:

| Setting | Value |
| --- | --- |
| Database | `smartcart_order` |
| Host | `localhost` |
| Port | `5432` |
| Username and password | Configurable through environment variables |

Flyway creates the initial `orders` and `order_items` schema using `V1__create_orders_schema.sql`. Hibernate is configured to validate the schema rather than create or update it.

## Configuration

Database connection settings can be supplied using:

| Environment variable | Purpose |
| --- | --- |
| `DB_URL` | PostgreSQL JDBC connection URL |
| `DB_USERNAME` | Database username |
| `DB_PASSWORD` | Database password |

The application configuration provides local development defaults. Set these variables when the database connection differs from the local configuration. The service listens on port `8082`; the Actuator health endpoint is enabled.

## Running Locally

Use a Java 21 JDK. From the repository root, run:

```powershell
# Compile
.\mvnw.cmd compile

# Run tests
.\mvnw.cmd test

# Start the application
.\mvnw.cmd spring-boot:run
```

On Unix-like systems, run:

```bash
# Compile
./mvnw compile

# Run tests
./mvnw test

# Start the application
./mvnw spring-boot:run
```

For normal application startup, a reachable PostgreSQL instance must be configured.

## Project Structure

Main Java packages are under `com.smartcart.order_service`:

| Package | Intended responsibility |
| --- | --- |
| `config` | Application configuration |
| `controller` | HTTP request handling |
| `dto.request` | Request data transfer objects |
| `dto.response` | Response data transfer objects |
| `entity` | Persistence entities |
| `enums` | Shared enumerated types |
| `exception` | Application exception types and handling |
| `client` | Clients for other services |
| `repository` | Persistence access |
| `service` | Application services |
| `event` | Event-related types |
| `mapper` | Mapping between application data types |

Test packages under `src/test/java/com/smartcart/order_service` are prepared for `controller`, `service`, `repository`, `client`, and `integration` tests. The existing application context test is retained. The migration directory is `src/main/resources/db/migration`.

The entity, repository, controller, service, mapper, and response DTO packages contain the initial persistence and order lookup implementation. The remaining packages are scaffolding; checkout orchestration, external service integrations, and event handling have not been added.

## Documentation

See the central [SmartCart documentation repository](https://github.com/facup200718/smartcart):

- [Architecture](https://github.com/facup200718/smartcart/blob/main/docs/architecture/architecture.md)
- [Order states](https://github.com/facup200718/smartcart/blob/main/docs/architecture/order-states.md)
- [Checkout sequence](https://github.com/facup200718/smartcart/blob/main/docs/architecture/checkout-sequence.md)
- [System context](https://github.com/facup200718/smartcart/blob/main/docs/architecture/system-context.md)
