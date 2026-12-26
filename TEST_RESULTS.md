# Test Results - 26 December 2026

## Maven

BUILD SUCCESS.
13 passed, 0 failures, 0 errors, 7 opt-in tests skipped.
Seven contract tests passed in a separate earlier execution.

## Cloud API

10/10 expected HTTP statuses passed, covering authentication,
authorization, health, predictions, leaderboard, chat and AI.

## Calibrated WebSocket Test

| Metric | Result |
|---|---:|
| Clients | 50 |
| Ball events | 19 |
| Expected messages | 950 |
| Received messages | 950 |
| Missing messages | 0 |
| Duplicate messages | 0 |
| Ordering errors | 0 |
| Socket errors | 0 |
| Fanout spread maximum | 689.93 ms |
| Maximum latency bounds | 721.73 - 1101.59 ms |
| Delivery | PASS |
| Strict one-second latency | INCONCLUSIVE |

16 of 19 deliveries had upper bounds below 1000 ms.
Earlier simultaneous browser testing showed higher latency
and a separate initial connection timeout.

## Reconnection

Five missed deliveries recovered in order after eight seconds offline.
Zero missing messages, duplicates or ordering errors.

## Predictions

Adjacent prediction earned 3 points and updated leaderboard.

## Chat

Safe text accepted (201), abusive text rejected (422).
Five burst requests accepted and one rate-limited (429).

## AI

LLM_ROUTED assistant response verified.
976 AI_TEMPLATE and 1 LLM_SELECTED commentary records observed.

## Bonuses

Voice question submission verified.
Offline scorecard loaded with network disabled using the service worker.

Tests were performed from one physical client machine.
These results do not guarantee future evaluation performance.
Long-term hosting availability remains to be arranged.
