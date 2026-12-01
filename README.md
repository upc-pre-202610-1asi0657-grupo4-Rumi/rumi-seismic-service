# rumi-seismic-service

Seismic Correlation service of **Rumi**, the structural monitoring platform by Kuntur Labs.

| | |
|---|---|
| Bounded context | Seismic Correlation (includes the risk index, formerly the `riskassessment` package) |
| Port | `8083` |
| Database | `seismiceventsdb` (PostgreSQL); H2 in memory with the `dev` profile |
| Messaging | RabbitMQ, subscriber |
| Gateway routes | `/api/v1/seismic-events/**`, `/api/v1/risk-indexes/**`, `/api/v1/reports/**`, `/api/v1/buildings/{buildingId}/risk-indexes/**` |
| Base package | `com.rumi.seismiccorrelation` |

## Purpose

Correlates the seismic events reported by the IGP (Instituto Geofisico del Peru) with the
structural response of each building and calculates its risk index.

- IGP integration: reads the earthquakes reported by the IGP every 60 s from its public ArcGIS service,
  behind a Resilience4j circuit breaker and time limiter (`igpFeed`), and stores them by IGP code.
- Correlation: `SeismicCorrelationApplicationService` matches the readings received from
  `rumi-monitoring-service` with the IGP events.
- Risk index: `RiskIndexCalculationService` with the Strategy pattern
  (`RiskCalculationStrategy`, `AiRiskStrategy`, `RuleBasedRiskStrategy`).

## Origin

