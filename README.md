# Recap, Please! — backend

Spring Boot 4.2, Java 25, PostgreSQL 17. Pornit din prototip (potrivirea poze → concerte).

PostgreSQL 17 instalat local (fără Docker). O singură dată, creezi baza și utilizatorul `recap`:

```bash
psql -U postgres -h localhost -f db-setup.sql
```

Apoi:

```bash
./mvnw spring-boot:run
token=$(curl -s -X POST localhost:8080/api/auth/guest | sed 's/.*"token":"\([^"]*\)".*/\1/')
curl -s -H "Authorization: Bearer $token" localhost:8080/api/lineup
```

## Securitate

Spring Security, cu JWT (HS256, 12 ore) trimis ca `Authorization: Bearer <token>`. Cine ce poate face stă într-un singur loc, `auth/SecurityConfig`; o rută care nu e trecută acolo e închisă.

| Cine | Cum primește token | Ce poate |
| --- | --- | --- |
| Festivalier (`FAN`) | `POST /api/auth/login` `{ username, password }` (`alex` sau `maria`, parola `demo`) sau `POST /api/auth/guest` | program, potrivire, recapurile lui |
| Organizator (`ORGANIZER`) | `POST /api/auth/login` cu `organizer` și `ORGANIZER_PASSWORD` | `/api/admin/**` |

- Fără token merg doar cele două rute de login și `/r/{id}` (linkul de share, deschis de Instagram sau WhatsApp).
- Un recap îl vede doar proprietarul, până când îi dă share. Pentru ceilalți e 404.
- Fără `ORGANIZER_PASSWORD`, parola e generată la pornire și apare în log. Fără `JWT_SECRET`, login-urile se pierd la repornire.

Alt Postgres sau altă parolă: setează `DB_URL`, `DB_USER`, `DB_PASSWORD`. Fără Postgres deloc: `./mvnw spring-boot:run -Dspring-boot.run.profiles=h2`. Teste: `./mvnw test`.

Pornește doar pe `127.0.0.1`. Pentru test pe telefon în aceeași rețea: `SERVER_ADDRESS=0.0.0.0`.

Variabile de mediu (producție): `SERVER_ADDRESS=0.0.0.0`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (minimum 32 de caractere), `ORGANIZER_PASSWORD`, `WEB_ORIGIN`, `PORT`, `BACKEND_URL` și `WEB_URL` (adresele publice, pentru linkul de share).

Task-urile și regulile: [`tasks/`](tasks/README.md). Pentru agent: [`CLAUDE.md`](CLAUDE.md).
