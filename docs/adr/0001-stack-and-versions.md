# ADR 0001: Stack and versions

- **Status:** accepted
- **Date:** 2026-11-13

## Context
Phase 1 needs a stack that is current, mutually compatible and long-lived.

## Decision
- Java 21, Spring Boot **4.1.1**, Spring Cloud **2025.1.3** (Oakwood; supports Boot 4.1 from 2025.1.2),
  Spring Cloud Gateway 5.0 (WebFlux server), Keycloak **26.8.1**, MySQL 8.4 LTS, Redis 8.
- springdoc-openapi 3.1.1, Resilience4j 2.3 (managed by the Spring Cloud BOM), Testcontainers 2.0.5 (managed by
  Boot), WireMock 3.13.2 standalone (4.x is still beta), Maven 3.9.16 through the wrapper (checksum pinned).
- Versions were checked against Maven Central metadata and spring.io on 2026-10-14, not assumed.

## Consequences
- Boot 4 brings modular starters (`spring-boot-starter-webmvc`, `-security-oauth2-resource-server`, per-technology
  test starters), Jackson 3 and Spring Data 4 package moves (`org.springframework.data.core`).
- Milestones (Boot 4.2, Cloud 2026.0) are not used.
