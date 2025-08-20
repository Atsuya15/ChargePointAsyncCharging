# Charging Service (Asynchronous Authorization)

This project implements the **Asynchronous Service Communication** challenge.  
It demonstrates how to protect backend services from overload by queueing requests and responding asynchronously.

---

## Use Case: Starting a Charging Session
- A driver wants to start a charging session at a station.  
- The client calls our REST API with:
  - **stationId**: UUID (v4)
  - **driverToken**: 20–80 chars, `[A-Za-z0-9-._~]`
  - **callbackUrl**: valid http/https URL provided by the client

---

## Code Flow

### Request flow (happy path)
1. **Client** -> `POST /api/v1/charging/start`  
   - Controller validates input, enqueues, and immediately returns **202 Accepted** with an acknowledgment.

2. **Controller -> RequestQueueService -> InMemoryQueue**  
   - Decouples API from worker (async boundary).

3. **AuthorizationWorker** consumes queue  
   - Calls `AuthorizationServiceClient` with timeout.  
   - Timeout -> `UNKNOWN` decision.

4. **DecisionRepository** persists the decision.  
5. **CallbackNotifier** posts result to client’s callback URL (snake_case payload).  
   - 3 retry attempts with backoff.  
   - `CallbackOutboxRepository` ensures idempotency (`request_id` dedupe).

### Timeout path
- If the auth service doesn’t respond within 2s -> decision = `unknown`  
- Still persisted & callback sent.

### Error handling
- Exceptions in auth call -> retried (max 3 attempts).  
- After max attempts -> decision marked `unknown` and sent to **DeadLetterRepository**.

### Validation
- Driver token validated via regex and length.
- Callback URL validated: scheme = http/https, host must be present.

---

## API Contract

### Start Charging Session
`POST /api/v1/charging/start`

**Request**
```json
{
  "stationId": "3f6bcd3e-9b9e-4db5-a2b1-61e41b1d0df3",
  "driverToken": "validDriverToken1234567890",
  "callbackUrl": "https://example.com/callback"
}
```

**Immediate Response (202 Accepted)**
```json
{
  "stationId": "3f6bcd3e-9b9e-4db5-a2b1-61e41b1d0df3",
  "driverToken": "validDriverToken1234567890",
  "status": "accepted",
  "message": "Request is being processed asynchronously. The result will be sent to the provided callback URL."
}
```

**Callback Payload**
```json
{
  "request_id": "sha256(stationId|driverToken|callbackUrl)",
  "station_id": "3f6bcd3e-9b9e-4db5-a2b1-61e41b1d0df3",
  "driver_token": "validDriverToken1234567890",
  "status": "allowed | not_allowed | unknown | invalid"
}
```

---

## ▶ Run locally

### Prerequisites
- JDK 17+
- Maven (wrapper included)

### Run
```bash
mvn -DskipTests spring-boot:run
```

### Test
```bash
mvn test
```

---

## Testing scenarios

### 1. Happy path (auth responds fast)
- Start app.
- POST to `/api/v1/charging/start` with valid request.  
- Expect `202 Accepted` response.  
- Verify callback URL (mock server) receives decision with `allowed`/`not_allowed`.

### 2. Timeout path
- Configure/fake auth service to delay >2s.  
- Expect decision = `unknown` in callback.

### 3. Invalid driver token
- POST invalid token -> `400 Bad Request` with `status: invalid`.

### 4. Invalid callback URL
- POST a malformed or non-http(s) URL -> `400 Bad Request`.

### 5. Auth exception
- Make auth service throw error.  
- Worker retries 3 times, then DLQs decision as `unknown`.

### 6. Duplicate request
- POST same (stationId, driverToken, callbackUrl) twice.  
- Worker generates same `request_id`.  
- Callback sent only once (dedup suppresses duplicate).

---

## Scaling considerations

- **InMemoryQueue** : Swap with durable queue (Kafka, Rabbit, SQS) for production.  
- **Repositories** : Currently in-memory, replace with SQL/NoSQL stores.  
- **Worker**  : Scale horizontally (multiple consumers) for throughput.  
- **CallbackNotifier** : Make retry/backoff configurable.  

---

## Improvements 

1. Replace `InMemoryQueue` with pluggable messaging (Kafka/SQS).  
2. Persist `DecisionRepository` & `CallbackOutboxRepository` (SQL/Redis).  
3. Add metrics  
4. Harden callback validation with domain allow-lists.  
5. Graceful shutdown for workers (coroutine scopes, backpressure).  
6. Extend DLQ to include full error metadata.  
7. Support configuration via `application.yml`.

---

## Architecture 

### 1) High‑level  (components & data flow)
```
+-----------------+      +-------------------+
|  Client (EV)    |      | Callback Receiver |
+--------+--------+      +---------+---------+
         |                         ^
         | POST /start             | POST callback
         v                         |
+--------+--------+      +---------+---------+
| Controller      |----->| InMemoryQueue     |
| 202 Accepted    |      | (MessageQueue)    |
+--------+--------+      +---------+---------+
         |                         |
         v                         |
+--------+--------+                |
| Authorization   |                |
| Worker          |----------------+
| - timeout->UNKNOWN
| - retry & DLQ
| - persist decision
| - idempotent callback
+--------+--------+
         |
         v
+--------+--------+
| Decision/DLQ    |
+-----------------+
```

