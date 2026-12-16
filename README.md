# Booking (Web + API)

Resource booking service (rooms, desks, equipment, slots) with overlap
detection. Bookings are half-open intervals `[start, end)`, so one booking
ending at 10:00 and the next starting at 10:00 on the same resource are both
fine, while any true overlap is rejected with HTTP 409. Cancelling a booking
frees its slot.

## Run
Requires Java 21 and Maven.

```bash
mvn spring-boot:run
# listens on http://localhost:8089
```

## Web UI
Thymeleaf dashboard at `GET /`: add resources, book them with
datetime forms (interpreted as UTC, labelled as such), check
availability for a window, filter bookings by resource/status and
cancel bookings. It uses the same `BookingService` as
the REST API, so overlap rules are identical. Run
`mvn spring-boot:run`, then open http://localhost:8089/ in a
browser. Like the API, the web UI has no auth by default; data lives in
in-memory H2 unless the Postgres profile is on (see below).

## Endpoints
| Method | Path | Description |
| --- | --- | --- |
| GET | `/healthz` | Health check with counts |
| POST | `/api/resources` | Add a bookable resource (`name`, `type`) |
| GET | `/api/resources` | List resources |
| GET | `/api/resources/{id}/availability?start=...&end=...` | Check a window |
| POST | `/api/bookings` | Book (`resourceId`, `bookedBy`, `start`, `end` as ISO-8601 instants) |
| GET | `/api/bookings?resourceId=1&status=CONFIRMED` | List bookings |
| GET | `/api/bookings/{id}` | One booking |
| POST | `/api/bookings/{id}/cancel` | Cancel a booking |

```bash
curl -X POST localhost:8089/api/resources -H 'Content-Type: application/json' \
  -d '{"name":"Room A","type":"meeting-room"}'
curl -X POST localhost:8089/api/bookings -H 'Content-Type: application/json' \
  -d '{"resourceId":1,"bookedBy":"alice","start":"2027-01-01T10:00:00Z","end":"2027-01-01T11:00:00Z"}'
```

## Tests
```bash
mvn test
```

## Notes / limits
Single-instance overlap enforcement: the check and insert happen under
one lock so concurrent requests to this instance cannot double-book,
including against the Postgres profile below (default H2 data vanishes
on restart). For multiple instances, enforce the same rule in Postgres
with an exclusion constraint over a `tstzrange` (SQL in the Postgres
section), which holds even across instances. No per-user auth by
default (optional API key below) or recurring bookings; schema is
managed by Hibernate `ddl-auto=update`, not migrations.

## PostgreSQL / Supabase (optional)

Default run and `mvn test` need no database server: JPA uses in-memory
H2 (`jdbc:h2:mem:booking`), so resources and bookings vanish on restart. For persistence,
activate the `postgres` profile (`application-postgres.properties`),
which reads `SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` /
`SPRING_DATASOURCE_PASSWORD` from the environment. Schema is created/
updated by Hibernate (`JPA_DDL_AUTO=update` by default); use Flyway or
Liquibase migrations before calling this production.

Local Postgres via Docker:

```sh
docker compose up -d postgres          # postgres:16 on localhost:15438
SPRING_PROFILES_ACTIVE=postgres \
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:15438/booking \
SPRING_DATASOURCE_USERNAME=app SPRING_DATASOURCE_PASSWORD=app \
  mvn spring-boot:run                  # http://localhost:8089
```

(`app`/`app` are throwaway local-dev credentials from
`docker-compose.yml`, overridable via `POSTGRES_USER`/`POSTGRES_PASSWORD`;
see `.env.example`. Spring Boot does not load `.env` files by itself,
so export the variables or set them on your host.)

Supabase is just hosted PostgreSQL, so the same profile works; only
the connection string changes. Supabase dashboards hand out a
`DATABASE_URL` like
`postgresql://postgres.<project-ref>:<password>@aws-0-<region>.pooler.supabase.com:6543/postgres`.
This app does not parse `DATABASE_URL` directly: convert it to JDBC by
moving credentials into the username/password variables:

```sh
SPRING_PROFILES_ACTIVE=postgres \
SPRING_DATASOURCE_URL='jdbc:postgresql://aws-0-<region>.pooler.supabase.com:6543/postgres?sslmode=require&prepareThreshold=0' \
SPRING_DATASOURCE_USERNAME='postgres.<project-ref>' \
SPRING_DATASOURCE_PASSWORD='<database password from the Supabase dashboard>' \
  mvn spring-boot:run
```

Pooler notes: port 6543 is PgBouncer in transaction mode, hence
`prepareThreshold=0` (server-side prepared statements do not survive
transaction pooling) and `sslmode=require`. For the first run / schema
changes, the session pooler or direct connection
(`db.<project-ref>.supabase.co:5432`, username `postgres`) is the
safer choice; direct connections may require IPv6 or Supabase's IPv4
add-on depending on plan. A direct database connection is a trusted
backend credential and bypasses Supabase Row Level Security, so keep
it server-side only, never in a frontend or in git, and rotate it if
it ever leaks.

Multi-instance overlap safety (Postgres only, apply manually once;
needs the `btree_gist` extension). It is deliberately not auto-applied,
because the default H2 database cannot run it:

```sql
CREATE EXTENSION IF NOT EXISTS btree_gist;
ALTER TABLE bookings ADD CONSTRAINT no_overlapping_confirmed_bookings
  EXCLUDE USING gist (
    resource_id WITH =,
    tstzrange(start_at, end_at) WITH &&
  ) WHERE (status = 'CONFIRMED');
```

## Optional API-key auth / JWT

Auth is off by default. Set `API_KEY` in the environment and every
`/api/**` request must then send header `X-API-Key: <value>`
(constant-time comparison in `ApiKeyAuthFilter`; missing/wrong key
gets `401`). Unset/blank `API_KEY` disables the check, which is how
local runs and tests work with no secret in the repo. Scope is honest:
`/healthz`, the Thymeleaf dashboard and any public redirect routes are
not covered (a browser cannot attach the header), so do not expose
the dashboard publicly without real auth in front of it.

JWT is not implemented here; an API key identifies a caller, not a
user. To add user auth, add
`spring-boot-starter-oauth2-resource-server`, set
`spring.security.oauth2.resourceserver.jwt.issuer-uri` from the
environment (for Supabase Auth:
`https://<project-ref>.supabase.co/auth/v1`, which publishes JWKS for
signature validation), require a valid `Authorization: Bearer <jwt>`
on `/api/**`, and authorize on its claims (`sub`, `aud`, `exp`, role).
Never validate tokens with the Supabase `service_role` key in app
code, and never ship that key to a client.