Extracted from the modular monolith
[`rumi-backend`](https://github.com/upc-pre-202610-1asi0657-grupo4-Rumi/rumi-backend) at commit
`rumi-backend@3ab07ec` (branch `develop`), with the history of this context preserved.
The state of the monolith before the decomposition is the tag
[`monolith-baseline`](https://github.com/upc-pre-202610-1asi0657-grupo4-Rumi/rumi-backend/tree/monolith-baseline).

## Endpoints

| Verb | Path | Description | Request | Response | User story | Status |
|---|---|---|---|---|---|---|
| GET | `/api/v1/seismic-events/recent` | Latest stored earthquakes reported by the IGP, with the last sync time (dashboards) | `limit` (1–50, default 20) | 200 `{feed, lastSyncAt, stale, events}`, 400 if `limit` is out of range | US13 | Implemented |
| GET | `/api/v1/seismic-events/latest` | Latest stored event; does not call the IGP | none | 200 seismic event, 503 while nothing is stored | US13 | Implemented |
| GET | `/api/v1/seismic-events` | Stored events, newest first | `from`, `to` (ISO-8601, optional, inclusive) | 200 list of seismic events | US13 | Implemented |
| GET | `/api/v1/buildings/{buildingId}/risk-indexes/latest` | Latest risk index of a building | path UUID | 200 risk index, 404 if the building has none | US11 | Implemented |
| GET | `/api/v1/risk-indexes/{riskIndexId}/affected-zones` | Affected zones of a risk index by severity | path UUID | 200 list of zones (`[]` below MEDIUM), 404 if unknown | US12 | Implemented |

Production endpoints implemented: 5. Risk index history (US27) and reports (US23) are planned for
later sprints.

### Access (T11)

The API gateway validates the JWT (`/recent`, `/latest` and the history `GET /api/v1/seismic-events?from&to` for
administrators and residents, the rest for administrators) and sets `X-User-Id`, `X-Role` and `X-Building-Id` (the buildings of the token). The service checks
them again on every route (defence in depth), with the rules of T11, the same in every service:

| Case | Answer |
|---|---|
| No `X-User-Id`, or a malformed identity (the request did not come through the gateway) | `401` |
| The building of the path (`/buildings/{buildingId}/risk-indexes/latest`) is not in `X-Building-Id` | `403`, checked before reading the database: it does not tell whether the building exists |
| A risk index (by its id, `affected-zones`) of a building that is not in the token | `404`, as if it did not exist |
| A `RESIDENT` reading a risk index | `403`: the risk of a building is for its administrator |
| A role other than `ADMINISTRATOR` or `RESIDENT` (also for the earthquakes) | `403` |

The earthquakes reported by the IGP are public data, not data of a building: any administrator or resident reads
them.

Errors are RFC 7807 `ProblemDetail` (`application/problem+json`):

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Building 0f1e2d3c-4b5a-4968-8776-5a4b3c2d1e0f has no risk index",
  "instance": "/api/v1/buildings/0f1e2d3c-4b5a-4968-8776-5a4b3c2d1e0f/risk-indexes/latest"
}
```

Examples:

```json
// GET /api/v1/seismic-events/latest (and every event of /recent and of GET /api/v1/seismic-events)
{ "id": "3d4e5f60-7182-4a93-b4c5-d6e7f8a9b0c1", "igpCode": "2026-836", "reportNumber": 836,
  "occurredAt": "2026-11-28T02:55:34Z",
  "magnitude": { "value": 4.4, "scale": "M" },
  "epicenter": { "latitude": -18.95, "longitude": -70.52, "description": "108 km al S de Tacna, Tacna - Tacna" },
  "depthKm": 68.0, "depthClass": "Intermedio", "intensity": "II-III Tacna", "region": "OCEANO",
  "source": "IGP" }

// GET /api/v1/buildings/7a9b3c1d-2e4f-4b6a-8c0d-1e2f3a4b5c6d/risk-indexes/latest
{ "id": "c3a1e8d2-6b7f-4d09-9a21-5e8f7b6c4d3a",
  "buildingId": "7a9b3c1d-2e4f-4b6a-8c0d-1e2f3a4b5c6d",
  "correlatedEventId": "9e8d7c6b-5a49-4382-b1a0-f9e8d7c6b5a4",
  "level": "HIGH", "calculatedAt": "2026-10-06T15:32:10Z", "modelVersion": "rule-based-v1" }

// GET /api/v1/risk-indexes/c3a1e8d2-6b7f-4d09-9a21-5e8f7b6c4d3a/affected-zones
[ { "zone": "FLOOR-3-NORTH", "severityRank": 1 }, { "zone": "FLOOR-2-NORTH", "severityRank": 2 } ]
```

### Sample data (dev profile)

The dev profile loads, for the sample building `7a9b3c1d-2e4f-4b6a-8c0d-1e2f3a4b5c6d`, the data used
by the examples above: seismic event `1b2c3d4e-5f60-4718-8293-a4b5c6d7e8f9`, correlation
`9e8d7c6b-5a49-4382-b1a0-f9e8d7c6b5a4`, risk index `c3a1e8d2-6b7f-4d09-9a21-5e8f7b6c4d3a` (HIGH) and the
affected zones `FLOOR-3-NORTH` and `FLOOR-2-NORTH` (an event stored before the IGP code was kept, so its
`igpCode` is null). The fake IGP adds the 20 events of its saved answer on the first read.

| Property (dev) | Default | Effect |
|---|---|---|
| `rumi.dev.sample-data` | `true` | `false` starts with an empty database |
| `rumi.igp.fake.fail` | `false` | `true` makes the fake IGP fail: `/recent` turns `stale`; with an empty database `/latest` answers 503 |

## Integración con el IGP (ArcGIS)

Seismic reads the earthquakes reported by the IGP (CENSIS) from its public ArcGIS REST service (no API key),
stores them and serves them from its own database. Neither the browser nor the dashboards ever call the IGP.

### How it works

1. Every `rumi.igp.poll-interval` (60 s), `IgpSyncScheduler` runs `ReportedEventsSyncService`, which asks the
   port `ReportedEventsSource` (domain) for the latest reports. The next run is the retry of a failed one.
2. The adapter `IgpReportedEventsSource` calls the IGP through the circuit breaker and time limiter `igpFeed`
   (QA-05): each call has a **5 s** limit (plus connect 3 s / read 5 s timeouts on the HTTP client); when
   **50%** of the calls of the sliding window (4 calls, at least 2) fail, the circuit opens and the IGP is not
   called for **60 s**.
3. `HttpArcGisQueryOperation` sends one GET, with the User-Agent `Rumi-Seismic/1.0 (academic project)`:

   ```
   GET https://ide.igp.gob.pe/arcgis/rest/services/monitoreocensis/SismosReportados/MapServer/0/query
       ?where=fechaevento IS NOT NULL AND code IS NOT NULL
       &outFields=code,fechaevento,lat,lon,prof,ref,int_,magnitud,profundidad,departamento,reporte
       &orderByFields=fechaevento DESC&resultRecordCount=20&returnGeometry=false&f=json
   ```

   The body is decoded as UTF-8. ArcGIS answers some failures with HTTP 200 and `{"error": {...}}`: that
   counts as a failure. `exceededTransferLimit: true` only means the layer has more records than the 20 asked
   for; it is not an error.
4. The anti-corruption layer `IgpReportedEventMapper` is the only class that knows the IGP field names:

   | IGP field | Rumi | Notes |
   |---|---|---|
   | `code` | `igpCode` (`igp_code`, unique) | e.g. `2026-836`; key of idempotency |
   | `fechaevento` | `occurredAt` | epoch milliseconds, UTC |
   | `lat`, `lon` | epicenter latitude, longitude | |
   | `magnitud` | magnitude value, scale `M` | the IGP does not give the scale; the string field `mag` is not used |
   | `prof` | `depthKm` | |
   | `profundidad` | `depthClass` | `Superficial`, `Intermedio`, `Profundo` |
   | `ref` | epicenter description | |
   | `int_` | `intensity` | Mercalli as text, e.g. `II-III Tacna`; empty becomes null |
   | `departamento` | `region` | `OCEANO` at sea |
   | `reporte` | `reportNumber` | number of the report in its year |

   A record without `code`, `fechaevento`, `lat`, `lon` or `magnitud`, or with coordinates out of range, is
   left out and counted in a WARN log (the layer holds records such as magnitude 7.0/8.0 without date).
5. Idempotency by IGP code: a new code is stored; a stored code is neither duplicated nor correlated again. If
   the IGP revises a report (magnitude, reference, intensity…), the stored event is updated, keeping its id.
   An event stored before the code was kept (same time, magnitude and epicenter) gets the code. Two instances
   storing the same code at once are resolved by the unique constraint `uk_seismic_events_igp_code`.
6. A **new** event goes to the correlation (`processOfficialEvent`, see below) only if its magnitude is at least
   `rumi.correlation.min-magnitude` (**4.5**) and it occurred within `rumi.correlation.retention` (30 min):
   older events have no readings left in memory. Weaker or older events are only stored.
7. Each run updates the row `IGP-CENSIS` of `feed_sync_status` (`last_attempt_at`, `last_success_at`,
   `consecutive_failures`, `last_error`: a short reason, never a URL or a body).

### What the dashboards read

`GET /api/v1/seismic-events/recent?limit=20` (1 to 50; administrators and residents through the gateway)
answers from the database, newest first:

```json
{ "feed": "IGP-CENSIS", "lastSyncAt": "2026-11-28T17:46:10Z", "stale": false,
  "events": [ { "id": "4e5f6071-8293-4ba4-85d6-e7f8a9b0c1d2", "igpCode": "2026-838", "reportNumber": 838,
                "occurredAt": "2026-11-28T17:45:44Z", "magnitude": { "value": 4.5, "scale": "M" },
                "epicenter": { "latitude": -7.28, "longitude": -81.01,
                               "description": "128 km al O de Pimentel, Chiclayo - Lambayeque" },
                "depthKm": 24.0, "depthClass": "Superficial", "intensity": "III Pimentel",
                "region": "OCEANO", "source": "IGP" } ] }
```

While the IGP is down (QA-05) the answer is still `200` with the stored events; `lastSyncAt` is the last
successful read and `stale` turns `true` after `rumi.igp.stale-after` (3 min) without one. Before the first
successful read, `events` is `[]`, `lastSyncAt` is `null` and `stale` is `true`. The notice "informative
report, not an official alert" is shown by the frontend, translated.

### How to turn it on

The app and its tests use `fake` by default: the real answer of the IGP saved in
`src/main/resources/igp/reported-events.json` (20 events of 27–28/11/2026), read through the same mapper.
The Compose stack of `rumi-backend/deploy` uses `arcgis`.

```sh
IGP_PROVIDER=arcgis ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

| Variable | Default | Effect |
|---|---|---|
| `IGP_PROVIDER` | `fake` | `fake` (saved answer, no internet) or `arcgis` (the IGP) |
| `IGP_REPORTED_EVENTS_URL` | `https://ide.igp.gob.pe/arcgis/rest/services/monitoreocensis/SismosReportados/MapServer/0/query` | query endpoint of the layer |
| `IGP_POLL_INTERVAL` | `60s` | time between two reads of the IGP |
| `IGP_POLLING_ENABLED` | `true` | `false` stops reading the IGP (the tests turn it off) |
| `IGP_STALE_AFTER` | `3m` | when `/recent` reports `stale: true` |
| `IGP_USER_AGENT` | `Rumi-Seismic/1.0 (academic project)` | User-Agent sent to the IGP |
| `IGP_FAKE_FAIL` | `false` | with `fake`, fail like an unavailable IGP |
| `CORRELATION_MIN_MAGNITUDE` | `4.5` | smallest magnitude correlated with the readings |

No credential is needed. `rumi.igp.max-records` (20) and the timeouts are properties of `application.yml`.

**Lower the minimum magnitude for a demo:** most earthquakes in Peru are below 4.5, so a demo may not see a
correlation for days. Start Seismic with, for example, `CORRELATION_MIN_MAGNITUDE=3.0`
(`CORRELATION_MIN_MAGNITUDE=3.0 docker compose up -d rumi-seismic-service` in `rumi-backend/deploy`). A
correlation also needs readings of the building within 5 minutes after the earthquake, and the IGP report must
arrive within 30 minutes.

### How to test it

- Unit and slice tests (no internet): `IgpReportedEventMapperTest` (the saved real answer and a file of
  incomplete records), `HttpArcGisQueryOperationTest` (query, User-Agent, UTF-8, ArcGIS error with 200, read
  timeout), `IgpReportedEventsSource*Test` (circuit breaker and time limit), `ReportedEventsSyncServiceTest`
  (idempotency, revisions, correlation rule, IGP down), and a Cucumber scenario on PostgreSQL.
- The real service by hand: `curl -A "Rumi-Seismic/1.0 (academic project)" "<IGP_REPORTED_EVENTS_URL>?where=fechaevento%20IS%20NOT%20NULL&outFields=code,fechaevento,magnitud,ref&orderByFields=fechaevento%20DESC&resultRecordCount=3&returnGeometry=false&f=json"`.
- End to end through the gateway: `rumi-backend/deploy/scripts/e2e-seismic-recent.sh` (see the deploy README).

### Limits

- Each read brings the 20 latest reports. If the IGP is down long enough for more than 20 earthquakes to
  happen, the ones in between are not recovered (pending: page by `fechaevento`).
- The IGP publishes its report minutes after the earthquake; a report that arrives later than 30 minutes
  (`rumi.correlation.retention`) is stored but not correlated. A revised report does not correlate again.
- There is no distance filter: Building does not store coordinates yet (pending), so the only filter is the
  minimum magnitude.
- The IGP service is public, without SLA and without a documented rate limit: keep one read per minute, few
  fields and no geometry. Every instance of Seismic reads it (the unique code keeps the data right).
- The fake answers always with the same 20 events of November 2026.

### Databases created before this change

Hibernate (`ddl-auto: update`) adds the new columns and the table `feed_sync_status`; the unique constraint can
also be created by hand. Events stored before keep `igp_code` null.

```sql
ALTER TABLE seismic_events
    ADD COLUMN IF NOT EXISTS depth_km      double precision,
    ADD COLUMN IF NOT EXISTS igp_code      varchar(20),
    ADD COLUMN IF NOT EXISTS report_number integer,
    ADD COLUMN IF NOT EXISTS depth_class   varchar(20),
    ADD COLUMN IF NOT EXISTS intensity     varchar(100),
    ADD COLUMN IF NOT EXISTS region        varchar(50);
ALTER TABLE seismic_events ADD CONSTRAINT uk_seismic_events_igp_code UNIQUE (igp_code);
CREATE TABLE IF NOT EXISTS feed_sync_status (
    feed                 varchar(30) PRIMARY KEY,
    last_attempt_at      timestamp(6) with time zone,
    last_success_at      timestamp(6) with time zone,
    consecutive_failures integer NOT NULL,
    last_error           varchar(200)
);
```

### Seismic events in the database

- Storage follows `seismic_events` of the ER model (generated UUID id, `occurred_at`, `magnitude_value`,
  `magnitude_scale`, `epicenter_latitude`, `epicenter_longitude`, `epicenter_description`, `source = "IGP"`)
  plus the IGP report: `igp_code`, `report_number`, `depth_km`, `depth_class`, `intensity`, `region`.
- The unique constraint `uk_seismic_events_occurrence` (same `occurredAt`, magnitude and epicenter) is kept.

## Correlation and risk index

1. Every `SensorReadingRecorded` is kept in memory for 30 minutes (`rumi.correlation.retention`), up to
   `rumi.correlation.max-readings-per-building` readings per building (80 000).
   The limit is retention × peak rate: 30 min × 40 readings/s = 72 000, plus margin. A single window
   (5 min × 40/s = 12 000) is not enough, because the IGP reports an event minutes after it happens and
   its window must still be in memory then.
   **Memory cost:** about 12 MB per building at the peak rate, so ~120 MB with 10 buildings, ~600 MB with
   50 and ~2.4 GB with 200; in an earthquake every building reaches the peak at the same time. Beyond about
   50 buildings, the correlation window should be queried in TimescaleDB instead (pending).
2. A reading belongs to a seismic event when it was recorded between the event's `occurredAt` and
   `occurredAt + 5 min` (`rumi.correlation.window`). The correlation is attempted when a reading arrives
   and when a new IGP event is stored, and happens once per event and building. A new IGP event is only
   correlated if its magnitude is at least `rumi.correlation.min-magnitude` (4.5) and it occurred within the
   retention (see "Integración con el IGP (ArcGIS)").
3. The structural response of each zone is its peak vibration divided by
   `rumi.correlation.vibration-reference` (1.0), capped at 1. The building response is the highest one.
4. The strategy (`rumi.risk.strategy`: `rule-based` = `rule-based-v1`, or `ai` = `ai-placeholder-v1`)
   turns the response into a score, and the score into a level:

   | Score | Level |
   |---|---|
   | `[0.00, 0.35)` | LOW |
   | `[0.35, 0.65)` | MEDIUM |
   | `[0.65, 0.85)` | HIGH |
   | `[0.85, 1.00]` | CRITICAL |

   `RuleBasedRiskStrategy` returns 0.2, 0.5 or 0.8, so it gives LOW, MEDIUM or HIGH; CRITICAL needs a
   continuous strategy such as `AiRiskStrategy`.
5. The correlation is stored as `ANALYZED` with its risk index and model version. When the level is
   MEDIUM or higher, every zone whose own level is MEDIUM or higher becomes an affected zone, ranked
   from the highest response (rank 1).

## Events

| Event | Direction | Exchange | Routing key | Queue |
|---|---|---|---|---|
| `SensorReadingRecorded` | consumed | `rumi.structural-monitoring.events` (topic, durable) | `structural-monitoring.sensor-reading.recorded` | `rumi.seismic-correlation.sensor-reading-recorded` (durable) |

```json
{
  "eventId": "7c1f5b0e-3a52-4d0b-9f5e-2f6c1a8f4d11",
  "sensorId": "5d1c2f0e-8f4a-4a53-9a7e-0f3b1c9d7a11",
  "buildingId": "7a9b3c1d-2e4f-4b6a-8c0d-1e2f3a4b5c6d",
  "zone": "FLOOR-3-NORTH",
  "recordedAt": "2026-10-06T15:30:00Z",
  "value": 0.42
}
```

| Field | Type | Meaning |
|---|---|---|
| `eventId` | UUID | Id of the event |
| `sensorId` | UUID | Sensor that produced the reading |
| `buildingId` | UUID | Building of the sensor |
| `zone` | string, required | Zone of the reading, for example `FLOOR-3-NORTH` |
| `recordedAt` | ISO-8601 instant | When the reading was taken |
| `value` | number | Vibration of the reading |

A message without `zone` cannot be converted and is rejected without requeue.

The contract class is `com.rumi.seismiccorrelation.domain.event.SensorReadingRecorded`, this
service's own copy. The publisher (`rumi-monitoring-service`) keeps its own; a change must be
applied on both sides.

### `SeismicEventReported` (published, T10b)

| Exchange | Routing key | Consumers |
|---|---|---|
| `rumi.seismic-correlation.events` (topic, durable) | `seismic-correlation.event.reported` | `rumi-notification-service` (latest earthquake for the platform SMS template) |

Published by the IGP sync for each **new or revised** report, after storing it, and once at startup for the latest
stored report (so a consumer that missed it gets it). Plain JSON, no Java type headers; `eventId` changes on every
publication, so the consumer keeps the newest earthquake by `occurredAt` instead of deduplicating by id.

```json
{
  "eventId": "1f0c3a2b-4d5e-4f60-8a7b-9c0d1e2f3a4b",
  "igpCode": "2026-836",
  "magnitude": 4.4,
  "reference": "108 km al S de Tacna, Tacna - Tacna",
  "latitude": -18.98,
  "longitude": -70.31,
  "depthKm": 32.0,
  "occurredAt": "2026-11-28T02:55:34Z",
  "reportedAt": "2026-11-28T02:57:00Z"
}
```

Best effort, like `CorrelatedSeismicEventCreated` (Seismic has no outbox): if RabbitMQ is down the publication is
logged and the sync goes on; the next report, or the next start, announces the latest earthquake again.

## API documentation

- Swagger UI: <http://localhost:8083/swagger-ui.html>
- OpenAPI spec: <http://localhost:8083/v3/api-docs>
- Exported spec: [`docs/openapi.json`](docs/openapi.json), exported from the dev profile

## Run

Requirements: JDK 21. Maven is not needed, the wrapper downloads it.

Without any infrastructure (H2 in memory, fake IGP, sample data, RabbitMQ listener off):

```sh
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
# or
./mvnw package && java -jar target/rumi-seismic-service-0.1.0.jar --spring.profiles.active=dev
```

Default profile (PostgreSQL, RabbitMQ and the IGP through the variables below). Without RabbitMQ
the service starts and keeps retrying the connection:

```sh
./mvnw spring-boot:run
```

The schema is created and updated by Hibernate (`ddl-auto: update`); there is no migration tool yet.

| Variable | Default |
|---|---|
| `SERVER_PORT` | `8083` |
| `RABBITMQ_HOST` | `localhost` |
| `RABBITMQ_PORT` | `5672` |
| `RABBITMQ_USERNAME` | `guest` |
| `RABBITMQ_PASSWORD` | `guest` |
| `SEISMIC_DB_URL` | `jdbc:postgresql://localhost:5432/seismiceventsdb` |
| `SEISMIC_DB_USERNAME` | `postgres` |
| `SEISMIC_DB_PASSWORD` | `postgres` |
| `IGP_PROVIDER` and the other `IGP_*` | see "Integración con el IGP (ArcGIS)" |
| `CORRELATION_MIN_MAGNITUDE` | `4.5` |

## Test

```sh
./mvnw test
```

The tests do not need the IGP or internet (they use the saved answer). Persistence tests run on H2;
the Cucumber scenarios and the RabbitMQ end-to-end test start PostgreSQL and RabbitMQ with Testcontainers.

## Structure

```
com.rumi.seismiccorrelation
├── application                  use cases: seismic events, correlation, risk index queries,
│                                SensorReadingRecordedHandler
├── domain
│   ├── event                    SensorReadingRecorded contract
│   ├── model                    SeismicEvent, IgpReport, FeedSyncStatus, CorrelatedSeismicEvent,
│   │                            RiskIndex, RiskLevel, AffectedZoneReport, EventStatus, RecentReading
│   ├── repository               repository ports
│   ├── service                  SeismicCorrelationService, RiskIndexCalculationService,
│   │                            ReportedEventsSource port
│   └── strategy                 risk calculation strategies
└── infrastructure
    ├── config                   strategy selection and domain service beans
    ├── devdata                  sample data of the dev profile
    ├── external.igp             IGP source (circuit breaker), ArcGIS HTTP and fake queries, mapper (ACL)
    ├── memory                   in-memory store of recent readings
    ├── messaging.rabbitmq       subscriber and RabbitMQ configuration
    ├── persistence.jpa          entities and repositories of the four er_04 tables and feed_sync_status
    ├── scheduling               IGP sync every 60 s
    └── web                      REST controllers, DTOs, ProblemDetail handler, OpenAPI
```

## Known limitations

- See the limits of "Integración con el IGP (ArcGIS)": 20 reports per read, no distance filter.
- The schema is kept by Hibernate (`ddl-auto: update`), without `docs/schema.sql` (pending).
- Recent readings live in memory: they are lost on restart and not shared between instances.
- A correlation is calculated once, with the readings available at that moment; later readings of
  the same event do not update it. The `NOTIFIED` status belongs to the alerts flow, not implemented.
- `GET /api/v1/seismic-events` is not paginated.
- `AiRiskStrategy` is a deterministic placeholder until a trained model is integrated.
