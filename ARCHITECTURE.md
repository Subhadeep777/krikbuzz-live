# Krikbuzz Live - System Architecture

## System Diagram

```mermaid
flowchart TD
    A[Fan and Admin Browser] --> B[REST Controllers]
    A <-->|WebSocket| C[BallSocketHandler]
    A <-->|STOMP| D[Message Broker]
    B --> E[Domain Services]
    F[Continuous Demo Scheduler] --> E
    E --> G[JPA Repositories]
    G --> H[(MySQL)]
    C --> H
    E -->|After Commit| D
    E --> I[GroqAiService]
    E --> J[Async Commentary Service]
    J --> I
    I --> K[Groq LLM]
    J --> H
```

## Package Structure

- controller: REST endpoints
- dto: API request and response objects
- entity: persistent domain models
- repository: database access
- service: business logic, scoring and AI
- security: JWT authentication
- config: application and WebSocket configuration
- static: browser interface

## Database Relationships

```mermaid
erDiagram
    TEAM ||--o{ PLAYER : contains
    TEAM ||--o{ MATCH : team1
    TEAM ||--o{ MATCH : team2
    MATCH ||--o{ INNINGS : contains
    INNINGS ||--o{ BALL : records
    PLAYER ||--o{ BALL : batsman
    PLAYER ||--o{ BALL : bowler
    MATCH ||--o{ PREDICTION : receives
    USER ||--o{ PREDICTION : submits
    MATCH ||--o{ CHAT_MESSAGE : contains
    USER ||--o{ CHAT_MESSAGE : sends
```

## Scoring Flow

1. Simulation generates a cricket delivery.
2. BallService validates and records the delivery.
3. Innings totals and legal-ball counts are updated transactionally.
4. Predictions are evaluated using actual over results.
5. Committed deliveries become available to WebSocket subscribers.
6. The client retains the last received sequence ID.
7. Reconnecting clients request events after that sequence.
8. The continuous demo starts another physical match when a round ends.

## AI Design

Groq classifies questions into supported match intents.
Factual answers come from stored live-score data.

Commentary uses factual options derived from recorded deliveries.
The LLM selects phrasing rather than inventing cricket statistics.
Background enrichment updates stored commentary after commit.

Chat moderation combines local validation, AI assistance and
rate limiting.

Stable factual fallback allows scoring to continue without AI.
Already delivered raw events are not resent just for commentary
enrichment.

## Security

- JWT authentication
- FAN and ADMIN role authorization
- Admin-only simulation controls
- Environment-variable secrets
- Chat validation and request throttling
- Public read-only ball stream

## Design Tradeoffs

MySQL-backed events allow persistent replay, but continuous match
history requires a production retention strategy.

A single-instance scheduler simplifies deployment, but horizontal
scaling would require distributed coordination and messaging.

Cached commentary reduces AI request latency and quota usage,
but not every delivery receives a separate LLM call.

In-memory rate limits and AI budgets reset on application restart.

Schema update mode simplifies demo setup; production systems
should use reviewed database migrations.

Local 50-client testing demonstrated reliable delivery, but
public-network latency and long-duration scalability remain
to be verified.
## Final Deployment Architecture

Railway hosts one Spring Boot instance with persistent MySQL.
New balls store a pre-persist epoch timestamp for delivery measurement.
The health endpoint exposes a server clock header for calibration.

The frontend displays live matches first and initially renders four
match cards, preserving access to historical rounds.

The PWA caches public offline resources and saves scorecard snapshots.
Voice recognition submits transcribed questions to the existing assistant.

At 100,000 fans, socket fanout, memory, database queries and network
bandwidth become scaling concerns. Future work includes Redis pub/sub,
multiple gateways, slow-client isolation and distributed scheduling.
Persistent sequence-based replay must remain available.

