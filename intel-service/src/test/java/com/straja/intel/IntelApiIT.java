package com.straja.intel;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mysql.MySQLContainer;

/** The skeleton starts, migrates its schema and enforces JWT security. */
@SpringBootTest
@AutoConfigureMockMvc
class IntelApiIT {

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    static {
        MYSQL.start();
    }

    @Autowired
    MockMvc mvc;

    @Test
    void statusRequiresAuthenticationAndTheViewerRole() throws Exception {
        mvc.perform(get("/api/intel/status")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/intel/status").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(get("/api/intel/status").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lookupsAvailable").value(false));
    }

    @Test
    void internalPathsAreClosedAndHealthIsOpen() throws Exception {
        mvc.perform(get("/internal/intel/ip/192.0.2.1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
