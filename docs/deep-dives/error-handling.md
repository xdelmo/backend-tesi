# Gestione errori (RFC 7807)

La dashboard passa ogni risposta HTTP da un `errorInterceptor`. Per leggerle senza casi speciali le serve un payload sempre uguale, qualunque sia l'eccezione.

## La scelta: un solo advice e un record

`GlobalExceptionHandler` (`@RestControllerAdvice`) intercetta queste eccezioni e restituisce sempre il record `ApiError` (`status`, `error`, `message`, `timestamp`).

| Eccezione | Status | `error` | `message` |
|---|---|---|---|
| `MethodArgumentNotValidException` | `400` | `Validation Error` | `campo: messaggio, ...` |
| `IllegalArgumentException` | `400` | `Bad Request` | messaggio del service |
| `BadCredentialsException` (login fallito) | `401` | `Unauthorized` | `Email o password non validi` |
| `AuthenticationException` | `401` | `Unauthorized` | `Autenticazione richiesta` |
| `AccessDeniedException` (`@PreAuthorize` negato) | `403` | `Forbidden` | `Operazione non consentita` |
| `OperazioneVietataException` (regole di `UserService`) | `403` | `Forbidden` | messaggio del service |
| `DataIntegrityViolationException` (es. email già registrata) | `409` | `Conflict` | messaggio fisso, senza dettagli SQL |
| `Exception` (fallback) | `500` | `Internal Server Error` | `Si è verificato un errore inatteso` |

```java
// src/main/java/com/apexflow/exception/GlobalExceptionHandler.java — fallback
@ExceptionHandler(Exception.class)
public ResponseEntity<ApiError> handleGeneric(Exception ex) {
    log.error("unexpected_error", ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ApiError.of(HttpStatus.INTERNAL_SERVER_ERROR.value(), "Internal Server Error", "Si è verificato un errore inatteso"));
}
```

Lo stack trace finisce nel log, mai nella risposta: il client non vede classi, query o dettagli interni.

I 401 e 403 decisi prima di arrivare al controller (token assente, scaduto o firmato con un altro segreto; rotta riservata agli `admin`) li produce il filtro di Spring Security: stesso status, corpo vuoto e header `WWW-Authenticate`. Gli handler `AccessDeniedException` e `AuthenticationException` stanno prima del fallback perché altrimenti un `403` lanciato da `@PreAuthorize` diventerebbe un `500`.

## Alternative scartate

- **Solo `ProblemDetail` di Spring** (`spring.mvc.problemdetails.enabled=true`, attivo per le eccezioni che l'advice non copre): il formato `type`/`title`/`detail` è diverso da `ApiError` e avrebbe dato due forme di errore da gestire.
- **`try/catch` nei controller**: duplicazione in ogni metodo e formati che divergono.
