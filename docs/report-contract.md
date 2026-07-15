# Report Contract

This document is the backend-facing contract derived from:

- Intended backend design: `ChromePluginBackend/docs/backend-architecture.md`
- Actual extension output: `ChromePlugin/bug-black-box/**`

The extension currently has no backend upload implementation. The schema below therefore treats the in-memory `lastReport` object produced by `background/recorder.js` as the primary report payload that a future upload should send. The popup's downloaded JSON is a compact export with a different shape and is documented separately under discrepancies.

## Endpoints

### `POST /api/reports`

Uploads one report and creates a public share id.

Canonical request:

- `Content-Type: application/octet-stream`
- Body: gzip-compressed UTF-8 JSON bytes for a report v3 object.
- Business size cap: reject compressed request bodies over `10 MB`.
- Edge proxy size cap from architecture: Nginx `client_max_body_size = 12 MB`, intentionally higher than the app cap so the API can return structured `413` errors.

Compatibility recommendation:

- Because the extension has no upload code yet, accept `application/json` with raw UTF-8 JSON in development and tests.
- Store the payload as `.json.gz` regardless of whether the client sent raw JSON or gzip.

Success response:

```json
{
  "shareId": "A1b2C3d4E5f6",
  "viewerUrl": "/reports/A1b2C3d4E5f6",
  "expiresAt": "2026-08-12T10:20:30Z"
}
```

Status: `201 Created`

### `GET /api/reports/{shareId}`

Returns a stored report for the viewer.

Success response:

```json
{
  "shareId": "A1b2C3d4E5f6",
  "createdAt": "2026-07-13T10:20:30Z",
  "expiresAt": "2026-08-12T10:20:30Z",
  "report": {
    "version": 3
  }
}
```

Status: `200 OK`

The `report` field contains the original report JSON object after gzip decompression.

## Error Shape

All API errors should return structured JSON:

```json
{
  "error": {
    "code": "INVALID_REPORT",
    "message": "Report payload failed validation.",
    "details": [
      {
        "path": "version",
        "message": "Expected numeric value 3."
      }
    ]
  }
}
```

Required mappings from the architecture:

- `400 INVALID_REPORT`: invalid gzip, invalid JSON, unsupported report shape, missing required fields.
- `413 PAYLOAD_TOO_LARGE`: compressed body over `10 MB`, decompressed JSON over a configured safe limit, or gzip expansion ratio exceeds the backend safety limit.
- `429 RATE_LIMITED`: client IP exceeds upload limits.
- `404 REPORT_NOT_FOUND`: share id does not exist or the report is expired.
- `500 STORAGE_ERROR`: storage or database write/read failure.

## Report V3 JSON Shape

Root type: JSON object.

Required root fields for current extension compatibility:

```json
{
  "version": 3,
  "mode": "activeTab",
  "rootTabId": 123,
  "startedAt": 1783920000000,
  "stoppedAt": 1783920015000,
  "durationSeconds": 15,
  "events": [],
  "replayEventCount": 0,
  "replayTabs": [],
  "tabs": [],
  "summary": {
    "tabCount": 1,
    "totalEvents": 0,
    "totalReplayEvents": 0
  },
  "screenshots": [],
  "screenshotBase64": null,
  "screenshotError": null,
  "aiExplanation": null
}
```

Field rules:

- `version`: number, value `3`. The architecture stores this in PostgreSQL as `VARCHAR`, but the extension emits a number.
- `mode`: string, normally `"activeTab"` or `"allTabs"`.
- `rootTabId`: number.
- `startedAt`, `stoppedAt`: numbers, Unix epoch milliseconds.
- `durationSeconds`: number.
- `events`: array of event objects. This is a flat report-level event list from recorded tabs.
- `tabs`: array of tab report objects.
- `summary`: object with numeric `tabCount`, `totalEvents`, and `totalReplayEvents`.
- `screenshots`: array of screenshot objects.
- `screenshotBase64`: nullable string containing the primary screenshot data URL. Despite the name, the value is a full `data:image/png;base64,...` URL.
- `screenshotError`: nullable string.
- `aiExplanation`: nullable string.

No root URL field is emitted. There is no `rootUrl` or `root_url` property in the current report. Backend metadata `root_url` should be derived from:

1. `tabs.find(tab => tab.tabId === rootTabId).url`
2. `tabs[0].url`
3. legacy `tabUrl`, if present
4. empty string if no URL is available

## Tab Shape

Current saved reports emit:

