# ApexFlow tappe 0-1: fondamenta e credibilità del backend — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** CI su entrambe le repo, VPS pronto con Nginx e HTTPS, login vero (BCrypt + JWT) con ruoli e account demo applicati dal server, schema versionato con Flyway.

**Architecture:** Spring Security come OAuth2 Resource Server con JWT HS256 firmati e verificati dal backend stesso (Nimbus, già incluso nello starter), nessuna libreria JWT aggiuntiva. Flyway sostituisce `ddl-auto=update`. Il frontend Angular chiama `POST /api/auth/login`, salva il token vero e lo invia nell'interceptor; il mock `json-server` riceve la stessa rotta così la demo Vercel continua a funzionare fino alla tappa 2.

**Tech Stack:** Java 21, Spring Boot 4.0.1, Spring Security, `spring-boot-starter-oauth2-resource-server`, Flyway + `flyway-database-postgresql`, PostgreSQL, JUnit 5 + MockMvc + `spring-security-test`; Angular 19, Karma/Jasmine, json-server; GitHub Actions; Ubuntu VPS Hostinger KVM 1, Docker, Nginx, certbot.

**Spec:** `docs/superpowers/specs/2026-12-11-apexflow-progetto-di-punta-design.md` (stessa repo). Le tappe 2, 3 e 4 avranno piani separati.

## Global Constraints

- Nessun commento nel codice nuovo (docstring comprese); nelle sezioni modificate i commenti esistenti si eliminano.
- Ogni modifica parte da una issue GitHub nella repo giusta; la PR la cita con `Closes #N`. Merge con merge commit, mai squash/rebase.
- Prima di ogni commit: `git config user.email` deve finire in `@users.noreply.github.com`, altrimenti fermarsi e segnalarlo. Nel diff niente segreti, percorsi della home, IP del VPS.
- Backend: constructor injection (mai `@Autowired` su campi); service con `@Transactional(readOnly = true)` di classe e `@Transactional` sulle mutazioni; nomi di dominio in italiano come nel codice esistente.
- Ruoli nel DB restano le stringhe `admin` e `user`; lato Spring diventano `ROLE_ADMIN` e `ROLE_USER`.
- Account demo protetti: `admin@demo.com`, `user@demo.com` (password demo `password`, pubblica).
- Segreto JWT solo da `APEXFLOW_JWT_SECRET` (almeno 32 byte), mai nel repo; durata token `PT2H`.
- Docs aggiornati nella stessa PR: `README.md`, pagine MkDocs in `docs/` registrate in `mkdocs.yml`, `CLAUDE.md` sezione 6. Verifica: `uvx --with mkdocs-material mkdocs build --strict`.
- Workflow CI di verifica: `concurrency: group: <workflow>-${{ github.ref }}` con `cancel-in-progress: true`, `workflow_dispatch:`, nessun `paths-ignore:`, un job `changes` che classifica i file (fail-safe: lista vuota o troncata = tutto da verificare), job pesanti saltati sulle PR di soli docs, job finale `ci-ok` che fallisce solo su `failure` o `cancelled`. Valori `github.event.*` solo via `env:`.
- Script e config validi su macOS, Linux e Windows (Git Bash).

## Review Focus

1. Il token scade mentre l'utente è in dashboard: la prima risposta 401 porta a logout, redirect a `/login` e un solo toast "Sessione scaduta", senza raffica di errori. → test in Task 8.
2. Un USER manda `PATCH /api/users/{suo id}` con `"role":"admin"`: 403, ruolo invariato. → test in Task 5.
3. `@PreAuthorize` negato dentro un controller: oggi `GlobalExceptionHandler` intercetta `Exception` e restituirebbe 500; deve essere 403 (e 401 per autenticazione mancante). → test in Task 5.
4. Login con email in maiuscolo o con spazi (`" Admin@Demo.com "`): riesce; email sconosciuta e password sbagliata danno lo stesso 401 con lo stesso corpo. → test in Task 4.
5. Database esistente su Render già creato da Hibernate con password in chiaro: Flyway parte con baseline senza rieseguire lo schema e le password vengono convertite in BCrypt. → test in Task 3.

---

## Tappa 0

### Task 0: VPS con Nginx e HTTPS (manuale, con l'utente)

**Files:** nessuno nel repo in questa tappa (configurazioni di deploy nel piano della tappa 2).

