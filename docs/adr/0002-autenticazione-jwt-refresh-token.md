# ADR 0002 — Autenticazione con JWT e refresh token

**Stato:** accettato (dicembre 2026)

## Contesto
La SPA Angular e le API Spring Boot richiedono autenticazione per i ruoli `CLIENTE`, `CHEF` e `ADMIN`. Le API devono restare stateless e la soluzione deve poter servire in futuro anche un client mobile.

## Decisione
- **Access token:** JWT RS256 di 15 minuti (claim `sub` = id utente, `role`, `iss`, `iat`, `exp`), gestito con Spring Security OAuth2 Resource Server. Il frontend lo tiene solo in memoria (signal), mai in `localStorage`.
- **Refresh token:** opaco, casuale (256 bit), di 7 giorni, in un cookie `HttpOnly; SameSite=Strict; Path=/api/auth` (`Secure` di default, disattivabile solo in dev). In Mongo si salva solo lo SHA-256. Rotazione a ogni uso; il riuso di un token già ruotato revoca tutta la famiglia. All'avvio l'app chiama `/api/auth/refresh` per ripristinare la sessione.
- **Password:** `DelegatingPasswordEncoder` (bcrypt, costo 12); massimo 72 byte UTF-8, minimo 10 caratteri con almeno una lettera e una cifra.
- **Ruolo:** uno solo per utente. `ADMIN` non è registrabile via API (solo seed in dev).
- **Protezioni:**
  - Blocco dell'account: la finestra è fissa e parte dal primo fallimento. Il tentativo viene riservato in modo atomico prima del bcrypt, quindi con richieste parallele al massimo 5 arrivano al confronto della password. Il 5° tentativo risponde 401 e blocca l'account per 15 minuti; i successivi rispondono 429, anche con la password giusta.
  - Rate limit in memoria per coppia percorso+IP (IPv6 per prefisso /64) su login e registrazione, con percorso decodificato e tetto sulle chiavi.
  - Hash fittizio per tempi costanti, errori RFC 9457.
  - Gli endpoint `/api/auth/**` ignorano l'header `Authorization`: un access token scaduto non impedisce refresh e logout.
- **Profili:** nessun profilo di default; con `COOKIE_SECURE=false` fuori da dev/test l'avvio fallisce. `dev` va attivato esplicitamente; fuori da dev/test le chiavi JWT sono obbligatorie e Swagger/OpenAPI sono spenti.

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
- Rate limit in memoria (per istanza). Dietro un reverse proxy tutti i client condividono un solo IP: usare `server.forward-headers-strategy=native` con `server.tomcat.remoteip.internal-proxies` limitato ai proxy reali (con `framework` senza proxy fidati l'header `X-Forwarded-For` diventa falsificabile) oppure limitare sul proxy.
- Mancano CSP, durata massima assoluta della sessione, reset password e link all'informativa privacy nel form.
