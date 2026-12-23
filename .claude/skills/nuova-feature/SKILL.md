---
name: nuova-feature
description: Pianifica e implementa una nuova funzionalità end-to-end coordinando i sottoagenti (architetto, mongodb-data, springboot-backend, designer-layout, angular-frontend, test-engineer, reviewer). Usala quando si chiede di aggiungere una funzionalità all'app.
argument-hint: <descrizione della funzionalità>
---

# Nuova funzionalità

Funzionalità richiesta: $ARGUMENTS

1. **Piano**: delega al sottoagente `architetto`. Mostra il piano all'utente e attendi conferma se ci sono scelte ambigue o domande aperte.
2. **Dati**: se la feature tocca collezioni o query, delega a `mongodb-data`.
3. **Backend**: delega a `springboot-backend` passando il contratto API del piano.
4. **Contratto**: applica la skill `api-contract` per allineare DTO e modelli del frontend.
5. **Layout**: se l'utente ha fornito link Figma per la UI della feature, delega a `designer-layout` uno per volta (uno per schermata). Mostra all'utente la specifica e il link al nodo Figma. Senza link Figma salta questo passo. Se la UI richiede un layout ma manca il link, chiedilo.
6. **Frontend**: delega a `angular-frontend` passando il contratto API e, se presente, la specifica di `designer-layout`.
   I passi 3 e 6 possono procedere in parallelo solo se il contratto API è già fissato.
7. **Test**: delega a `test-engineer`; ripeti i passi precedenti finché i test non passano.
8. **Review**: delega a `code-reviewer`; se la feature tocca auth, pagamenti o dati personali, anche a `security-reviewer`. Correggi i punti bloccanti.
9. **Chiusura**: usa la skill `commit-pr` e riassumi in italiano cosa è stato fatto.