- [ ] **Step 1:** L'utente acquista Hostinger VPS KVM 1 con Ubuntu 24.04 LTS, carica la propria chiave SSH pubblica e crea il record DNS `A` di `apexflow.emanueledelmonte.it` verso l'IP del VPS.
- [ ] **Step 2:** Sul VPS: utente non root con sudo, login SSH solo con chiave (`PasswordAuthentication no`, `PermitRootLogin no`), `ufw` con 22, 80, 443 aperti, `unattended-upgrades` attivo.
- [ ] **Step 3:** Installare Docker Engine + Compose plugin dal repository ufficiale Docker, Nginx e certbot (`python3-certbot-nginx`).
- [ ] **Step 4:** Server block Nginx per `apexflow.emanueledelmonte.it` con una pagina segnaposto, poi `sudo certbot --nginx -d apexflow.emanueledelmonte.it`.
- [ ] **Step 5: Verifica**

Run: `curl -s -o /dev/null -w "%{http_code}" https://apexflow.emanueledelmonte.it` → `200`
Run: `sudo certbot renew --dry-run` → `Congratulations, all simulated renewals succeeded`

### Task 1: CI del backend

**Files:**
- Create: `.github/workflows/ci.yml`

**Interfaces:**
- Produces: check obbligatorio `ci-ok` su `main`.

- [ ] **Step 1:** Creare la issue in `xdelmo/backend-tesi` ("CI di verifica: build e test su PostgreSQL") e il branch `ci/verifica` da `main`.
- [ ] **Step 2:** Scrivere `ci.yml` con trigger `pull_request`, `push` su `main`, `workflow_dispatch`; job `changes` (classifica: `docs/**`, `*.md`, `mkdocs.yml` = docs; tutto il resto = codice); job `test` (solo se codice) con service `postgres:16` (db `apexflow_db`, utente `postgres`, password `admin`, healthcheck `pg_isready`), `actions/setup-java` Temurin 21 con cache Maven, `./mvnw -B verify` con `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/apexflow_db`; job `ci-ok` con `if: always()` che fallisce solo se un job è `failure` o `cancelled`.
- [ ] **Step 3: Verifica**

Push e PR. Expected: `test` verde, `ci-ok` verde; una PR che tocca solo `README.md` mostra `test` skipped e `ci-ok` verde.

- [ ] **Step 4:** Aggiornare `docs/dev-guide/ci-cd.md` con il nuovo workflow; commit, PR con `Closes #N`, merge. Poi in Settings → Rules del repo rendere `ci-ok` obbligatorio su `main` (lo fa l'utente se l'account di Claude non ha i permessi).

### Task 2: CI del frontend e allineamento di `main`

**Files (in `xdelmo/dashboard-tesi`):**
- Create: `.github/workflows/ci.yml`

- [ ] **Step 1:** Issue in `xdelmo/dashboard-tesi`, branch `ci/verifica` da `devel`.
- [ ] **Step 2:** `ci.yml` con la stessa struttura del Task 1 (trigger su PR verso `devel` e `main`, push su entrambi); job `test`: Node 22 con cache npm su `package-lock.json`, `npm ci`, `npm run test:coverage` (ChromeHeadless preinstallato sui runner Ubuntu), `npm run build`.
- [ ] **Step 3: Verifica**: PR verde con `ci-ok`; la soglia 100% di `karma.coverage.conf.js` fa fallire il job se scende.
- [ ] **Step 4:** Aggiornare `README.md` (sezione comandi: CI) e `CLAUDE.md` del frontend; merge su `devel`, poi PR `devel` → `main` e merge, così `main` e `devel` coincidono.

---

## Tappa 1 (repo `backend-tesi`, un'unica issue "Autenticazione reale e schema versionato", branch `feat/auth-flyway` da `main`, un commit per task)

### Task 3: Flyway e password in BCrypt nello schema

**Files:**
- Modify: `pom.xml` (dipendenze `spring-boot-starter-flyway`, `org.flywaydb:flyway-database-postgresql`)
- Create: `src/main/resources/db/migration/V1__schema_iniziale.sql`
- Create: `src/main/resources/db/migration/V2__password_bcrypt.sql`
- Modify: `src/main/resources/application.properties`
- Test: `src/test/java/com/apexflow/config/FlywayMigrationTest.java`

