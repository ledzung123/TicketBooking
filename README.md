# Ticket Booking API

A REST API for browsing movies and showtimes, managing cinemas and seats, and reserving movie tickets. The project is a Spring Boot learning project focused on layered design, JPA, validation, JWT authentication, and database migrations. It does not include payments or a frontend.

## Technology

- Java 21 and Spring Boot 4.1.1
- Spring Web, Spring Data JPA, Spring Security, and Bean Validation
- PostgreSQL and Flyway
- JWT with JJWT, BCrypt password hashing
- MapStruct for entity/DTO mapping
- springdoc OpenAPI and Swagger UI

## What the API does

- Customers can register, sign in, refresh tokens, and sign out.
- Anyone can browse movies, genres, cinemas, halls, seats, and upcoming showtimes.
- Authenticated customers can create bookings, view their own bookings, and cancel them before the showtime starts.
- Admins can manage movie catalog data and view bookings. Write access to catalog endpoints requires the `ADMIN` role.

## Design

Requests pass through controllers, services, repositories, and PostgreSQL. Controllers exchange DTOs rather than exposing JPA entities. MapStruct maps entities to response DTOs. Services hold business rules and transaction boundaries. `GlobalExceptionHandler` returns `ProblemDetail` responses for application and validation errors.

A cinema has halls, each with its own seats and showtimes. Each booking connects a user to a showtime and records the seats and their prices. Flyway applies the migrations in `src/main/resources/db/migration` (V1–V4). PostgreSQL needs permission to install `btree_gist` for the constraint that prevents overlapping screenings in the same hall.

For a booking, the service checks that the showtime is in the future, every seat exists and belongs to its hall, and the seats are not already in a non-cancelled booking. It calculates the price from the showtime price and seat type (`STANDARD` = 1×, `VIP` = 1.5×, `COUPLE` = 2×), then saves the booking and its seats in one transaction. A partial unique index covers only unreleased seats on `(showtime_id, seat_id)`.

## Run locally

1. Install JDK 21 and PostgreSQL. Create an empty database named `ticket_booking_verify` (or override the JDBC URL in your local configuration file).
2. Copy `application-local.properties.example` to `application-local.properties` in the project root. Enter your PostgreSQL password and a unique JWT secret of at least 32 bytes. This local file is ignored by Git and is not packaged into the JAR.
3. Open the project in IntelliJ IDEA as a Maven project and run `TicketBookingApplication`. Set the working directory to the project root so the optional local configuration file is found. Alternatively, run `sh mvnw spring-boot:run` (PowerShell: `.\mvnw.cmd spring-boot:run`).
4. Open Swagger UI at <http://localhost:8080/swagger-ui/index.html>. The raw OpenAPI document is at <http://localhost:8080/v3/api-docs>.

`application.properties` currently activates the `dev` profile. In that profile, `DataInitializer` creates an admin account only when `app.admin.initial-password` is set in the local configuration and the admin does not already exist. The admin email is `admin@moviebooking.com`. Without that property, startup continues without creating an admin. For deployment, provide `DB_PASSWORD` and `JWT_SECRET` through environment variables instead of a local file.

## API overview

| Resource | Base path | Main operations | Access |
| --- | --- | --- | --- |
| Authentication | `/api/v1/auth` | Register, login, refresh, logout | Public except logout |
| Movies | `/api/v1/movies` | Browse, search, view, create, update, delete | Public reads; admin writes |
| Genres | `/api/v1/genres` | Browse, create, update, delete | Public reads; admin writes |
| Cinemas | `/api/v1/cinemas` | Browse, create, update, delete | Public reads; admin writes |
| Halls | `/api/v1/halls` | Browse, create, update, delete | Public reads; admin writes |
| Seats | `/api/v1/seats` | Browse, create, update, delete | Public reads; admin writes |
| Showtimes | `/api/v1/showtimes` | Browse upcoming, create, update, delete | Public reads; admin writes |
| Bookings | `/api/v1/bookings` | Create, list own, view own, cancel; admin list | Authenticated; admin for full list |

Register or log in to receive an access token and a refresh token. For protected endpoints, send `Authorization: Bearer <access_token>`. In Swagger UI, click **Authorize** and paste the access token; Swagger adds the `Bearer` prefix. Refresh tokens are stored in the database and rotated on refresh. Logout removes stored refresh tokens for the user.

## Booking rules and current limitations

- Bookings are confirmed immediately without a payment step.
- Cancellation releases seats for rebooking and preserves ticket history. A previously booked seat cannot change hall, code or type.
- Booking and showtime edits acquire a write lock on the screening. This serializes bookings for the same showtime, even for different seats. Optimistic version checks prevent two cancellations from overwriting the same booking.
- Logout revokes refresh tokens, while an already issued access token remains valid until it expires.

## Running tests

Run `sh mvnw test` on Linux or macOS, or `.\mvnw.cmd test` in PowerShell. Maven writes test results to `target/surefire-reports` and the JaCoCo report to `target/site/jacoco/index.html`.

- Service tests use Mockito. MVC tests exercise the Spring Security filter chain with mocked services.
- Start Docker before running Maven to include the PostgreSQL 16 tests. Testcontainers runs Flyway on a disposable database. Without Docker, database tests and the context smoke test are skipped unless a dedicated local test database is configured.
- For a disposable local instance, set `TICKET_TEST_PG_PORT` and `TICKET_TEST_PG_PASSWORD`. The tests connect only to `ticket_booking_test` on 127.0.0.1 as `ticket_test`. The database must support the `btree_gist` extension.
- Use a disposable database only. Some tests commit fixtures across transactions and one temporarily adds a check constraint to simulate a failed seat insert.
- Run the PostgreSQL tests alone with `.\mvnw.cmd test "-Dtest=BookingPostgresTest,AuthPostgresTest"` in PowerShell. Check that no tests were skipped. These tests cover the MockMvc booking flow, duplicate reservations, cancellation and rebooking, rollback, concurrent edits, and refresh token rotation and expiry.
