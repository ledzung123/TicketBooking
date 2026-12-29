package com.example.TicketBooking.controller;

import com.example.TicketBooking.config.SecurityConfig;
import com.example.TicketBooking.security.CustomUserDetailsService;
import com.example.TicketBooking.security.JwtAccessDeniedHandler;
import com.example.TicketBooking.security.JwtAuthenticationEntryPoint;
import com.example.TicketBooking.security.JwtTokenProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static org.mockito.Mockito.mock;

// Keep the application authorization rules. SecurityMvcTest covers real token parsing.
@TestConfiguration(proxyBeanMethods = false)
@Import({SecurityConfig.class, JwtAccessDeniedHandler.class, JwtAuthenticationEntryPoint.class})
class MvcSecurityConfig {
    @Bean
    JwtTokenProvider jwtTokenProvider() {
        return mock(JwtTokenProvider.class);
    }

    @Bean
    CustomUserDetailsService userDetailsService() {
        return mock(CustomUserDetailsService.class);
    }
}