**Interfaces:**
- Produces: tabella `users` con `email` unica e `password` sempre in formato BCrypt (`$2a$`/`$2b$`).

- [ ] **Step 1:** Generare `V1`: avviare l'app con `ddl-auto=update` su un database vuoto (container `postgres:16` locale), poi `pg_dump --schema-only --no-owner --no-privileges` e ripulire l'output fino alle sole `CREATE TABLE`, vincoli e sequenze. Aggiungere `ALTER TABLE users ADD CONSTRAINT uk_users_email UNIQUE (email);`.
- [ ] **Step 2:** Scrivere `V2`: `CREATE EXTENSION IF NOT EXISTS pgcrypto;` e `UPDATE users SET password = crypt(password, gen_salt('bf', 10)) WHERE password IS NOT NULL AND password NOT LIKE '$2%';`, più `UPDATE users SET email = lower(trim(email));`.
- [ ] **Step 3:** `application.properties`: `spring.jpa.hibernate.ddl-auto=validate`, `spring.flyway.baseline-on-migrate=true`, `spring.flyway.baseline-version=1`.
- [ ] **Step 4: Test che fallisce** — `FlywayMigrationTest` (`@SpringBootTest`, `JdbcTemplate`):

```java
@Test
void migrazioniApplicateInOrdine() {
    List<String> versioni = jdbc.queryForList(
        "select version from flyway_schema_history where success order by installed_rank", String.class);
    assertThat(versioni).contains("2");
}

@Test
void passwordInChiaroDiventaBcrypt() {
    jdbc.update("insert into users(email, password, name, role) values ('legacy@x.it', 'segreta', 'L', 'user')");
    jdbc.update("UPDATE users SET password = crypt(password, gen_salt('bf', 10)) WHERE password NOT LIKE '$2%'");
    String hash = jdbc.queryForObject("select password from users where email = 'legacy@x.it'", String.class);
    assertThat(new BCryptPasswordEncoder().matches("segreta", hash)).isTrue();
}
```

- [ ] **Step 5:** Run `./mvnw test -Dtest=FlywayMigrationTest` → FAIL prima dei file di migrazione, PASS dopo; poi `./mvnw verify` → tutto verde.
- [ ] **Step 6: Baseline su DB esistente** — verifica manuale: database con lo schema creato da Hibernate e un utente in chiaro, avvio app → nel log `Successfully baselined schema with version: 1` e `Migrating schema ... to version "2"`, password dell'utente ora `$2…`.
- [ ] **Step 7:** Docs: nuova pagina `docs/architecture/migrations.md` (Flyway, baseline, come aggiungere una migrazione) in `mkdocs.yml`; aggiornare `docs/architecture/data-seeding.md`. Commit `feat: schema versionato con Flyway e password BCrypt`.

### Task 4: Login con JWT

**Files:**
- Modify: `pom.xml` (`spring-boot-starter-oauth2-resource-server`; surefire `systemPropertyVariables` con `apexflow.jwt.secret` di test lungo 32+ byte)
- Create: `src/main/java/com/apexflow/config/JwtConfig.java`
- Create: `src/main/java/com/apexflow/controller/AuthController.java`
- Create: `src/main/java/com/apexflow/service/AuthService.java`
- Create: `src/main/java/com/apexflow/dto/LoginRequest.java`, `src/main/java/com/apexflow/dto/LoginResponse.java`
- Modify: `src/main/java/com/apexflow/model/User.java`, `src/main/java/com/apexflow/repository/UserRepository.java`, `src/main/java/com/apexflow/service/UserService.java`, `src/main/java/com/apexflow/config/DataInitializer.java`, `src/main/resources/application.properties`
- Test: `src/test/java/com/apexflow/controller/AuthControllerTest.java`

**Interfaces:**
- Consumes: `users.password` in BCrypt (Task 3).
- Produces:
  - `POST /api/auth/login`, corpo `{"email": String, "password": String}` → `200` con `LoginResponse(String token, Instant expiresAt, User user)`; credenziali errate → `401` ProblemDetail con `detail` `"Email o password non validi"`.
  - Claim JWT: `sub` = id utente come stringa, `email`, `role` (`admin`|`user`), `exp`.
  - Bean `JwtEncoder`, `JwtDecoder` (HS256), `PasswordEncoder` (`BCryptPasswordEncoder`).
  - `UserRepository.findByEmailIgnoreCase(String email): Optional<User>`.
  - Proprietà: `apexflow.jwt.secret=${APEXFLOW_JWT_SECRET}`, `apexflow.jwt.ttl=PT2H`.

