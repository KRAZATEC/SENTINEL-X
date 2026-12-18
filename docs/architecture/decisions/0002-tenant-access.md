# 0002 | Session and tenant authorization

Keep identity global, roles organization-specific and project visibility explicit. Spring Security verifies HS256 JWTs and checks session revocation on each request. Authorization reads indexed membership and grant data. Spring Data JPA manages credentials. Parameterized JDBC handles composite access checks and transactional writes in the same Spring transaction manager.

Access tokens expire after ten minutes. Opaque refresh tokens rotate within a fixed seven-day session. Retain SHA-256 digests of consumed tokens to detect replay and revoke the session. BCrypt cost is 12. Redis limits login attempts to five per account in a ten-minute window, resetting after success. Nginx shares one immediate source address for the combined login and registration throttle.

Flyway maintains sentinel_core separately from public. Hibernate validates the identity mapping. The audit trigger blocks ordinary changes and truncation. Database owners can change triggers. Use separate application and migration roles and export audit records to independent storage for production.
