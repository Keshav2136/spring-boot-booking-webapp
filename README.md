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
cancel bookings. It uses the same in-memory `BookingService` as
the REST API, so overlap rules are identical. Run
`mvn spring-boot:run`, then open http://localhost:8089/ in a
browser. Like the API, the web UI has no auth or persistence (see
limits below).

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
In-memory and single-instance; the overlap check and insert happen under one
lock so concurrent requests cannot double-book. For production, persist to
PostgreSQL and enforce the same rule in the database with an exclusion
constraint over a `tstzrange`, which holds even across instances. No
authentication or recurring bookings.
