# AI Usage and Development Log

## Runtime AI

Provider: Groq
Model: openai/gpt-oss-20b

## AI Features

1. Match assistant: LLM intent classification with database-grounded answers.
2. Commentary: AI-selected factual templates and background enrichment.
3. Chat moderation: harmful-content classification and local validation.
4. Rule-based fallback when AI requests fail or quota is exhausted.

The LLM cannot directly alter match runs, wickets or results.
No custom AI model was trained.

## Development Assistance

ChatGPT assisted with Java and Spring Boot implementation,
WebSocket replay, authentication, scoring validation, prediction
logic, Groq integration, test generation, debugging and
documentation.

The developer integrated the code in IntelliJ and verified the
application locally.

## Verified Results - 26 December 2026

- Successful Groq API requests
- LLM-routed match question
- Unsupported question handled safely
- LLM_SELECTED commentary behavior
- AI_TEMPLATE commentary behavior
- Packaged application logged 6 ready commentary templates
- Commentary saved for 7 deliveries during final startup
- Safe chat accepted
- Abusive chat rejected with HTTP 422
- Excess chat requests rejected with HTTP 429
- 20 automated tests passed across separate runs

## Limitations

Commentary is quota-aware, using cached model-selected styles
and asynchronous enrichment instead of a fresh LLM request for
every ball.

AI moderation may make mistakes. Provider availability and quota
limits can trigger fallback.

Public deployment verification is pending.

## Deployed AI Verification

Cloud tests observed an LLM_ROUTED assistant response.
977 commentary records contained 976 AI_TEMPLATE and 1 LLM_SELECTED.
No fresh external LLM request is required for every delivery.

ChatGPT assisted with code, troubleshooting, tests, deployment,
voice recognition, PWA integration and final documentation.
The developer integrated and executed the checks.