- [ ] **Step 1: Test che falliscono** — `AuthControllerTest` (`@SpringBootTest @AutoConfigureMockMvc`, setup: utente `admin@demo.com` salvato con password codificata):

```java
@Test void loginCorrettoRestituisceTokenEUtenteSenzaPassword()
  // POST {"email":"admin@demo.com","password":"password"} → 200,
  // $.token non vuoto, $.expiresAt presente, $.user.email == "admin@demo.com", $.user.password non esiste
@Test void emailNormalizzata()
  // email " Admin@Demo.com " → 200
@Test void passwordErrataEUtenteSconosciutoDannoLoStesso401()
  // entrambe → 401 con $.detail == "Email o password non validi"
@Test void tokenContieneRuoloESub()
  // decodifica $.token con JwtDecoder: claim "role" == "admin", subject == id salvato
```

- [ ] **Step 2:** Run `./mvnw test -Dtest=AuthControllerTest` → FAIL (404 su `/api/auth/login`).
- [ ] **Step 3:** `JwtConfig`: legge `apexflow.jwt.secret`, se più corto di 32 byte lancia `IllegalStateException` all'avvio; `NimbusJwtEncoder(new ImmutableSecret<>(key))`, `NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256)`.
- [ ] **Step 4:** `AuthService.login(LoginRequest): LoginResponse` — normalizza email (`trim().toLowerCase(Locale.ROOT)`), `findByEmailIgnoreCase`, `passwordEncoder.matches`; su fallimento esegue comunque un `matches` contro un hash fittizio per tempi simili e lancia `BadCredentialsException`. `AuthController` mappa `BadCredentialsException` → 401 ProblemDetail.
- [ ] **Step 5:** `User.password` con `@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)`; `UserService.createUser` e `updateUser` codificano la password e normalizzano l'email; `getUsers` scarta il parametro `password` prima di `QueryFilterParser.parse`; `DataInitializer` codifica le password del seed.
- [ ] **Step 6:** Run `./mvnw test -Dtest=AuthControllerTest` → PASS. Rimuovere `testAuthLoginCompatibilityQuery` da `UserControllerTest`, aggiungere `listaUtentiNonEsponeLaPassword` (`GET /api/users` → `$[0].password` non esiste) e `filtroPerPasswordIgnorato` (`GET /api/users?password=password` → `X-Total-Count` uguale al totale).
- [ ] **Step 7:** Docs: `docs/api/auth.md` (richiesta, risposta, errori, esempio cURL) in `mkdocs.yml`; README (variabile `APEXFLOW_JWT_SECRET` obbligatoria, avvio locale). Commit `feat: login con JWT e password BCrypt`.

### Task 5: Autorizzazione applicata dal server e account demo protetti

**Files:**
- Modify: `src/main/java/com/apexflow/config/SecurityConfig.java`
- Modify: `src/main/java/com/apexflow/controller/UserController.java`, `src/main/java/com/apexflow/service/UserService.java`
- Modify: `src/main/java/com/apexflow/exception/GlobalExceptionHandler.java`
- Create: `src/main/java/com/apexflow/exception/OperazioneVietataException.java`
- Modify: tutti i test MockMvc esistenti in `src/test/java/com/apexflow/controller/` e `SecurityConfigTest.java`
- Test: `src/test/java/com/apexflow/config/AuthorizationTest.java`

**Interfaces:**
- Consumes: `JwtDecoder`, claim `role` e `sub` (Task 4).
- Produces:
  - Proprietà `apexflow.demo.protected-emails=admin@demo.com,user@demo.com`, `apexflow.cors.allowed-origins=${APEXFLOW_CORS_ORIGINS:http://localhost:4200}`.
  - Regole: `POST /api/auth/login`, `GET /`, `OPTIONS /**` pubblici; `GET /api/users`, `POST /api/users`, `DELETE /api/users/{id}` solo `ROLE_ADMIN`; `GET` e `PATCH /api/users/{id}` proprietario (`sub` == id) o `ROLE_ADMIN`; ogni altro `/api/**` autenticato.
  - `OperazioneVietataException(String messaggio)` → 403 ProblemDetail.

