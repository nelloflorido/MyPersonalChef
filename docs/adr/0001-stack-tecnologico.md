# ADR 0001 — Stack tecnologico

**Stato**: accettato (dicembre 2026)

## Contesto
Serve uno stack per la webapp di prenotazione di chef privati. Preferenze: Angular per il frontend (anche come ripasso), Java con Spring Boot per il backend e un database NoSQL.

## Decisione
- Frontend: Angular
- Backend: Java 25 + Spring Boot 4 (Maven)
- Database: MongoDB con Spring Data MongoDB

## Alternative considerate
- NestJS (TypeScript): un solo linguaggio e struttura simile ad Angular, scartato a favore di Spring Boot per maturità dell'ecosistema (sicurezza, transazioni, pagamenti) e spendibilità professionale.

## Conseguenze
- Due linguaggi (Java e TypeScript): il contratto API passa dalla spec OpenAPI generata da springdoc, da cui si generano i modelli TypeScript del frontend.
- Le prenotazioni richiedono attenzione alla concorrenza (indici unici o transazioni MongoDB su replica set per evitare doppie prenotazioni).
