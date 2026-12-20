---
name: nuova-feature
description: Pianifica e implementa una nuova funzionalità end-to-end coordinando i sottoagenti (architetto, mongodb-data, springboot-backend, angular-frontend, test-engineer, reviewer). Usala quando si chiede di aggiungere una funzionalità all'app.
argument-hint: <descrizione della funzionalità>
---

# Nuova funzionalità

Funzionalità richiesta: $ARGUMENTS

1. **Piano**: delega al sottoagente `architetto`. Mostra il piano all'utente e attendi conferma se ci sono scelte ambigue o domande aperte.
2. **Dati**: se la feature tocca collezioni o query, delega a `mongodb-data`.
3. **Backend**: delega a `springboot-backend` passando il contratto API del piano.
4. **Contratto**: applica la skill `api-contract` per allineare DTO e modelli del frontend.
5. **Frontend**: delega a `angular-frontend`.
   I passi 3 e 5 possono procedere in parallelo solo se il contratto API è già fissato.
6. **Test**: delega a `test-engineer`; ripeti i passi precedenti finché i test non passano.
7. **Review**: delega a `code-reviewer`; se la feature tocca auth, pagamenti o dati personali, anche a `security-reviewer`. Correggi i punti bloccanti.
8. **Chiusura**: usa la skill `commit-pr` e riassumi in italiano cosa è stato fatto.
