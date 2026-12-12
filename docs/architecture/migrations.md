# Schema versionato con Flyway

Lo schema del database lo gestisce Flyway, non Hibernate. Hibernate parte con `spring.jpa.hibernate.ddl-auto=validate`: controlla che le entità corrispondano alle tabelle e, se non corrispondono, l'avvio fallisce invece di modificare lo schema da solo.

## Migrazioni

Le migrazioni stanno in `src/main/resources/db/migration/` e Flyway le applica in ordine all'avvio, prima di `DataInitializer`.

| Versione | File | Cosa fa |
|----------|------|---------|
| 1 | `V1__schema_iniziale.sql` | Le sei tabelle (`customers`, `customer_stats`, `orders`, `order_items`, `products`, `users`) come le creava Hibernate |
| 2 | `V2__password_bcrypt.sql` | Abilita `pgcrypto`, converte in BCrypt le password ancora in chiaro, normalizza le email (minuscole, senza spazi) e aggiunge il vincolo `uk_users_email UNIQUE (email)` |

## Database già esistenti

Il database su Render è nato con `ddl-auto=update`, quindi ha già le tabelle ma non la tabella `flyway_schema_history`. Con `spring.flyway.baseline-on-migrate=true` e `spring.flyway.baseline-version=1`, al primo avvio Flyway segna lo schema esistente come versione 1 senza rieseguire `V1` e applica solo le migrazioni successive. Nel log compaiono:

```
Successfully baselined schema with version: 1
Migrating schema "public" to version "2 - password bcrypt"
```

Per questo il vincolo unico sull'email sta in `V2` e non in `V1`: su un database esistente `V1` non viene eseguita.

`FlywayBaselineTest` riproduce questo caso: crea un database separato con lo schema di `V1`, senza storia Flyway e con una password in chiaro, poi esegue Flyway con la baseline e verifica la storia `1` (BASELINE) e `2`, l'hash BCrypt, l'email normalizzata e il vincolo `uk_users_email`.

Prima del primo deploy conviene cercare le email che diventano duplicate dopo la normalizzazione, perché `V2` fallirebbe e bloccherebbe l'avvio:

```sql
select lower(trim(email)), count(*) from users group by 1 having count(*) > 1;
```

Un database vuoto (sviluppo locale, CI) esegue invece `V1` e `V2` in ordine.

## Aggiungere una migrazione

1. Crea `src/main/resources/db/migration/V<n>__<descrizione>.sql` con il numero successivo all'ultimo.
2. Aggiorna l'entità JPA nello stesso commit: con `validate` un disallineamento blocca l'avvio, e i test lo segnalano.
3. Non modificare una migrazione già applicata in produzione: Flyway ne controlla il checksum e rifiuta l'avvio. Per correggere, scrivi una nuova migrazione.
