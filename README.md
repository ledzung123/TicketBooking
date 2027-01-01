# Ticket Booking API

[Live demo](https://ledzung123.github.io/TicketBooking/) · [Swagger UI](https://ticketbooking-api-26ol.onrender.com/swagger-ui/index.html) · [Health check](https://ticketbooking-api-26ol.onrender.com/actuator/health) · [CI](https://github.com/ledzung123/TicketBooking/actions)

The demo page simulates two requests for one seat in your browser while Render starts. It checks API health for up to four minutes. Use Swagger to make real test requests. To preview the page locally, run `python -m http.server 5173 --bind 127.0.0.1 --directory docs` and open [localhost:5173](http://localhost:5173).

The demo runs on Render with Neon PostgreSQL. The first request may take a while after inactivity. Use fictional details and a unique test password. Register a customer, paste the access token into **Authorize**, then select a showtime and seats from the same hall. Cancel your booking after testing to release the seats.

A REST API for browsing movies and showtimes, managing cinemas and seats, and reserving movie tickets. The project focuses on layered design, JPA, validation, JWT authentication, and database migrations. Payments are out of scope.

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

## Quick start with Docker Desktop

In PowerShell at the repository root, run the first command once to generate a private `.env`.

```powershell
./scripts/init-demo.ps1 -Port 18080
docker compose up -d --build
docker compose ps
```

Wait for [health](http://127.0.0.1:18080/actuator/health) to report UP, then open [Swagger UI](http://127.0.0.1:18080/swagger-ui/index.html). Use synthetic data only. Register a customer, paste the raw access token into Authorize, select a showtime and query seats by hallId. POST a booking with showtimeId and seatIds, then PATCH its cancellation endpoint.

On other systems, copy `.env.example` to `.env`, set APP_PORT to 18080 and generate two independent random values (e.g. run `openssl rand -hex 32` twice). Keep the file private. Compose uses the prod profile, a private PostgreSQL 16 service and a persistent volume. Use `docker compose down` to stop without deleting data. Keep the original database password while reusing the volume.

With DEMO_ENABLED=true on a fresh demo database, DemoCatalog creates one film, a hall with 12 seats and screenings at 19:00 Vietnam time for the next seven days. It checks for missing slots on startup and daily at 00:05. No admin account is seeded. Keep this flag off for real data.

## CI and deployment

[GitHub Actions](https://github.com/ledzung123/TicketBooking/actions) runs Maven verify on Java 21, checks for skipped or absent database suites, then tests a Compose deployment before and after restarting the API. To repeat the HTTP check locally on a fresh demo, run `python scripts/smoke.py 18080` with Python 3. Each run writes a test customer and two cancelled bookings.

`render.yaml` defines a Render Blueprint for a public demo from main after successful checks. Connect a dedicated empty PostgreSQL database with btree_gist support. Set DB_URL to a JDBC URL such as `jdbc:postgresql://HOST:5432/DB?sslmode=require`, DB_USERNAME and DB_PASSWORD separately. Render generates JWT_SECRET. Verify health, Swagger and a reservation before sharing the URL. For a non-demo deployment disable DEMO_ENABLED before first startup. No public service is created just by committing this file.

## Run locally with IntelliJ

1. Install JDK 21 and PostgreSQL. Create an empty database named `ticket_booking_verify` (or override the JDBC URL in your local configuration file).
2. Copy `application-local.properties.example` to `application-local.properties` in the project root. Enter your PostgreSQL password and a unique JWT secret of at least 32 bytes. This local file is ignored by Git and is not packaged into the JAR.
3. Open the project in IntelliJ IDEA as a Maven project and run `TicketBookingApplication`. Set the working directory to the project root so the optional local configuration file is found. Alternatively, run `sh mvnw spring-boot:run` (PowerShell: `.\mvnw.cmd spring-boot:run`).
4. Open Swagger UI at <http://localhost:8080/swagger-ui/index.html>. The raw OpenAPI document is at <http://localhost:8080/v3/api-docs>.

With no explicit profile the application defaults to `dev`. Only this profile imports the local file. DataInitializer creates admin@moviebooking.com only in dev when app.admin.initial-password is configured and the admin does not exist.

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