- [ ] **Step 1: Test che falliscono** — `AuthorizationTest`, con `jwt()` di `spring-security-test` (`.jwt(j -> j.subject("<id>").claim("role","user")).authorities(new SimpleGrantedAuthority("ROLE_USER"))`):

```java
@Test void senzaTokenRisponde401()                     // GET /api/customers → 401
@Test void tokenFirmatoMaleRisponde401()               // Authorization: Bearer <token con altro segreto> → 401
@Test void userNonVedeListaUtenti()                    // ROLE_USER GET /api/users → 403
@Test void userLeggeIlProprioProfilo()                 // ROLE_USER sub=id proprio GET /api/users/{id} → 200
@Test void userNonLeggeProfiloAltrui()                 // → 403
@Test void userNonSiPromuoveAdmin()                    // PATCH /api/users/{proprio id} {"role":"admin"} → 403, ruolo in DB ancora "user"
@Test void adminNonCancellaAccountDemo()               // DELETE /api/users/{id di admin@demo.com} → 403
@Test void adminNonCambiaRuoloOPasswordDemo()          // PATCH demo con role o password → 403
@Test void adminGestisceUtentiNonDemo()                // POST, PATCH role, DELETE di un utente creato nel test → 201, 200, 204
@Test void userUsaClientiOrdiniProdotti()              // ROLE_USER GET /api/orders → 200
```

