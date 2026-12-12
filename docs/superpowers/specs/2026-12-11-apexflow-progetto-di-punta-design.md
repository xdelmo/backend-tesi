# ApexFlow progetto di punta: design

Data: 2026-12-11. Riguarda due repo: `xdelmo/backend-tesi` (Spring Boot) e `xdelmo/dashboard-tesi` (Angular), più il case study nel portfolio `xdelmo/Portfolio-minimal`.

## Intento

ApexFlow è già il case study principale del portfolio (prima card della home). Il portfolio promette: *"Costruisco interfacce Angular che restano veloci quando i dati diventano tanti"* e *"Una tabella con migliaia di righe deve sembrare una con dieci"*. Oggi ApexFlow non lo dimostra e in parte lo smentisce. Obiettivo: farne la prova dal vivo di quella frase e di un sistema "con i vincoli di un sistema in produzione", per ottenere più colloqui da Frontend Engineer meglio retribuiti.

Scadenza: la ricerca di lavoro parte a gennaio 2027 (contratto attuale fino a marzo 2027). Le tappe 0-2 devono essere online entro il 31 dicembre 2026.

## Stato di partenza (verificato nel codice)

- Login del frontend: `GET /users?email=…&password=…` (password in query string), confronto lato client, token finto in `localStorage`. La password è salvata in chiaro nel modello `User`.
- Backend: `SecurityConfig` con `anyRequest().permitAll()` e CSRF disabilitato; ruoli applicati solo dai guard Angular.
- Schema DB da `spring.jpa.hibernate.ddl-auto=update`, nessuna migrazione; seed da `data/seed-db.json` con pochi record.
- Demo pubblica su Vercel con mock `json-server` (`api/index.js`, `db.json`); backend su Render free tier, mai usato dalla demo.
- Frontend Angular 19 + PrimeNG 19, coverage unitaria 100% (Karma/Jasmine), repo privata, nessuna CI; `devel` locale era indietro con modifiche non salvate, scartate su richiesta dell'utente il 2026-12-12.
- Backend: 11 file di test, CI solo per i docs MkDocs.

## Obiettivi

1. Un recruiter apre il link dal portfolio, entra con un clic e vede tabelle con centinaia di migliaia di righe che rispondono subito.
2. Un tech lead che apre il codice trova autenticazione e autorizzazione applicate dal server, schema versionato, CI verde.
3. Il case study del portfolio riporta numeri misurati, non aggettivi.

## Non obiettivi

- Utenti o clienti reali, multi-tenancy, billing.
- OIDC/SSO, microservizi, Kubernetes.
- Cambiare il titolo del portfolio in "full-stack": resta Frontend Engineer.

## Anti-obiettivi (fallimento anche se funziona)

- A gennaio la demo pubblica è ancora sul mock o ha ancora dieci clienti.
- Sei filoni al 70% e nessuno finito il 31 dicembre.
- Numeri nel case study non misurati o non riproducibili.
- Una demo lenta o spenta al primo accesso (cold start).

## Approcci considerati

1. **Prima la prova sui dati** — VPS, dati in volume, auth reale, CI entro gennaio; Angular 22 ed E2E durante le candidature. Scelto.
2. Prima sicurezza e pulizia — codice impeccabile ma demo sul mock nel periodo di massima visibilità.
3. Tutto in parallelo — alto rischio di nulla di finito in tre settimane.

Scartato anche: Vercel + PostgreSQL gestito (Neon) + Render a pagamento, tre servizi da tenere allineati.

L'utente ha scelto: tutto va migliorato, organizzato in tappe; l'ordine segue l'approccio 1.

## Decisioni dell'utente

- Ruolo: il portfolio resta Frontend Engineer; ApexFlow è la prova di frontend enterprise con backend credibile.
- Hosting: VPS Hostinger da acquistare (KVM 1: 1 vCPU, 4 GB RAM, 50 GB NVMe è sufficiente).
- Account demo protetti dal server, il resto dei dati libero (reset notturno).
- VPS acquistato entro il 14 dicembre.
- Reverse proxy Nginx, lo stesso usato al lavoro.
- Tutto il perimetro (sicurezza, dati, CI, upgrade, E2E, osservabilità) va fatto, a tappe.

## Tappe

