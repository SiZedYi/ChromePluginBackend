# Technical Architecture Specification - Phase 2 (Java, React & PostgreSQL)

This document details the architectural boundaries, messaging, server-side modules, database structures, and deployment wiring for Phase 2. It describes *how* the components fit together; **why each technology was chosen** is documented separately in [Technology Stack & Decision Rationale](v1.1-tech-stack-rationale.md), which this document cross-references throughout. Canonical values (limits, version, domains) come from the [Phase 2 Glossary](../README.md#-glossary--canonical-values).

---

## 🏢 1. System Topology & Data Flow

Three layers: the client browser extension, the backend application server, and the database/storage layer, with Nginx as the single gateway in front.

```text
                         ┌──────────────── Nginx gateway ────────────────┐
                         │  • TLS termination                            │
[Chrome Extension] ──────┤  • /api/*  → reverse proxy → Spring Boot      │
   (background worker)    │  • /       → static React viewer assets       │
   GZIP binary POST       │  • client_max_body_size = 12MB (edge guard)   │
                         └───────────────────┬───────────────────────────┘
                                             │
                                  [Spring Boot API]
                                             │
                    ┌────────────────────────┼────────────────────────┐
                    │ (metadata: insert/query)                        │ (payload: write/read)
                    v                                                 v
          [PostgreSQL Database]                          [Filesystem / Object Storage]
           share_id, expires_at…                           report .json.gz blobs
```

Why this shape: Nginx concentrates static serving, API proxying, TLS, and the edge size-gate in one component ([tech-stack §4.1](v1.1-tech-stack-rationale.md)); metadata and bulk payload are stored separately because they have different access patterns ([tech-stack §2.3](v1.1-tech-stack-rationale.md)).

### Flow Sequence
1. **Extension capture.** The background worker aggregates click streams, console logs, and errors, then captures the viewport screenshot via Chrome's tab-capture API.
2. **Validate & compress.** The worker validates against `ReportV3Schema`, then GZIP-compresses the JSON client-side ([Data Model §3](../data/v1.1-data-model.md)).
3. **Transmit.** The compressed binary is sent to `POST /api/reports`. Only the background worker performs network egress (CSP-safe: [bottlenecks §1.B](v1.1-system-bottlenecks.md)).
4. **Process.** The API decompresses in memory, re-validates, writes the compressed file to storage, then records metadata in PostgreSQL — **file first, DB transaction second** to protect the connection pool ([bottlenecks §3.A](v1.1-system-bottlenecks.md)).

---

## ☁️ 2. Java Backend Modules (Spring Boot)

Spring Boot is used for its turnkey async processing, validation, scheduling, and health tooling — rationale and rejected alternatives (Node, FastAPI, Go) in [tech-stack §2.1](v1.1-tech-stack-rationale.md).

### A. Controller Layer (REST)
- **Endpoints:** `POST /api/reports` (upload), `GET /api/reports/:shareId` (viewer fetch).
- **Responsibility:** accepts the binary body (`application/octet-stream`), reads the real client IP from `X-Forwarded-For` (set by Nginx), and delegates to the service layer. Heavy decompression is offloaded to a dedicated executor so request threads are not blocked ([bottlenecks §2.A](v1.1-system-bottlenecks.md)).
- **Error handling:** maps validation and resource errors to structured JSON (`400` invalid, `413` too large, `429` rate-limited, `404` not found/expired).

### B. Service Layer (Business Logic)
- **Validation engine:** re-parses and validates the JSON tree server-side (defense in depth — the client already validated, but the server never trusts input).
- **Key generator:** derives a collision-resistant 12-character alphanumeric `shareId` from a UUID.
- **Storage handler:** ensures the target directory exists and writes GZIP byte buffers; non-blocking writes keep API throughput up ([bottlenecks §2.B](v1.1-system-bottlenecks.md)).

### C. Data Persistence Layer (JPA / Hibernate)
- **Metadata entity:** maps `share_id`, `root_url`, `version`, `created_at`, `expires_at`, `storage_path`, `ip_address` to PostgreSQL columns. Persistence tooling rationale: [tech-stack §2.4](v1.1-tech-stack-rationale.md).
- **Repository interface:** exposes lookup by `share_id` and a query for expired records (drives the cleanup job, `REQ-P2-SEC-03`).

---

## 🗄️ 3. Relational Database Design (PostgreSQL)

PostgreSQL stores **only metadata** so the two hot queries stay index-fast; the payload lives in storage, not the DB ([tech-stack §2.2–2.3](v1.1-tech-stack-rationale.md)).

### Table Schema
| Column | Type | Purpose |
|---|---|---|
| `share_id` | VARCHAR (PK) | 12-char unique report index. |
| `root_url` | TEXT | URL where recording started. |
| `version` | VARCHAR | Contract version, value `3`. |
| `created_at` | TIMESTAMP | Set when upload succeeds. |
| `expires_at` | TIMESTAMP | `created_at + 30 days`; used by cleanup. |
| `storage_path` | TEXT | Path to the `.json.gz` payload. |
| `ip_address` | VARCHAR | Client IP for rate-limit auditing. |

### Index Strategy
- **Hash index on `share_id`** — optimizes the viewer's single-row fetch (`GET /api/reports/:shareId`).
- **B-tree index on `expires_at`** — optimizes the daily "find expired" range scan for cleanup.

---

## 🐋 4. Deployment & Infrastructure Strategy

Rationale for Docker and Nginx choices: [tech-stack §4.1, §4.4](v1.1-tech-stack-rationale.md).

### A. Containerization (Docker)
- **Backend service:** OpenJDK 17 runtime packaging the Maven build artifact as a standalone jar.
- **Frontend viewer:** React static assets built and served by a lightweight Nginx container.
- **Why containers:** identical images across staging and production remove environment drift; a single host runs both containers behind Nginx.

### B. Reverse Proxy (Nginx Gateway)
- **API routing:** `/api/*` is proxy-passed to the backend; the real client IP is forwarded via `X-Forwarded-For`.
- **Static hosting:** all non-API paths serve the React viewer bundle.
- **Edge size guardrail:** `client_max_body_size = 12MB` — deliberately *above* the 10 MB business cap enforced in Spring Boot, so 10–12 MB uploads reach the app and receive a **structured** `413` rather than Nginx's raw error. Full rationale: [tech-stack §4.2](v1.1-tech-stack-rationale.md). (This supersedes any earlier "15 MB" figure.)

### C. CI/CD Stages
- **Build:** bundles assets and runs the Zod schema test suite.
- **Deploy:** promotes the same image to staging, then production.