- [ ] **Step 2:** Run `./mvnw test -Dtest=AuthorizationTest` → FAIL.
- [ ] **Step 3:** `SecurityConfig`: `oauth2ResourceServer(jwt)` con `JwtAuthenticationConverter` che mappa il claim `role` in `ROLE_` + maiuscolo; sessione `STATELESS`; regole come in Interfaces; `@EnableMethodSecurity`; CORS dalle origini in proprietà. CSRF resta disabilitato perché il token viaggia nell'header `Authorization` e non in un cookie.
- [ ] **Step 4:** `UserController`: `@PreAuthorize("hasRole('ADMIN') or #id.toString() == authentication.name")` su `GET` e `PATCH /{id}`. `UserService.updateUser(Long id, User details, boolean chiamanteAdmin)`: se non admin e `details.role` diverso da quello attuale → `OperazioneVietataException`; se l'utente è un account demo e cambiano `role`, `password` o `email` → `OperazioneVietataException`. `deleteUser` su account demo → `OperazioneVietataException`.
- [ ] **Step 5:** `GlobalExceptionHandler`: handler per `AccessDeniedException` → 403, `AuthenticationException` → 401, `OperazioneVietataException` → 403, prima del catch-all `Exception`.
- [ ] **Step 6:** Aggiornare i test esistenti: ogni richiesta MockMvc con `.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))`; `SecurityConfigTest.testCorsHeadersAndPermitAll` diventa `preflightCorsConsentito` (OPTIONS resta 200/204 senza token).
- [ ] **Step 7:** Run `./mvnw verify` → tutto verde, incluso `AuthorizationTest`.
- [ ] **Step 8:** Docs: `docs/api/users.md` (matrice permessi, account demo protetti), `docs/deep-dives/error-handling.md` (401/403), `CLAUDE.md` sezione 6 riscritta (JWT, regole, niente più `permitAll`), README. Commit `feat: ruoli applicati dal server e account demo protetti`; PR con `Closes #N`, CI verde, merge. Su Render impostare `APEXFLOW_JWT_SECRET` prima del merge (lo fa l'utente).

---

## Tappa 1 (repo `dashboard-tesi`, issue "Login reale contro il backend", branch `feat/login-jwt` da `devel`)

### Task 6: Mock json-server compatibile

**Files:**
- Modify: `server.js`

**Interfaces:**
- Produces: `POST /auth/login` nel mock (che su Vercel diventa `/api/auth/login`) con la stessa forma di `LoginResponse`: `{ token: "mock-" + id, expiresAt: ISO string tra 2 ore, user: utente senza password }`; 401 `{ detail: "Email o password non validi" }`.

- [ ] **Step 1:** Aggiungere la rotta prima di `server.use(router)`, cercando in `router.db.get('users')` per email normalizzata e password in chiaro (solo mock).
- [ ] **Step 2: Verifica**: `npm run server` e `curl -s -X POST localhost:3000/auth/login -H 'Content-Type: application/json' -d '{"email":"admin@demo.com","password":"password"}'` → JSON con `token`, `expiresAt`, `user.email`, senza `user.password`.

### Task 7: AuthService e interceptor con il token vero

**Files:**
- Modify: `src/app/core/services/auth.service.ts`, `src/app/core/services/auth.service.spec.ts`
- Modify: `src/app/core/interceptors/auth.interceptor.ts`, `src/app/core/interceptors/auth.interceptor.spec.ts`
- Modify: `src/app/core/constants/app.constants.ts`
- Create: `src/app/core/models/auth.model.ts`

**Interfaces:**
- Consumes: `POST {API_CONFIG.baseUrl}/auth/login` (Task 4 / Task 6).
- Produces:
  - `export interface LoginResponse { token: string; expiresAt: string; user: User }` in `auth.model.ts`.
  - `AuthService.login(email: string, password: string): Observable<User>` (errore HTTP propagato al componente, che già mostra il messaggio).
  - `AuthService.getToken(): string | null`.
  - Costanti: rimossi `MOCK_TOKEN_VALUE` ed `EXPIRATION_VALUE`.

- [ ] **Step 1: Test che falliscono** in `auth.service.spec.ts` (`HttpTestingController`):

```ts
it('invia POST /auth/login con email e password nel corpo', ...)       // expectOne({method:'POST', url:`${base}/auth/login`}), body {email,password}, nessun parametro in URL
it('salva token ed expiresAt restituiti dal server', ...)              // localStorage TOKEN_KEY === 'jwt-abc', EXPIRATION_KEY === Date.parse(expiresAt).toString()
it('programma il logout alla scadenza del token', ...)                 // fakeAsync, tick fino a expiresAt → isLoggedIn() false
it('non salva nulla se il server risponde 401', ...)                   // flush 401 → isLoggedIn() false, TOKEN_KEY null
```

e in `auth.interceptor.spec.ts`: `it('usa il token salvato nell\'header Authorization')` → `Bearer jwt-abc`.

- [ ] **Step 2:** Run `npm test -- --watch=false --browsers=ChromeHeadless` → FAIL.
- [ ] **Step 3:** Implementare: `login` usa `http.post<LoginResponse>`; scadenza dai dati del server; eliminati `scheduleRefresh`, `refreshSession` e il `console.log` (con un JWT non rinnovabile il rinnovo locale è falso); `initializeAuth` usa `EXPIRATION_KEY` salvato. Interceptor: `authService.getToken()`.
- [ ] **Step 4:** Run `npm run test:coverage` → PASS con coverage 100%.

### Task 8: 401 dal server porta al logout

**Files:**
- Modify: `src/app/core/interceptors/error.interceptor.ts`, `src/app/core/interceptors/error.interceptor.spec.ts`

**Interfaces:**
- Consumes: `AuthService.logout()`.

- [ ] **Step 1: Test che falliscono**:

```ts
it('su 401 di una chiamata autenticata esegue logout e mostra un solo toast "Sessione scaduta"', ...)
  // due richieste parallele rispondono 401 → logout chiamato, messageService.add chiamato una volta con summary 'Sessione scaduta'
it('su 401 di /auth/login non fa logout e lascia il messaggio al form', ...)
it('su 403 mostra "Operazione non consentita" senza logout', ...)
```

- [ ] **Step 2:** Run test → FAIL; implementare (un flag in `AuthService` evita toast doppi finché non si rientra); run `npm run test:coverage` → PASS 100%.
- [ ] **Step 3: Verifica end-to-end in locale**: backend con `APEXFLOW_JWT_SECRET` impostato e `npm run start:springboot`; "Entra come Admin" porta in dashboard; "Entra come User" e apertura di `/settings/users` portano alla dashboard e il backend risponde 403 a `GET /api/users`; nel tab Network nessuna password in URL o risposte.
- [ ] **Step 4:** Docs: README (sezione funzionalità e architettura: login JWT, mock compatibile), `CLAUDE.md` del frontend. Commit, PR verso `devel` con `Closes #N`, CI verde, merge; PR `devel` → `main`, merge (deploy Vercel con il mock aggiornato).
- [ ] **Step 5: Verifica in produzione**: `curl -s -o /dev/null -w "%{http_code}" https://dashboard-tesi.vercel.app/welcome` → `200`; login demo admin e user funzionanti sulla demo Vercel.