### 2) Happy path sequence (authorized)
```
Client -> Controller -> Queue -> Worker -> AuthService
         (202)                -> Repo
                              -> CallbackNotifier -> CallbackReceiver
```

### 3) Timeout path (auth > timeout → UNKNOWN)
```
Worker calls AuthService (timeout=2s)
    |
    +--> timeout triggered
          -> decision = UNKNOWN
          -> save + callback with UNKNOWN
```

### 4) Auth exception path (retry → DLQ)
```
Worker calls AuthService -> throws Exception
    |
    +--> re-enqueue with attempt+1
          |
          +--> after 3 attempts
                -> save decision=UNKNOWN in DLQ
```

### 5) Callback idempotency / duplicate suppression
```
Worker generates request_id (sha256)
   |
   |-- if not sent -> notify(callback)
   |                markSent(request_id)
   |
   |-- if already sent -> skip duplicate
```

### 6) Validation
```
Controller validation:
 - driverToken matches regex & length
 - callbackUrl starts with http/https
 -> if invalid: 400 Bad Request (status=invalid)
```

## Smoke Testing

> **Goal:** Prove end‑to‑end async flow with a local callback receiver. No extra setup, no external deps.

### 1) Clone & run
```bash
git clone <YOUR_REPO_URL> charging-service
cd charging-service
./mvnw spring-boot:run
```
Wait until you see `Started ChargingServiceApplication` in logs.

### 2) Start a tiny local callback receiver (prints payloads)
Open a second terminal:

**Python (built-in stdlib)**
```bash
python3 -u - <<'PY'
from http.server import BaseHTTPRequestHandler, HTTPServer
class H(BaseHTTPRequestHandler):
    def do_POST(self):
        n=int(self.headers.get('Content-Length','0'))
        body=self.rfile.read(n).decode()
        print("\n=== CALLBACK RECEIVED ===\n", body)
        self.send_response(200); self.end_headers()
HTTPServer(('0.0.0.0',9000),H).serve_forever()
PY
```
Your callback URL to use: `http://localhost:9000/callback`

### 3) Happy path (authorized)
Use an allow-listed token:
validDriverToken1234567890 or sampleToken1234567890

Open a third terminal and POST a valid request:
```bash
curl -i -X POST http://localhost:8080/api/v1/charging/start   -H 'Content-Type: application/json'   -d '{
        "stationId":"3f6bcd3e-9b9e-4db5-a2b1-61e41b1d0df3",
        "driverToken":"validDriverToken1234567890",
        "callbackUrl":"http://localhost:9000/callback"
      }'
```
**Expect:**
- HTTP **202 Accepted** response with `{"status":"accepted", ...}`
- In the callback terminal, one JSON payload (snake_case) with `status` = `allowed` / `not_allowed`.

### 4) Happy path (not authorized)
Use any token not in allow-list (and not starting with DELAY_ or ERROR_).

```bash
curl -i -X POST http://localhost:8080/api/v1/charging/start   -H 'Content-Type: application/json'   -d '{
        "stationId":"3f6bcd3e-9b9e-4db5-a2b1-61e41b1d0df3",
        "driverToken":"randomToken1234567890",
        "callbackUrl":"http://localhost:9000/callback"
      }'
```
**Expect:**
- Callback with "status":"not_allowed"

### 5) Timeout scenario (auth > 2s → `unknown`)
Use a token starting with DELAY_ to simulate a backend delay (>2s).
```bash
curl -i -X POST http://localhost:8080/api/v1/charging/start \
  -H 'Content-Type: application/json' \
  -d '{
        "stationId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
        "driverToken":"DELAY_token_that_forces_timeout_123456",
        "callbackUrl":"http://localhost:9000/callback"
      }'
```
**Expect:** 
- Callback shows `"status":"unknown"`.

### 6) Exception path ( retries + DLQ)
Use a token starting with ERROR_ to simulate an exception in the auth client.
```bash
curl -i -X POST http://localhost:8080/api/v1/charging/start \
  -H 'Content-Type: application/json' \
  -d '{
        "stationId":"bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
        "driverToken":"ERROR_forceException123456",
        "callbackUrl":"http://localhost:9000/callback"
      }'
```
**Expect:** 
- Logs showing 3 retries, then the request pushed to DLQ with status "unknown".
(A callback may not be sent in this case)

### 7) Idempotency (no double‑callbacks)
Send the **same** request twice:
```bash
REQ='{"stationId":"3f6bcd3e-9b9e-4db5-a2b1-61e41b1d0df3","driverToken":"validDriverToken1234567890","callbackUrl":"http://localhost:9000/callback"}'
curl -s -X POST http://localhost:8080/api/v1/charging/start -H 'Content-Type: application/json' -d "$REQ" >/dev/null
curl -s -X POST http://localhost:8080/api/v1/charging/start -H 'Content-Type: application/json' -d "$REQ" >/dev/null
```
**Expect:** Only **one** callback printed (duplicate suppressed by `request_id`).

## Demo Screenshots
#### CALLBACKS
![Callbacks](callbacks_allowed_not_allowed_unknown.png)

#### LOGS
![Logs](happy_dlq_idempotency_logs.png)

---