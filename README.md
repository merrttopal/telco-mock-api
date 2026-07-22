# merrt.com.tr — Telco API Sandbox

A TMF-compliant playground for telecommunications developers, integrators and
solution architects. Use it to prototype against TM Forum Open APIs without
standing up a real BSS stack — every endpoint speaks canonical TMF, mirrors
your request payloads, calculates real totals and routes payment outcomes
based on the inputs you send.

The sandbox is built to feel like a production system. It enforces
authentication, applies a fair-use policy, returns structured TMF-shaped error
bodies and is packaged for both JVM and GraalVM Native Image deployments.

---

## At a glance

- **One service, eighty-five endpoints** across thirteen TM Forum specs plus
  an authentication, reference-data and engine-administration surface.
- **Bearer authentication** via `POST /auth/token` issuing signed HS256 JWTs.
- **Fair-use policy** — 100 requests per minute per client, enforced before
  any controller is invoked.
- **Dynamic Logic Engine** — payloads are mirrored, totals computed and
  payment outcomes routed based on the request you send. No two requests
  return identical responses unless you ask them to.
- **Failure simulation** built in. Send `X-Mock-Scenario: timeout` (or any of
  eleven values) to exercise your client's error paths without changing code.
- **Built for Java 21**, Spring Boot, GraalVM Native Image, container-native
  deployment.

---

## Getting started

### 1. Run it

```bash
./mvnw package -DskipTests
java -jar target/merrt-api-service-0.0.1-SNAPSHOT.jar
```

Or with Docker:

```bash
docker compose up -d
```

The sandbox listens on **`http://localhost:8080`**. The Swagger console lives
at **`http://localhost:8080/swagger-ui.html`**.

### 2. Authenticate

The sandbox ships with three demo clients:

| Client id   | Secret                 | Roles        |
|-------------|------------------------|--------------|
| `developer` | `dev-sandbox-2026`     | `USER`       |
| `demo`      | `demo`                 | `USER`       |
| `admin`     | `admin-sandbox-2026`   | `USER, ADMIN`|

Override any of these in production by setting the corresponding environment
variable (`MERRT_DEV_SECRET`, `MERRT_DEMO_SECRET`, `MERRT_ADMIN_SECRET`,
`MERRT_JWT_SECRET`).

Exchange credentials for a JWT:

```bash
curl -X POST http://localhost:8080/auth/token \
  -H 'Content-Type: application/json' \
  -d '{"clientId":"developer","clientSecret":"dev-sandbox-2026"}'
```

Response:

```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9...",
  "token_type": "Bearer",
  "expires_in": 3600,
  "subject": "developer",
  "roles": ["USER"],
  "scope": "merrt:sandbox"
}
```

The token is a standard HS256 JWT carrying the subject, the granted roles and
the issuer / audience pair (`api.merrt.com.tr` / `merrt-sandbox`).

### 3. Call an endpoint

Attach the token via the standard `Authorization` header:

```bash
TOKEN="$(curl -s -X POST http://localhost:8080/auth/token \
  -H 'Content-Type: application/json' \
  -d '{"clientId":"developer","clientSecret":"dev-sandbox-2026"}' \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["access_token"])')"

curl -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/tmf-api/productCatalogManagement/v4/productOffering
```

### 4. Try it out from Swagger

Click **Authorize** in the top-right of the Swagger UI, paste the access
token, and every endpoint in the catalogue becomes try-it-out enabled.

---

## The Dynamic Logic Engine

The sandbox is not a flat JSON file server. Three layers of intelligence
run on top of every response template.

### Echo / Mirroring

Every meaningful request field — `customerId`, `customerName`, `channel`,
`amount`, `currency`, `description`, `billingAccountId`, custom
characteristics — is mirrored into the response. This makes the sandbox feel
like a real system that "knows" your data. The mirror layer is template-driven
so it's trivial to extend.

### Calculated totals

`POST /tmf-api/quoteManagement/v4/quote/calculate` and the order-creation
flow run a real CPQ calculator:

