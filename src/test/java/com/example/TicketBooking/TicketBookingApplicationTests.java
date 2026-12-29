package com.example.TicketBooking;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import com.example.TicketBooking.integration.PostgresTestSupport;

@EnabledIf("databaseAvailable")
class TicketBookingApplicationTests extends PostgresTestSupport {

	@Test
	void contextLoads() {
	}

}