```json
{
  "tabId": 123,
  "url": "https://example.test/page",
  "title": "Example",
  "events": [],
  "replay": {
    "events": [],
    "eventCount": 25,
    "truncated": false,
    "truncatedReason": null
  },
  "screenshotBase64": "data:image/png;base64,...",
  "screenshotError": null,
  "screenshot": {
    "dataUrl": "data:image/png;base64,...",
    "reason": "stopFallback",
    "eventType": null,
    "severity": null,
    "capturedAt": null,
    "error": null
  }
}
```

Notes:

- `replay.events` is stripped before `lastReport` is saved, so it is usually an empty array.
- `replay.eventCount` contains the rrweb event count.
- `windowId`, `startedAt`, and `activeRanges` exist in recording state but are not included in current saved report tabs.

## Event Shape

All normalized events include:

- `type`: string.
- `tabId`: number.
- `timestamp`: number, Unix epoch milliseconds.
- `relativeTime`: number, milliseconds from `startedAt`.

Event variants:

```json
{
  "type": "tabFocus",
  "windowId": 1
}
```

```json
{
  "type": "tabBlur",
  "windowId": 1
}
```

```json
{
  "type": "click",
  "selector": "button.primary",
  "text": "Save",
  "eventId": "action-1783920000000-1",
  "isSpam": false,
  "spamCount": 3
}
```

```json
{
  "type": "submit",
  "selector": "form",
  "text": "Form submitted",
  "eventId": "action-1783920000000-2"
}
```

```json
{
  "type": "console",
  "level": "error",
  "message": "Checkout failed",
  "triggeredByActionId": "action-1783920000000-1"
}
```

```json
{
  "type": "jsError",
  "message": "Cannot read properties of undefined",
  "source": "https://example.test/app.js",
  "lineno": 42,
  "colno": 13,
  "stack": "TypeError: ..."
}
```

```json
{
  "type": "network",
  "source": "fetch",
  "method": "POST",
  "url": "https://example.test/api/checkout",
  "requestHeaders": {
    "content-type": "application/json"
  },
  "requestBody": "{\"sku\":\"123\"}",
  "responseHeaders": {
    "content-type": "application/json"
  },
  "responseBody": "{\"error\":\"failed\"}",
  "statusCode": 500,
  "durationMs": 123,
  "error": "",
  "triggeredByActionId": "action-1783920000000-1"
}
```

```json
{
  "type": "networkError",
  "method": "GET",
  "url": "https://example.test/missing.json",
  "requestHeaders": {},
  "requestBody": "",
  "responseHeaders": {},
  "responseBody": "",
  "statusCode": 404,
  "durationMs": null,
  "error": ""
}
```

The backend should allow unknown event fields for forward compatibility but must reject events that are not JSON objects.

## Screenshot Shape

`screenshots[]` objects:

```json
{
  "tabId": 123,
  "title": "Example",
  "url": "https://example.test/page",
  "dataUrl": "data:image/png;base64,...",
  "reason": "error",
  "eventType": "jsError",
  "severity": "jsError",
  "capturedAt": 1783920005000
}
```

Rules:

- `dataUrl` is a full PNG data URL, not bare base64.
- Screenshots can contain sensitive visible page content. The backend should store and return them as-is, but must enforce payload limits and avoid logging the data URL.
- `reason` is usually `"error"` or `"stopFallback"`.
- `severity` can be `"jsError"`, `"networkError"`, `"consoleError"`, or `null`.

## Replay Shape

The current saved report does not include full rrweb event arrays in the upload-shaped payload. It includes counts and status:

```json
{
  "replayEventCount": 25,
  "replayTabs": [
    {
      "tabId": 123,
      "title": "Example",
      "url": "https://example.test/page",
      "eventCount": 25,
      "status": {
        "started": true,
        "startError": null,
        "lastBatchAt": 1783920009000,
        "lastBatchSize": 25,
        "storageError": null
      }
    }
  ],
  "replayStatus": {
    "started": true,
    "startError": null,
    "lastBatchAt": 1783920009000,
    "lastBatchSize": 25,
    "storageError": null
  }
}
```

If future extension upload includes `tabs[].replay.events`, the backend may store it, but should still enforce total payload limits.

## Minimal Backend Validation

For compatibility with the current extension, validate only the stable contract:

