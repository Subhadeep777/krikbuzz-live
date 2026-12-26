# Krikbuzz Live

A real-time cricket match center with simulated scoring, AI assistance,
live WebSockets, fan predictions, leaderboard and chat.

Author: Subhadeep Santra

Live deployment: Pending public deployment and verification.

## Technology Stack

- Java 21
- Spring Boot 4.2.1
- Spring Security and JWT
- Spring Data JPA
- MySQL
- WebSockets and STOMP
- HTML, CSS and JavaScript
- Groq AI - openai/gpt-oss-20b
- JUnit and Mockito
- Maven and Docker

## Features

- Continuous T20 simulation
- Permanent demo match alias
- Ball-by-ball commentary
- Live scorecards
- Persistent ball replay with sequence IDs
- WebSocket reconnection and missed-ball recovery
- JWT authentication and role-based authorization
- Fan predictions and leaderboard
- AI-assisted commentary
- Grounded AI match assistant
- Chat moderation and rate limiting
- Admin dashboard

All demo matches are simulated, not real-world cricket feeds.

## Local Setup

Requirements: Java 21 and MySQL.

Create a MySQL database:

```sql
CREATE DATABASE IF NOT EXISTS krikbuzz;
```

Set the environment variables listed in .env.example.

Required variables:

- DB_URL
- DB_USERNAME
- DB_PASSWORD
- JWT_SECRET

Optional variables:

- GROQ_API_KEY
- AI_ENABLED
- DEMO_AUTORUN
- ADMIN_NAME
- ADMIN_EMAIL
- ADMIN_PASSWORD

Set DEMO_AUTORUN=true for the continuous demo.
Set AI_ENABLED=true and configure GROQ_API_KEY for AI features.

Use a securely generated JWT secret. Keep real secrets outside Git.
The example environment file is a reference, not an automatically
loaded Spring Boot configuration file.

Run on Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Open http://localhost:8080

Admin dashboard: http://localhost:8080/admin.html

## Evaluator Access

Public users may view the demo match, scores, ball replay and match
assistant. Create a FAN account through the signup page for chat
and predictions.

Admin credentials must be configured privately through environment
variables. Do not publish production administrator passwords.

## API Endpoints

| Method | Endpoint |
|--------|----------|
| GET | /api/health |
| GET | /api/matches |
| GET | /api/matches/demo |
| GET | /api/matches/demo/balls?since=0 |
| POST | /api/matches/demo/simulate |
| POST | /api/auth/signup |
| POST | /api/auth/login |
| POST | /api/matches/demo/predictions |
| GET | /api/matches/demo/predictions/me |
| GET | /api/matches/demo/leaderboard |
| GET | /api/matches/demo/chat |
| POST | /api/matches/demo/chat |
| POST | /api/matches/demo/ask |

Simulation control requires ADMIN permission.
Private fan endpoints require a JWT bearer token.

WebSocket:

ws://localhost:8080/ws?matchId=demo&since=0

Reconnect using the last received sequence ID as the since parameter.

## Automated Testing

Stop the server and disable AI and continuous simulation during the
normal Maven build. Keep database and JWT environment variables set.

```powershell
$env:DEMO_AUTORUN="false"
$env:AI_ENABLED="false"
.\mvnw.cmd clean verify
```

To run API contract tests, start the server with continuous demo enabled,
then run the following in a second terminal:

```powershell
.\mvnw.cmd "-Dtest=ApiContractTest" "-Dapi.contract=true" test
```

The API contract suite creates one local test FAN account per execution.

## Verified Local Test Results - 26 December 2026

| Test | Result |
|------|--------|
| Cricket unit tests | 12 passed |
| Application context test | 1 passed |
| API contract tests | 7 passed |
| Combined automated tests | 20 passed across separate runs |
| Maven build | BUILD SUCCESS |
| Packaged JAR startup | Passed |
| WebSocket connections | 50 |
| Expected messages | 950 |
| Received messages | 950 |
| Missing messages | 0 |
| Ordering errors | 0 |
| Socket errors | 0 |
| Maximum fan-out spread | 11.40 ms |
| Conservative latency upper bound | 275.80 ms |
| Missed deliveries recovered | 5/5 |
| Chat moderation | Passed |
| Chat rate limiting | Passed |
| Groq integration | Passed |

WebSocket tests used 50 connections in one local browser,
not 50 geographically distributed production users.
The latency upper bound is a REST-assisted estimate, not exact
server-to-client instrumentation.

The normal Maven build intentionally skips the 7 API contract
tests when the server is not running. These passed separately.

## Deployment

Build using the supplied Dockerfile. Configure a MySQL service,
environment variables, HTTPS/WSS and the /api/health health check.

The server listens on PORT, default 8080.

## Limitations

AI commentary uses model-selected templates and bounded asynchronous
enrichment, not a fresh LLM request for every delivery.
The application can continue scoring when AI is unavailable.

The current demo uses a single application instance, in-memory
scheduling and quota controls. Long-running database retention,
distributed deployment and public-network performance require
additional validation.

See ARCHITECTURE.md and AI_USAGE.md.
## Live Deployment

https://krikbuzz-live-production-5e2d3916.up.railway.app/

The application runs on Railway using Spring Boot and persistent MySQL.

## Evaluator Guide

- Open the Live matches filter to watch the continuously simulated demo.
- Public scorecards and the AI match assistant require no login.
- Sign up for a FAN account to test predictions and chat.
- Administrator credentials are kept private.
- Voice questions and offline scorecard PWA are implemented and verified.
- Use Show more matches to browse older completed rounds.

## Cloud Testing

Run `java tools/KrikbuzzTimestampLatencyTest.java` from the project root.

See [TEST_RESULTS.md](TEST_RESULTS.md) for observed results.

Strict one-second latency remains inconclusive. Redis multi-instance
scaling, AI innings summaries and background wicket push notifications
are future improvements.

