# ADR 0001 — Stack tecnologico

**Stato**: accettato (dicembre 2026)

## Contesto
Serve uno stack per la webapp di prenotazione di chef privati. Preferenze: Angular per il frontend (anche come ripasso) e un database NoSQL.

## Decisione
- Frontend: Angular
- Backend: NestJS (TypeScript)
- Database: MongoDB con Mongoose

## Motivazioni
- Un solo linguaggio (TypeScript) su frontend e backend.
- NestJS ha moduli, dependency injection e decoratori molto simili ad Angular.
- MongoDB si adatta bene a documenti come menù e profili chef; il supporto Mongoose in NestJS è maturo.

## Conseguenze
- Le prenotazioni richiedono attenzione alla concorrenza (indici unici o transazioni per evitare doppie prenotazioni).
- I DTO del backend sono la fonte di verità del contratto API.
