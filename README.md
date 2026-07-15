# Bug Black Box Backend

Spring Boot backend for storing and sharing Chrome Extension report payloads.

## Stack

- Java 17
- Spring Boot 3
- Maven
- Spring Web
- Spring Data JPA
- PostgreSQL
- Flyway
- Jackson
- JUnit/MockMvc tests

## API

### `POST /api/reports`

Uploads a gzip-compressed UTF-8 JSON report.

- `Content-Type: application/octet-stream`
- Max compressed size: `10 MB`
- Max decompressed size: `25 MB`
- Stores payload at `./data/reports/{first-two-chars}/{shareId}.json.gz`
- Stores metadata in PostgreSQL

Response:

```json
{
  "shareId": "A1b2C3d4E5f6",
  "url": "/reports/A1b2C3d4E5f6",
  "expiresAt": "2026-08-12T10:20:30Z"
}
```

### `GET /api/reports/{shareId}`

Fetches a non-expired report by 12-character alphanumeric share id.

Response:

```json
{
  "shareId": "A1b2C3d4E5f6",
  "rootUrl": "https://example.test/checkout",
  "version": "3",
  "createdAt": "2026-07-13T10:20:30Z",
  "expiresAt": "2026-08-12T10:20:30Z",
  "report": {}
}
```

## Configuration

Defaults live in `src/main/resources/application.yml`.

```yaml
report:
  storage:
    base-dir: ./data/reports
  upload:
    max-compressed-bytes: 10485760
    max-decompressed-bytes: 26214400
  retention:
    days: 30
  cleanup:
    enabled: true
    fixed-delay-ms: 86400000
  viewer:
    base-path: /reports
```

Database defaults:

```text
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/bug_black_box
SPRING_DATASOURCE_USERNAME=bug_black_box
SPRING_DATASOURCE_PASSWORD=bug_black_box
```

## Run With Docker

From the repository root:

```bash
docker compose up --build
```

The backend is available at `http://localhost:8080`.

Dozzle is available at `http://localhost:8081` for viewing container logs.

To run in the background:

```bash
docker compose up -d --build
```

To stop the containers:

```bash
docker compose down
```

PostgreSQL data is stored in the `postgres-data` Docker volume. Uploaded report files are stored in the `report-data` Docker volume.

## Run PostgreSQL Only

From the repository root:

```bash
docker compose up -d postgres
```

## Build And Test

From `ChromePluginBackend/`:

```bash
mvn test
```

Tests use H2 in PostgreSQL compatibility mode and the gzip fixture from `fixtures/reports/valid-report-v3.json.gz`.

## Contract Notes

The architecture stores `root_url` metadata, but current extension reports do not emit `rootUrl` or `root_url`. The backend derives `rootUrl` from the tab matching `rootTabId`, then from the first tab URL, then from legacy `tabUrl`.

The extension emits numeric `version: 3`; PostgreSQL metadata stores version as string `"3"`.
