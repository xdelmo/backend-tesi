# Specifiche API: Autenticazione (`/api/auth`)

Login con email e password. Il backend restituisce un JWT firmato HS256 che il frontend manda poi a ogni chiamata nell'header `Authorization: Bearer <token>`.

---

## `POST /api/auth/login`

### Corpo della richiesta

```json
{
  "email": "admin@demo.com",
  "password": "password"
}
```

L'email viene normalizzata (spazi tolti, minuscole) prima della ricerca: `" Admin@Demo.com "` equivale a `admin@demo.com`.

### Risposta `200 OK`

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "expiresAt": "2026-12-12T12:00:00Z",
  "user": {
    "id": 1,
    "email": "admin@demo.com",
    "name": "Utente Admin",
    "role": "admin",
    "avatar": "https://primefaces.org/cdn/primeng/images/demo/avatar/amyelsner.png",
    "createdAt": "2026-02-26T10:19:35.273",
    "updatedAt": "2026-02-26T10:19:49.684"
  }
}
```

Il campo `password` non compare mai nelle risposte: è in sola scrittura.

### Contenuto del token

| Claim | Valore |
|---|---|
| `sub` | ID dell'utente, come stringa |
| `email` | Email dell'utente |
| `role` | `admin` oppure `user` |
| `iat`, `exp` | Emissione e scadenza (durata `apexflow.jwt.ttl`, di default 2 ore) |

### Errori

| Status | Quando | `message` |
|---|---|---|
| `401 Unauthorized` | Email sconosciuta oppure password sbagliata | `Email o password non validi` |

La risposta è identica nei due casi, e il servizio confronta comunque la password con un hash fittizio quando l'email non esiste: così né il testo né i tempi di risposta rivelano quali email sono registrate.

```json
{
  "status": 401,
  "error": "Unauthorized",
  "message": "Email o password non validi",
  "timestamp": "2026-12-12T10:00:00Z"
}
```

### Esempio cURL

```bash
curl -i -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@demo.com","password":"password"}'
```

## Configurazione

| Proprietà | Variabile d'ambiente | Default |
|---|---|---|
| `apexflow.jwt.secret` | `APEXFLOW_JWT_SECRET` | nessuno: obbligatoria, almeno 32 byte, altrimenti l'avvio fallisce |
| `apexflow.jwt.ttl` | - | `PT2H` |

Le password sono salvate in BCrypt. Gli utenti già presenti con password in chiaro vengono convertiti dalla migrazione `V2` (vedi [Migrazioni dello schema](../architecture/migrations.md)).
