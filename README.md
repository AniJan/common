# common

Spring Boot starter used by every DeviceMon service. **Infrastructure only, no domain logic.** Built with Lombok (optional dependency, so it does not leak into consumers).

| Feature | Auto-configured | Opt-out / opt-in |
|---|---|---|
| Keycloak JWT resource server (roles from `realm_access.roles` → `ROLE_*`), `@EnableMethodSecurity`, `CurrentUser` controller argument | servlet web apps | define your own `SecurityFilterChain` |
| RFC 7807 error responses (`NotFoundException`, `BusinessRuleException`, 403, 409, validation) | web apps | – |
| Transactional outbox (`OutboxWriter`, `OutboxRelay` with `SKIP LOCKED`) | when a `JdbcTemplate` exists | `common.outbox.enabled=false` |
| Kafka retry with back-off → `<topic>.DLT` | when a `KafkaTemplate` exists | own `CommonErrorHandler` |
| OpenAPI bearer-JWT scheme: Swagger UI "Authorize" button on every service | when the service has springdoc | define your own `OpenAPI` bean |
| Device access read model (`DeviceProjectionStore`, `DeviceAccessSql`): organization + technician based | – | `common.device-access.enabled=true` |
| Distributed tracing: OTel bridge + OTLP exporter, trace continued through the outbox (`TraceContextCarrier`), user ids tagged on request spans, outbox polling spans suppressed | when Micrometer Tracing is present | `management.tracing.enabled=false` |

Required tables:
* outbox: see `outbox_event` (incl. `trace_parent`) in any service's `V1__init.sql`
* device access: [`src/main/resources/db/common/device_projection.sql`](src/main/resources/db/common/device_projection.sql). Copy it into the service's own Flyway migration (a library never migrates a service's schema).

Configuration:
```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: http://localhost:8180/realms/devicemon     # validated "iss"
  jwk-set-uri: http://keycloak:8080/realms/devicemon/protocol/openid-connect/certs
common.security.public-paths: [/actuator/health/**, /swagger-ui/**, ...]   # defaults shown
```