- Body must be gzip bytes for `application/octet-stream`, or raw UTF-8 JSON for optional `application/json` compatibility.
- JSON root must be an object.
- `version` must be numeric `3`. Safest compatibility behavior: also accept string `"3"` but normalize metadata version to `"3"`.
- `rootTabId`, `startedAt`, `stoppedAt`, and `durationSeconds` must be finite numbers.
- `mode` must be `"activeTab"` or `"allTabs"` when present; reject other strings unless the backend explicitly opts into forward compatibility.
- `tabs`, `events`, `screenshots`, and `replayTabs` must be arrays when present.
- `summary` must be an object when present.
- Every event in `events` and `tabs[].events` must be an object with string `type`, numeric `tabId`, numeric `timestamp`, and numeric `relativeTime`.
- Screenshots must have string `dataUrl` when present; reject non-string screenshot payloads.
- Derive `root_url` from tab data; do not require `rootUrl` or `root_url` in the JSON.
- Reject payloads that exceed size limits before or during decompression.

## PostgreSQL Metadata

The architecture stores metadata only in PostgreSQL. Payload JSON is stored separately as `.json.gz`.

Table design:

| Column | Type | Rule |
|---|---|---|
| `share_id` | `VARCHAR` primary key | 12-character alphanumeric id derived from UUID entropy. |
| `root_url` | `TEXT` | Derived from root tab URL because current reports have no root URL field. |
| `version` | `VARCHAR` | Store `"3"` after validation. |
| `created_at` | `TIMESTAMP` | Set when upload succeeds. |
| `expires_at` | `TIMESTAMP` | `created_at + 30 days`. |
| `storage_path` | `TEXT` | Path to the stored `.json.gz` payload. |
| `ip_address` | `VARCHAR` | Client IP from trusted `X-Forwarded-For` via Nginx. |

Indexes:

- Hash index on `share_id`.
- B-tree index on `expires_at`.

## Storage And Cleanup

Required storage behavior from architecture:

- Decompress in memory for validation.
- Re-validate server-side even if the client validates in the future.
- Write the compressed payload to filesystem or object storage.
- Store file first, then insert metadata in a database transaction.
- If metadata insert fails after file write, delete the orphaned file or record it for cleanup.
- Reports expire after 30 days.
- Cleanup job queries expired metadata by `expires_at`, deletes payload blobs, then removes metadata.
- Expired reports must return `404 REPORT_NOT_FOUND`.

## Security Assumptions

- Share ids are public bearer links; anyone with the link can fetch the report until expiry.
- The extension redacts common sensitive headers/query/body fields, but the backend must not assume reports are safe. URLs, screenshots, stack traces, console messages, and network snippets can still contain sensitive data.
- Do not log request bodies, screenshot data URLs, network bodies, or response bodies.
- Trust `X-Forwarded-For` only from the configured Nginx gateway.
- Apply per-IP rate limits.
- Enforce compressed size, decompressed size, decompression time, and expansion-ratio limits.
- Reject path traversal by deriving storage paths only from generated `shareId`, never from user JSON.
- Serve API responses with JSON content type and avoid caching private report payloads unless an explicit cache policy is chosen.

## Differences Between Architecture And Extension

| Topic | Architecture says | Current extension does | Safest backend behavior |
|---|---|---|---|
| Upload | Background worker gzip-posts to `POST /api/reports`. | No upload code exists. Only local Markdown/JSON downloads exist. | Implement gzip upload per architecture, plus optional raw JSON for tests/manual compatibility. |
| Validation | Client validates against `ReportV3Schema`/Zod. | No Zod schema or runtime report validation exists. | Server validation is mandatory and should be tolerant of harmless extra fields. |
| Content type | `application/octet-stream` gzip binary. | Downloaded JSON uses `application/json;charset=utf-8`; no network upload content type exists. | Require octet-stream gzip for production upload; optionally accept JSON in non-production/test contexts. |
| Version type | PostgreSQL `version` is `VARCHAR`, canonical value `3`. | Report field is numeric `version: 3`. | Accept numeric `3`; optionally accept string `"3"` and normalize metadata to `"3"`. |
| Root URL field | Metadata column is `root_url`. | No `rootUrl` or `root_url` in report JSON. | Derive from root tab URL. |
| Tab metadata | Extension README mentions `activeRanges` and global timeline. | Current saved report tabs omit `windowId`, `startedAt`, and `activeRanges`; `globalTimeline` is not added. | Do not require these fields. Accept them if future uploads include them. |
| Replay payload | Architecture implies report payload includes captured replay context. | Saved report stores replay counts/status, not full `tabs[].replay.events`. Full replay events stay in extension storage for local replay. | Accept current count/status shape; allow future replay event arrays within payload limits. |
| Popup JSON export | Not described. | `buildJsonDownloadReport()` produces compact JSON with `screenshotId`, `primaryScreenshotId`, deduped sorted events, and no root `screenshotBase64`. | Do not treat compact export as the canonical upload shape, but keep validation tolerant enough for manual imports if desired. |

