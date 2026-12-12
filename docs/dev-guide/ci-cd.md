# 💻 Deploy & CI/CD

## Backend su Render

Render costruisce l'immagine dal `Dockerfile` a ogni push su `main` e la pubblica su [backend-tesi.onrender.com](https://backend-tesi.onrender.com/).

```dockerfile
# Dockerfile — build multi-stage
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /app
COPY . .
RUN ./mvnw clean package -DskipTests

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

Lo stage di build ha il JDK, quello finale solo il JRE: l'immagine pubblicata è più piccola. I test sono saltati (`-DskipTests`) perché nell'ambiente di build di Render non c'è PostgreSQL.

Il database e la porta arrivano dalle variabili `SPRING_DATASOURCE_*` e `PORT` configurate su Render. Servono anche `APEXFLOW_JWT_SECRET` (obbligatoria, almeno 32 byte: senza, l'avvio fallisce) e `APEXFLOW_CORS_ORIGINS` con l'origine del frontend.

## CI di verifica

`.github/workflows/ci.yml` parte su ogni pull request, su ogni push su `main` e a mano (`workflow_dispatch`):

- `changes` classifica i file toccati: se sono solo docs (`docs/`, `mkdocs.yml`, file `.md` alla radice) i test vengono saltati. Se l'elenco è vuoto o non si può calcolare, si verifica tutto.
- `test` avvia un service `postgres:16` e lancia `./mvnw -B verify` con Temurin 21 e cache Maven.
- `ci-ok` è il check obbligatorio su `main`: fallisce solo se un job è `failure` o `cancelled`, non se è `skipped`.

`concurrency` con `cancel-in-progress` annulla le esecuzioni vecchie dello stesso branch.

## Questo sito su GitHub Pages

`.github/workflows/docs.yml` parte a ogni push su `main` che tocca `docs/**`, `mkdocs.yml` o il workflow stesso: installa `mkdocs-material` ed esegue `mkdocs gh-deploy --force`, che pubblica sul branch `gh-pages`.
