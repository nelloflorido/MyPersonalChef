---
name: api-contract
description: Allinea il contratto API tra backend NestJS (DTO/Swagger) e frontend Angular (interfacce e servizi HTTP). Usala dopo ogni modifica a endpoint o DTO.
---

# Allineamento contratto API

1. Elenca gli endpoint modificati nel backend (controller e DTO in `src/backend/src/**`).
2. Per ognuno verifica nel frontend (`src/frontend/src/app/**/models` e servizi HTTP):
   - stesso path e metodo;
   - stessi campi, tipi e opzionalità di request e response;
   - gestione degli status code di errore (400, 401, 403, 404, 409).
3. Correggi il frontend per adeguarlo al backend (il backend è la fonte di verità), oppure segnala se il backend contraddice il piano dell'architetto.
4. Se esiste lo spec OpenAPI generato (`/api-json`), usalo come riferimento.
5. Riporta in italiano le differenze trovate e corrette.
