---
name: nestjs-module
description: Crea un modulo di dominio NestJS in src/backend (module, controller, service, DTO, schema Mongoose, test). Usala quando serve una nuova risorsa API.
argument-hint: <nome-risorsa>
---

# Nuovo modulo NestJS

Risorsa: $ARGUMENTS

1. In `src/backend` esegui `npx nest generate resource <nome>` scegliendo REST API.
2. Crea lo schema Mongoose in `schemas/` (chiedi a `mongodb-data` per indici e relazioni non banali) e registralo con `MongooseModule.forFeature`.
3. DTO con `class-validator` e decoratori `@nestjs/swagger`; usa `PartialType` per l'update.
4. Proteggi gli endpoint con le guard JWT e di ruolo; verifica la proprietà della risorsa nel service.
5. Scrivi unit test del service ed e2e test dell'endpoint.
6. Esegui `npm run lint` e `npm test`.
