# ADR 0002 — Autenticazione con JWT e refresh token

**Stato:** accettato (dicembre 2026)

## Contesto
La SPA Angular e le API Spring Boot richiedono autenticazione per i ruoli `CLIENTE`, `CHEF` e `ADMIN`. Le API devono restare stateless e la soluzione deve poter servire in futuro anche un client mobile.

## Decisione
- **Access token:** JWT RS256 di 15 minuti (claim `sub` = id utente, `role`, `iss`, `iat`, `exp`), gestito con Spring Security OAuth2 Resource Server. Il frontend lo tiene solo in memoria (signal), mai in `localStorage`.
- **Refresh token:** opaco, casuale (256 bit), di 7 giorni, in un cookie `HttpOnly; SameSite=Strict; Path=/api/auth` (`Secure` di default, disattivabile solo in dev). In Mongo si salva solo lo SHA-256. Rotazione a ogni uso; il riuso di un token già ruotato revoca tutta la famiglia. All'avvio l'app chiama `/api/auth/refresh` per ripristinare la sessione.
- **Password:** `DelegatingPasswordEncoder` (bcrypt, costo 12); massimo 72 byte UTF-8, minimo 10 caratteri con almeno una lettera e una cifra.
- **Ruolo:** uno solo per utente. `ADMIN` non è registrabile via API (solo seed in dev).
- **Protezioni:** blocco dell'account dopo 5 tentativi falliti in 15 minuti (429), rate limit in memoria per IP su login e registrazione, hash fittizio per tempi costanti, errori RFC 9457.
- **Profili:** nessun profilo di default. `dev` va attivato esplicitamente; fuori da dev/test le chiavi JWT sono obbligatorie e Swagger/OpenAPI sono spenti.

## Alternative scartate
- **Sessione server con cookie:** richiede CSRF e uno store di sessione condiviso, e non si adatta a client non browser.
- **JWT in `localStorage`:** esposto al furto via XSS.

## Conseguenze
- Servono un endpoint di refresh e un interceptor sul frontend, la collection `refresh_tokens` con indice TTL e la gestione delle chiavi di firma come segreti.
- L'access token non è revocabile prima della scadenza (15 minuti).

## Rischi noti e rimandati
- Il blocco account risponde 429 solo per le email registrate: rivela l'esistenza dell'account e permette di bloccare account altrui.
- La registrazione risponde 409 su email già usata (enumerazione, mitigata dal rate limit).
- Email non verificata: servono SMTP e un flusso di verifica prima di pubblicare profili chef, prenotare o pagare.
- Due schede che fanno refresh insieme possono provocare il logout globale (nessuna tolleranza sul token appena ruotato).
- Rate limit in memoria (per istanza) e non adatto a un reverse proxy senza configurare `forward-headers`.
- Mancano CSP, durata massima assoluta della sessione, reset password e link all'informativa privacy nel form.