1. Each item's unit price is looked up in the live PCM catalogue
   (`productOffering` → `productOfferingPrice`).
2. Optional `overrideUnitPrice` and per-line `discountPercentage` apply.
3. Line totals roll up into recurring and one-time subtotals.
4. A 20 % VAT applies to each subtotal.
5. Recurring and one-time grand totals come back on the response.

The arithmetic is deterministic — two identical requests produce two
identical totals.

### Conditional payment routing

`POST /tmf-api/paymentManagement/v1/payment` invokes a decision engine that
inspects the card number, CVV and amount before returning. First match wins:

| Trigger                                                | Outcome           | HTTP | Decline code          |
|--------------------------------------------------------|-------------------|------|------------------------|
| Card ends in `0002`                                    | Declined          | 402  | `51` INSUFFICIENT_FUNDS |
| Card ends in `0036` or `threeDsRequested=true`         | 3-D Secure flow   | 202  | `3DS_REQUIRED`         |
| Card ends in `0069`                                    | Declined          | 402  | `14` INVALID_CARD      |
| Card BIN starts with `9`                               | Declined          | 402  | `99` GENERAL_DECLINE   |
| CVV equals `000`                                       | Declined          | 402  | `82` CVV_INVALID       |
| Amount > 50 000                                        | Declined          | 402  | `61` LIMIT_EXCEEDED    |
| Amount > 10 000                                        | Fraud review      | 202  | `FRAUD_REVIEW`         |
| otherwise                                              | Approved          | 201  | `00`                   |

Brand detection from the BIN: `4` → Visa, `5` → Mastercard, `34`/`37` →
Amex, `6` → Discover. Raw PANs are never echoed back — only the masked card
number and the last four digits.

### Scenario injection

Any endpoint accepts an `X-Mock-Scenario` request header to short-circuit the
response with a failure payload. The body is a TMF630-shaped error.

| Header value          | HTTP | Notes                                            |
|-----------------------|------|--------------------------------------------------|
| `success` (default)   | 200  | normal flow                                      |
| `not-found`           | 404  | TMF error body                                   |
| `validation-error`    | 400  | TMF error body                                   |
| `unauthorized`        | 401  | TMF error body                                   |
| `forbidden`           | 403  | TMF error body                                   |
| `conflict`            | 409  | TMF error body                                   |
| `payment-declined`    | 402  | TMF error body                                   |
| `insufficient-funds`  | 422  | TMF error body                                   |
| `timeout`             | 504  | response is delayed by 3 s before failing        |
| `server-error`        | 500  | TMF error body                                   |
| `service-unavailable` | 503  | TMF error body                                   |

Use this to test your client's resilience, retry logic and error displays
without touching the sandbox.

---

## Fair-use policy

To keep the sandbox responsive for everyone, each calling client is allotted
**100 requests per minute**. The bucket refills continuously over a rolling
60-second window.

Every response carries the current state:

```
X-RateLimit-Limit: 100
X-RateLimit-Remaining: 87
```

If you exceed the bucket, the sandbox returns **`429 Too Many Requests`**
with a TMF-shaped error body and a `Retry-After` header:

```http
HTTP/1.1 429 Too Many Requests
Retry-After: 42
X-RateLimit-Limit: 100
X-RateLimit-Remaining: 0

{
  "code": "MERRT-RATE-LIMIT",
  "reason": "Too many requests",
  "message": "Fair use policy: 100 requests per minute per client. Retry in 42 seconds.",
  "status": "429",
  "referenceError": "https://api.merrt.com.tr/docs/fair-use"
}
```

The limit applies per source IP. Deployments behind a reverse proxy can
configure the IP-discovery header chain via
`merrt.security.rate-limit.header-source-priority` (defaults to
`X-Forwarded-For`, `X-Real-IP`).

---

## API surface

