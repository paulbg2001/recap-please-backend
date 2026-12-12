# Recap, Please! — backend

Spring Boot 4.2, Java 25, PostgreSQL 17. Pornit din prototip (potrivirea poze → concerte).

PostgreSQL 17 instalat local (fără Docker). O singură dată, creezi baza și utilizatorul `recap`:

```bash
psql -U postgres -h localhost -f db-setup.sql
```

Apoi:

```bash
./mvnw spring-boot:run
curl -s localhost:8080/api/lineup
```

Alt Postgres sau altă parolă: setează `DB_URL`, `DB_USER`, `DB_PASSWORD`. Fără Postgres deloc: `./mvnw spring-boot:run -Dspring-boot.run.profiles=h2`. Teste: `./mvnw test`.

Pornește doar pe `127.0.0.1`. Pentru test pe telefon în aceeași rețea: `SERVER_ADDRESS=0.0.0.0`.

Variabile de mediu (producție): `SERVER_ADDRESS=0.0.0.0`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `ADMIN_TOKEN`, `WEB_ORIGIN`, `PORT`, `BACKEND_URL` și `WEB_URL` (adresele publice, pentru linkul de share).

Task-urile și regulile: [`tasks/`](tasks/README.md). Pentru agent: [`CLAUDE.md`](CLAUDE.md).
