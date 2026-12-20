---
name: spring-module
description: Crea un modulo di dominio Spring Boot in src/backend (controller, service, repository, documento MongoDB, DTO record, test). Usala quando serve una nuova risorsa API.
argument-hint: <nome-risorsa>
---

# Nuovo modulo Spring Boot

Risorsa: $ARGUMENTS

1. Crea il package `com.mypersonalchef.<risorsa>` in `src/backend/src/main/java`.
2. Documento `@Document` e `MongoRepository` (chiedi a `mongodb-data` per indici e relazioni non banali).
3. DTO come `record` in `dto/` (`CreateXxxRequest`, `UpdateXxxRequest`, `XxxResponse`) con Bean Validation.
4. `XxxService` con la logica e i controlli di proprietà; `XxxController` con `@RestController`, `@Valid` e `@PreAuthorize` per i ruoli.
5. Annotazioni springdoc (`@Operation`, `@ApiResponse`) sugli endpoint.
6. Test: unit del service (JUnit 5 + Mockito), `@WebMvcTest` del controller, integrazione con Testcontainers MongoDB.
7. Esegui `./mvnw verify` in `src/backend`.