| Tag                       | Path prefix                                            | Spec    |
|---------------------------|--------------------------------------------------------|---------|
| Authentication            | `/auth/*`                                              | OAuth2-style |
| TMF620 Product Catalog    | `/tmf-api/productCatalogManagement/v4/*`               | TMF620  |
| TMF622 Product Order      | `/tmf-api/productOrderingManagement/v4/*`              | TMF622  |
| TMF629 Customer           | `/tmf-api/customerManagement/v4/*`                     | TMF629  |
| TMF637 Product Inventory  | `/tmf-api/productInventory/v4/*`                       | TMF637  |
| TMF640 Service Inventory  | `/tmf-api/serviceInventoryManagement/v4/*`             | TMF640  |
| TMF648 Quote              | `/tmf-api/quoteManagement/v4/*`                        | TMF648  |
| TMF651 Agreement          | `/tmf-api/agreementManagement/v4/*`                    | TMF651  |
| TMF666 Billing Account    | `/tmf-api/accountManagement/v4/*`                      | TMF666  |
| TMF676 Payment            | `/tmf-api/paymentManagement/v1/*`                      | TMF676  |
| TMF676 Payment Method     | `/tmf-api/paymentMethodManagement/v1/*`                | TMF676  |
| TMF678 Customer Bill      | `/tmf-api/customerBillManagement/v4/*`                 | TMF678  |
| Secure Payments           | `/tmf-api/securePayments/v1/*`                         | TMF676  |
| Reference Data            | `/tmf-api/referenceData/v1/*`                          | generic |
| Engine Meta               | `/_meta/*`                                             | sandbox |
| Engine Admin (ADMIN role) | `/_meta/admin/*`                                       | sandbox |

The complete machine-readable surface is available at
`/v3/api-docs` (JSON) and `/swagger-ui.html` (interactive console).

---

## Common workflows

### A customer journey from catalog to fulfilment

```bash
# 1. Browse the catalog
GET  /tmf-api/productCatalogManagement/v4/productOffering

# 2. Check eligibility for the prospect
POST /tmf-api/quoteManagement/v4/quote/eligibility
     { "customerId": "...", "customerAge": 35, "documentAttached": true,
       "productOfferingIds": ["offer-infinity-fiber"] }

# 3. Calculate a quote
POST /tmf-api/quoteManagement/v4/quote/calculate
     { "customerId": "...", "quoteItem": [
         {"productOfferingId": "offer-infinity-fiber", "quantity": 1}
     ] }

# 4. Accept the quote
POST /tmf-api/quoteManagement/v4/quote/{quoteId}/accept

# 5. Create the order
POST /tmf-api/productOrderingManagement/v4/productOrder
     { "customerId": "...", "quoteId": "...", "productOrderItem": [...] }

# 6. Capture the payment
POST /tmf-api/paymentManagement/v1/payment
     { "customerId": "...", "amount": 1079.88, "currency": "TRY",
       "cardNumber": "4111111111111111", "cvv": "123" }

# 7. Provision the asset
POST /tmf-api/productInventory/v4/product
     { "customerId": "...", "productOfferingId": "offer-infinity-fiber",
       "billingAccountId": "..." }

# 8. Activate the underlying service
POST /tmf-api/serviceInventoryManagement/v4/service/{serviceId}/activate

# 9. Bind the agreement
POST /tmf-api/agreementManagement/v4/agreement
     { "customerId": "...", "termMonths": 24, "autoRenew": true,
       "productOfferingIds": ["offer-infinity-fiber"] }
```

### Recurring payment lifecycle

```bash
POST /tmf-api/paymentManagement/v1/recurringPayment       # schedule
GET  /tmf-api/paymentManagement/v1/recurringPayment       # list
POST /tmf-api/paymentManagement/v1/recurringPayment/{id}/retry
POST /tmf-api/paymentManagement/v1/recurringPayment/{id}/cancel
```

### Exercise failure paths

```bash
# Force the sandbox to return a TMF 504 with the standard error envelope
curl -H "Authorization: Bearer $TOKEN" \
     -H "X-Mock-Scenario: timeout" \
     http://localhost:8080/tmf-api/paymentManagement/v1/payment/some-id
```