### Tappa 0: fondamenta (entro 14 dicembre)
- `dashboard-tesi`: modifiche locali scartate e `devel` allineato a `origin/devel` (fatto il 2026-12-12); resta da allineare `main` a `devel`.
- CI di verifica su entrambe le repo (lint, test, build; `concurrency` con `cancel-in-progress`, `workflow_dispatch`, job `ci-ok`) secondo le regole condivise.
- Acquisto VPS (lo fa l'utente, che fornisce accesso SSH con chiave e crea il record DNS), Docker + Docker Compose, Nginx con HTTPS Let’s Encrypt (certbot, rinnovo automatico) su `apexflow.emanueledelmonte.it` (DNS del dominio del portfolio).

### Tappa 1: credibilità del backend (entro 21 dicembre)
- `POST /api/auth/login` con password BCrypt; JWT firmato (segreto da variabile d'ambiente), scadenza breve.
- Spring Security con filtro JWT, `anyRequest().authenticated()`, ruoli `ADMIN`/`USER` applicati sugli endpoint (gestione utenti ed esportazione solo ADMIN; profilo solo proprietario o ADMIN).
- I due account demo (`admin@demo.com`, `user@demo.com`) sono protetti dal server: non si possono cancellare, cambiare di ruolo né cambiare password (403). Tutto il resto della demo resta modificabile. Credenziali demo pubbliche come oggi.
- Nessuna password nelle risposte JSON; nessun endpoint che filtri per password.
- Flyway al posto di `ddl-auto=update` (`validate`), con migrazione iniziale dallo schema attuale.
- Frontend: `AuthService` usa il nuovo endpoint e salva il JWT vero; i guard restano come UX, non come sicurezza. Il pulsante "Entra come Admin/User" continua a funzionare con un clic.
- L'esportazione JSON esiste già nel frontend (`setting-list.component.ts`, area Impostazioni): resta solo ADMIN e deve funzionare contro il backend vero; con 500.000 ordini va resa sostenibile (streaming o esportazione limitata), scelta del builder.
- Test: controller e security per i casi 401/403 sugli endpoint protetti.

### Tappa 2: la prova sui dati (entro 31 dicembre)
- Generatore di dati realistici e deterministico (seed fisso) caricato con `COPY` o batch insert: ordine di grandezza 5.000 clienti, 500 prodotti, 500.000 ordini con item, distribuiti su più anni.
- Indici sulle colonne di filtro e ordinamento usate dalle tabelle (`QueryFilterParser`); verifica con `EXPLAIN ANALYZE` delle query più pesanti (lista ordini con `customer.name_like`, ordinamento per `customerStats.totalRevenue`, statistiche mensili).
- Budget: p95 lato server sotto 200 ms per lista ordini (con `customer.name_like`), lista clienti ordinata per fatturato e statistiche mensili, misurato su KVM 1 con JVM, PostgreSQL e Nginx insieme. Se non si regge, si sceglie tra `pg_trgm`, conteggi stimati o paginazione a cursore in base alle misure.
- Misura riproducibile della latenza delle API sul VPS (p50/p95 per le query principali, script nel repo) e del tempo percepito in UI.
- Frontend in produzione servito da Nginx sul VPS, che fa da reverse proxy verso `/api`: niente CORS, niente mock.
- Reset notturno dei dati demo (i visitatori possono modificarli).
- Repo `dashboard-tesi` pubblica (prima: controllo della storia per segreti e dati personali).
- Case study del portfolio aggiornato in IT ed EN (`~/development/Portfolio-minimal`, testi in `src/app/content/content.{it,en}.ts`, PR sulla sua repo con le sue regole) con architettura nuova e numeri misurati; link alla demo nuova.
- Spegnere demo Vercel e servizio Render dopo il passaggio.

### Tappa 3: allineamento frontend (gennaio, durante le candidature)
- Upgrade Angular 19 → 22 e PrimeNG alla versione compatibile; Signals dove oggi ci sono pattern legacy.
- Test E2E Playwright dei flussi principali (login demo, tabella ordini con filtro, creazione ordine, 403 per USER sull'area admin) con axe.
- Testcontainers per i test di integrazione del backend su PostgreSQL vero.

### Tappa 4: rifinitura (febbraio)
- OpenAPI generata dal backend e pubblicata nei docs.
- Osservabilità leggera: Actuator health/metrics, log strutturati, pagina di stato con uptime e latenza.
- ADR per le scelte principali (JWT, Flyway, VPS, strategia di paginazione).
- Passata di accessibilità WCAG 2.2 AA sulla dashboard.

## Mie scelte (correggibili)

- Il design vive in `backend-tesi` perché lì ci sono già i docs `superpowers`; le modifiche al frontend sono nella sua repo.
- Sottodominio `apexflow.emanueledelmonte.it`.
- Volume dati indicativo (500.000 ordini): si regola in base a quanto regge KVM 1 e alle misure.
- Reset notturno dei dati demo via job sul VPS.
- JWT stateless in `localStorage` come oggi, per non riscrivere il frontend; cookie HttpOnly valutabili in tappa 4.

## Branch base

- `backend-tesi`: PR su `main`.
- `dashboard-tesi`: PR su `devel`, poi `devel` → `main` (il deploy parte da `main`).

## Lasciato al builder

- Struttura del `docker-compose.yml`, backup del database, gestione dei segreti sul VPS.
- Scelta tra paginazione a offset con `COUNT` ottimizzato e alternative, guidata dalle misure.
- Strumento per la misura delle latenze.
- Suddivisione di ogni tappa in issue e PR (prima la issue, poi la PR con `Closes #N`).
