# 🏗️ Architettura di Sistema

Architettura a layer sotto `com.apexflow`: `controller` → `service` → `repository` → `model`. Dipendenze solo via costruttore, mai `@Autowired` sui campi.

```mermaid
flowchart LR
    UI[Dashboard Angular<br/>PrimeNG] -->|HTTP /api/*| F[RequestLoggingFilter]
    F --> SEC[SecurityConfig<br/>JWT, ruoli, CORS]
    SEC --> CTRL[Controller]
    CTRL --> SVC[Service]
    SVC --> QFP[QueryFilterParser]
    SVC --> REPO[Repository JPA]
    REPO --> DB[(PostgreSQL)]
    SCH[SubscriptionScheduler<br/>cron 01:00] --> REPO
    INIT[DataInitializer<br/>seed-db.json] --> REPO
    CTRL -.eccezioni.-> GEH[GlobalExceptionHandler]
```

## Layer e responsabilità

| Package | Responsabilità |
|---|---|
| `controller` | Mappa le rotte REST, imposta `X-Total-Count` e gli status HTTP (`200`, `201`, `204`, `404`). |
| `service` | Logica di dominio. `@Transactional(readOnly = true)` a livello di classe, `@Transactional` sui metodi che scrivono. |
| `repository` | `JpaRepository` + `JpaSpecificationExecutor` per i filtri dinamici. |
| `model` | Entità JPA: `Customer`, `Order`, `OrderItem`, `Product`, `User`, `CustomerStats`. |
| `util` | `QueryFilterParser`: parametri HTTP → `Pageable` e `Specification`. |
| `config` | `SecurityConfig`, `JwtConfig`, `RequestLoggingFilter`, `DataInitializer`. |
| `scheduler` | `SubscriptionScheduler`: scadenza notturna degli abbonamenti. |
| `exception` | `GlobalExceptionHandler` e il record `ApiError`. |

## Middleware

- **CORS** (`SecurityConfig`): origini da `APEXFLOW_CORS_ORIGINS` (default `http://localhost:4200`), metodi `GET, POST, PUT, PATCH, DELETE, OPTIONS`, header esposti `X-Total-Count` e `Authorization`, così PrimeNG legge il totale per la paginazione.
- **Sicurezza**: OAuth2 Resource Server che verifica il JWT HS256 a ogni richiesta, sessione `STATELESS`, ruoli dal claim `role` (`ROLE_ADMIN`, `ROLE_USER`), `@PreAuthorize` sui profili utente. CSRF resta disabilitato perché il token viaggia nell'header `Authorization`, non in un cookie. Permessi in [Utenti](api/users.md#permessi).
- **Logging** (`RequestLoggingFilter`): una riga per richiesta.

```java
// src/main/java/com/apexflow/config/RequestLoggingFilter.java
log.info("req method={} uri={} status={} durationMs={}",
        request.getMethod(), request.getRequestURI(), response.getStatus(), duration);
```

!!! note "Limite noto"
    Il token dura 2 ore e non si può revocare prima della scadenza: non c'è refresh token né lista di revoca. Per una demo basta; con utenti reali servirebbero token brevi più refresh token.
