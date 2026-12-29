package com.example.TicketBooking.integration;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;

import java.util.UUID;

@SpringBootTest(properties = {"spring.jpa.show-sql=false", "spring.flyway.baseline-on-migrate=false"})
@ActiveProfiles("test")
public abstract class PostgresTestSupport {
    // Optional fallback for a dedicated, disposable local database only.
    private static final String PORT = System.getenv("TICKET_TEST_PG_PORT");
    private static final String SECRET = UUID.randomUUID().toString();

    public static boolean databaseAvailable() {
        return PORT != null || DockerClientFactory.instance().isDockerAvailable();
    }

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry properties) {
        properties.add("jwt.secret", () -> SECRET);
        if (PORT == null) {
            properties.add("spring.datasource.url", () -> "jdbc:tc:postgresql:16:///ticket_booking_test");
            properties.add("spring.datasource.driver-class-name", () -> "org.testcontainers.jdbc.ContainerDatabaseDriver");
            properties.add("spring.datasource.username", () -> "test");
            properties.add("spring.datasource.password", () -> "test");
        } else {
            int port = Integer.parseInt(PORT);
            properties.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:" + port + "/ticket_booking_test");
            properties.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
            properties.add("spring.datasource.username", () -> "ticket_test");
            properties.add("spring.datasource.password", () -> System.getenv("TICKET_TEST_PG_PASSWORD"));
        }
    }
}
