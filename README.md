# booking-api

REST API for managing appointments between customers and professionals. It validates input, prevents double-booking a professional and returns a consistent JSON error body. Built with Spring Boot, JPA and PostgreSQL, with the schema versioned by Flyway.

## Quick start

```bash
docker compose up -d      # PostgreSQL on localhost:5433
./mvnw spring-boot:run    # API on http://localhost:8080
```

On Windows use `mvnw.cmd spring-boot:run`. Flyway creates the schema on startup.

## Stack

| Area | Choice |
|------|--------|
| Language | Java 21 |
| Framework | Spring Boot 4.1.1 (`spring-boot-starter-webmvc`) |
| Persistence | Spring Data JPA, PostgreSQL (`postgres:18` in Docker) |
| Migrations | Flyway (`ddl-auto: validate`, Hibernate never changes the schema) |
| Validation | Jakarta Bean Validation (`spring-boot-starter-validation`) |
| Tests | JUnit, Spring test starters, Testcontainers (PostgreSQL) |

## Endpoints

All routes are under `/api`.

| Method | Path | Description | Success |
|--------|------|-------------|---------|
| GET | `/api/customers` | List customers | 200 |
| GET | `/api/customers/{id}` | Get a customer | 200 |
| POST | `/api/customers` | Create a customer | 201 + `Location` |
| PUT | `/api/customers/{id}` | Update a customer | 200 |
| DELETE | `/api/customers/{id}` | Delete a customer | 204 |
| GET | `/api/professionals` | List professionals | 200 |
| GET | `/api/professionals/{id}` | Get a professional | 200 |
| POST | `/api/professionals` | Create a professional | 201 + `Location` |
| PUT | `/api/professionals/{id}` | Update a professional | 200 |
| DELETE | `/api/professionals/{id}` | Delete a professional | 204 |
| GET | `/api/appointments` | List appointments | 200 |
| GET | `/api/appointments/{id}` | Get an appointment | 200 |
| POST | `/api/appointments` | Book an appointment | 201 + `Location` |
| POST | `/api/appointments/{id}/cancel` | Cancel an appointment | 200 |

## Business rules

| Rule | Where it lives |
|------|----------------|
| An appointment starts as `BOOKED`; the only other status is `CANCELLED`. | `Appointment`, `AppointmentStatus` |
| The end time is computed: `startTime + durationMinutes`. | `AppointmentService.create` |
| A professional cannot have two `BOOKED` appointments that overlap. Overlap means `existing.start < new.end` and `existing.end > new.start`, so back-to-back slots are allowed. | `AppointmentRepository`, `AppointmentService.create` |
| Cancelled appointments do not block a time slot. | Overlap query only checks `BOOKED` |
| Cancelling an already cancelled appointment is rejected (409). | `Appointment.cancel()` |
| Booking requires an existing customer and professional (404 otherwise). | `AppointmentService.create` |
| Customer email is unique, checked on create and update, and enforced by a DB constraint. | `CustomerService`, migration `V4` |
| The database also enforces `end_time > start_time` and foreign keys on appointments. | migration `V3` |

Request validation:

| Request | Constraints |
|---------|-------------|
| Customer | `name` required, max 100; `email` required, valid, max 255; `phone` optional, max 30 |
| Professional | `name` required, max 100; `specialty` required, max 100 |
| Appointment | `customerId`, `professionalId` required; `startTime` required and in the future; `durationMinutes` required, positive, max 480 |

## Error handling

`GlobalExceptionHandler` maps every failure to the same body (`ApiError`):

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Professional already has an appointment in that time slot",
  "path": "/api/appointments",
  "details": []
}
```

| Status | When | `details` |
|--------|------|-----------|
| 400 | Bean validation failed | One `field: message` entry per invalid field |
| 404 | Customer, professional or appointment id not found | empty |
| 409 | Business conflict (overlap, duplicate email, double cancel) | empty |
| 409 | Database integrity violation, e.g. deleting a customer that still has appointments | empty |

## Project structure

Package-by-feature under `src/main/java/com/manukpo10/booking/`:

| Package | Contents |
|---------|----------|
| `appointment` | Entity, status enum, repository, service, controller, DTOs |
| `customer` | Entity, repository, service, controller, DTOs |
| `professional` | Entity, repository, service, controller, DTOs |
| `common` | `GlobalExceptionHandler`, `ApiError`, `ConflictException`, `ResourceNotFoundException` |

Schema migrations are in `src/main/resources/db/migration` (`V1` to `V4`).

## Run locally

1. Start the database: `docker compose up -d`. `compose.yaml` runs Postgres on host port **5433** with database, user and password all set to `booking`. These are local-only development defaults.
2. Start the API with `./mvnw spring-boot:run`.

The datasource is configured in `src/main/resources/application.yaml` (`jdbc:postgresql://localhost:5433/booking`). The file does not read environment variables, so to use another database edit it or override the standard Spring properties (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`).

## Example

Create a customer, then a professional, then book an appointment with a future `startTime`:

```bash
curl -X POST http://localhost:8080/api/customers \
  -H "Content-Type: application/json" \
  -d '{"name": "Ana Perez", "email": "ana@example.com", "phone": "+5491100000000"}'

curl -X POST http://localhost:8080/api/professionals \
  -H "Content-Type: application/json" \
  -d '{"name": "Dr. Lopez", "specialty": "Dermatology"}'

curl -X POST http://localhost:8080/api/appointments \
  -H "Content-Type: application/json" \
  -d '{"customerId": 1, "professionalId": 1, "startTime": "2030-05-20T10:00:00", "durationMinutes": 30}'
```

Sending the last request again returns `409 Conflict`, because the slot is taken.

## Tests

```bash
./mvnw test
```

Docker must be running: tests that touch the database start a PostgreSQL container with Testcontainers.

| Test class | Covers |
|------------|--------|
| `AppointmentTest` | Cancel changes status; cancelling twice throws a conflict |
| `AppointmentServiceTest` | Overlapping slot is rejected; free slot is saved |
| `AppointmentRepositoryTest` | Overlap query, including back-to-back slots (touching edges do not overlap) |
| `CustomerServiceTest` | Duplicate email rejected; new email saved |
| `CustomerControllerTest` | 404 with `ApiError` body, 400 on blank name, 409 on duplicate email |
| `BookingApiApplicationTests` | Application context loads |