---

## Engine introspection

`/_meta` exposes diagnostics. `/_meta/admin/*` requires the `ADMIN` role.

| Endpoint                                | Purpose                                              |
|------------------------------------------|------------------------------------------------------|
| `GET /_meta/info`                       | Public engine banner                                 |
| `GET /_meta/scenarios`                  | Catalogue of `X-Mock-Scenario` values                |
| `GET /_meta/echo-scenario`              | Echoes the active scenario back to the caller        |
| `GET /_meta/admin/health`               | Liveness + classpath probe                           |
| `GET /_meta/admin/build`                | Build, JVM and OS information                        |
| `GET /_meta/admin/jvm`                  | Live heap, threads, uptime                           |
| `GET /_meta/admin/templates`            | Every JSON template discoverable on the classpath    |
| `GET /_meta/admin/cache`                | Mock JSON cache statistics                           |
| `POST /_meta/admin/cache/clear`         | Drop all cached templates                            |
| `GET /_meta/admin/config`               | Effective `merrt.*` configuration                    |

---

## Configuration

All knobs are bound from `application.yml` under the `merrt.*` namespace.
Anything can be overridden via environment variable using the standard
Spring Boot relaxed binding (`MERRT_SECURITY_JWT_SECRET`, …).

```yaml
merrt:
  api:
    base-domain: api.merrt.com.tr
    title: "merrt.com.tr Telco API Sandbox"
  mock:
    base-path: mocks
    cache-enabled: true
    timeout-delay-ms: 3000
    scenario-header: X-Mock-Scenario
    request-id-header: X-Request-Id
  security:
    jwt:
      secret: ${MERRT_JWT_SECRET:...}
      issuer: api.merrt.com.tr
      audience: merrt-sandbox
      expiration-minutes: 60
    clients:
      - id: developer
        secret: ${MERRT_DEV_SECRET:...}
        roles: [USER]
    rate-limit:
      enabled: true
      requests-per-minute: 100
      header-source-priority: [X-Forwarded-For, X-Real-IP]
      whitelist: []
    permit-all-paths:
      - /auth/token
      - /v3/api-docs/**
      - /swagger-ui/**
      - /swagger-ui.html
```

---

## Deployment

### JVM jar

```bash
./mvnw package -DskipTests
java -jar target/merrt-api-service-0.0.1-SNAPSHOT.jar
```

Memory: roughly 220 MB resident, ~6 s cold start.

### Container (JVM)

```bash
docker compose up -d
```

Memory limit: 384 MB. Healthcheck probes `/_meta/info` every 30 seconds.

### GraalVM native image

The sandbox is configured for ahead-of-time compilation. The resulting binary
boots in under 100 ms and consumes under 100 MB of resident memory.

```bash
# Buildpacks (requires only Docker)
./mvnw -Pnative -DskipTests spring-boot:build-image

# Or with a local GraalVM JDK 21 toolchain
./mvnw -Pnative -DskipTests native:compile
./target/merrt-api-service

# Or container build
docker build --target native -t merrt/api-service:native .
docker run -p 8080:8080 --memory=128m merrt/api-service:native
```

---

## Privacy

The sandbox is intentionally generic. There are no corporate identifiers,
no real customer data, no PSP-specific fields, no operator-specific
characteristic codes. A simple grep across the source tree confirms it:

```bash
grep -ri 'etiya\|fizz\|videotron\|bookmark\|bstp' src/   # zero matches
```

Card numbers are never persisted or echoed in full — only the masked form
and last four digits travel back to the caller. All demo customer names are
obviously synthetic ("Demo Customer One", "Demo Enterprise B.V.").

---

## Testing the sandbox

```bash
./mvnw test
```

The suite includes fifty-eight unit tests covering the dynamic engine, the
quote calculator and the payment router — all of the deterministic logic
behind the responses.

---

## License

Apache-2.0
