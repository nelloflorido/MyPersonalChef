---
name: api-contract
description: Allinea il contratto API tra backend Spring Boot (spec OpenAPI di springdoc) e frontend Angular (modelli e servizi HTTP). Usala dopo ogni modifica a endpoint o DTO.
---

# Allineamento contratto API

Il backend è la fonte di verità: la spec OpenAPI esposta da springdoc su `/v3/api-docs`.

1. Avvia il backend (`./mvnw spring-boot:run` in `src/backend`) o usa la spec salvata in `docs/api/openapi.json`, se presente.
2. Rigenera i modelli TypeScript del frontend dalla spec (es. `openapi-generator-cli` con generatore `typescript-angular`, o `openapi-typescript`) nella cartella `src/frontend/src/app/core/api/`. Non modificare a mano i file generati.
3. Verifica che i servizi Angular usino path, metodi e campi corretti, e gestiscano gli errori `ProblemDetail` (400, 401, 403, 404, 409).
4. Se il backend contraddice il piano dell'architetto, segnalalo invece di adattare.
5. Riporta in italiano le differenze trovate e corrette.
