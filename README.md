# FixForward API Gateway

The API Gateway is the public HTTP entry point for FixForward customer and notification APIs. It routes requests to the owning microservices, validates supported Identity-issued access tokens, preserves the caller's request data and leaves resource-level authorization to downstream services.

## Public routes

| Public path | Downstream service |
|---|---|
| `/api/v1/identity/**`, `/oauth2/**` | Identity Service |
| `/api/products`, `/api/products/**` | Product Service |
| `/api/v1/documents`, `/api/v1/documents/**` | Document Service |
| `/api/v1/repair-requests`, `/api/v1/repair-requests/**` | Repair Request Service |
| `/api/v1/quotations`, `/api/v1/quotations/**` | Quotation Service |
| `/api/v1/lifecycle-assessments`, `/api/v1/lifecycle-assessments/**` | Lifecycle Service |
| `/api/v1/notifications`, `/api/v1/notifications/**` | Notification Service |
| `/api/providers`, `/api/providers/**` | Provider Service |
| `/api/v1/matching/**` | Matching Service |
| `/api/v1/bookings`, `/api/v1/bookings/**`, `/api/v1/repair-jobs/**` | Booking and Job Service |
| `/api/v1/conversations/**`, `/api/v1/product-passport/**`, `/api/v1/repair-progress/**`, `/api/v1/maintenance-recommendations/**` | AI Service (customer-authenticated assistant APIs only) |

Other AI Service endpoints remain internal and are not exposed as public Gateway routes.

## Authentication and JWT validation

The Gateway is a stateless OAuth2 Resource Server. It validates JWT signature, expiry, issuer and audience before forwarding protected requests.

- Preferred Identity tokens use RS256. The Gateway downloads public signing keys from Identity Service's JWKS endpoint.
- The default JWKS URL is `http://localhost:8080/oauth2/jwks`; override it with `IDENTITY_JWKS_URI`.
- The default issuer is `http://localhost:8080`; override it with `JWT_ISSUER`.
- The default audience is `fixforward-api`; override it with `JWT_AUDIENCE`.
- Legacy HS256 customer tokens are accepted only when `GATEWAY_JWT_HS256_SECRET` is explicitly configured as the Base64-encoded Identity HS256 verification key (minimum 32 decoded bytes). The secret must be injected from a secret manager and must never be committed.
- Public exceptions are limited to customer/provider registration, login, OAuth2/JWKS discovery, health, and API documentation endpoints. Provider registration creates only a `PROVIDER` identity; the provider must submit a business profile for administrator verification. Administrator accounts are provisioned, never self-registered.
- The Gateway forwards the original Bearer token unchanged. Each downstream service must still validate the token and enforce resource ownership; Gateway authentication is an additional perimeter check, not a replacement.
- After authentication, the Gateway removes any client-supplied `X-Authenticated-*` identity headers and rebuilds them from verified JWT claims. `X-Authenticated-User-Id` is derived from `userId` (falling back to `sub`); `X-Authenticated-Customer-Id` is set only for `ROLE_CUSTOMER`.
- Provider and technician entity IDs are not assumed to equal the Identity user ID. `X-Authenticated-Provider-Id` and `X-Authenticated-Technician-Id` are forwarded only when the JWT explicitly contains the corresponding `providerId` or `technicianId` claim. The current Identity JWT implementation emits `userId` and `roles`, but does not yet emit those linked entity claims; those identity-link contracts remain an integration dependency.

If legacy HS256 is not in use, leave `GATEWAY_JWT_HS256_SECRET` unset. Do not share an HS256 secret with the Gateway unless the deployment security owner explicitly accepts the additional trust boundary created by that shared secret.

## Filters and common errors

- Stateless JWT authentication; no server-side sessions.
- Request correlation through `X-Request-ID`. A valid caller-supplied ID is preserved; invalid/missing values are replaced with a generated UUID.
- Per-instance token-bucket rate limiting, keyed by the servlet remote IP address before authentication. Defaults: 120-request burst capacity and 2 tokens/second refill.
- Rate-limit responses use HTTP 429 and `Retry-After`.
- Authentication and authorization errors use a consistent JSON shape with timestamp, status, error code, message, path and request ID.
- Unmatched public routes return 404. Downstream connection failures return 502 without exposing internal exception details.

The built-in rate limiter is local to one Gateway instance. The filter intentionally does not trust X-Forwarded-For. Configure a trusted reverse proxy to sanitise client-IP forwarding, or use a central API-management/edge rate limiter for multi-replica global quotas.

## CORS

Browser CORS is restricted to `FRONTEND_ALLOWED_ORIGINS`, defaulting to `http://localhost:5173`. Allowed methods are GET, POST, PUT, PATCH, DELETE and OPTIONS. Allowed headers include Authorization, Content-Type, Accept and X-Request-ID. Credentials/cookies are not enabled.

## Configuration

| Environment variable | Default | Purpose |
|---|---|---|
| `GATEWAY_PORT` | `8086` | HTTP listen port |
| `IDENTITY_SERVICE_URL` | `http://localhost:8080` | Identity route destination |
| `PRODUCT_SERVICE_URL` | `http://localhost:8082` | Product route destination |
| `DOCUMENT_SERVICE_URL` | `http://localhost:8089` | Document route destination |
| `REPAIR_REQUEST_SERVICE_URL` | `http://localhost:8081` | Repair Request destination |
| `QUOTATION_SERVICE_URL` | `http://localhost:8085` | Quotation destination |
| `LIFECYCLE_SERVICE_URL` | `http://localhost:8087` | Lifecycle destination |
| `NOTIFICATION_SERVICE_URL` | `http://localhost:8088` | Notification destination |
| `PROVIDER_SERVICE_URL` | `http://provider-service:8080` | Provider destination |
| `MATCHING_SERVICE_URL` | `http://matching-service:8080` | Matching customer-results destination |
| `BOOKING_JOB_SERVICE_URL` | `http://booking-service:8086` | Booking and Job destination |
| `AI_SERVICE_URL` | `http://localhost:8084` | AI Service destination for customer-authenticated assistant APIs |
| `IDENTITY_JWKS_URI` | `http://localhost:8080/oauth2/jwks` | Identity public key set |
| `JWT_ISSUER` | `http://localhost:8080` | Required JWT issuer |
| `JWT_AUDIENCE` | `fixforward-api` | Required JWT audience |
| `GATEWAY_JWT_HS256_SECRET` | unset | Optional Base64 legacy HS256 verification key |
| `FRONTEND_ALLOWED_ORIGINS` | `http://localhost:5173` | Comma-separated browser origins |
| `GATEWAY_RATE_LIMIT_CAPACITY` | `120` | Token-bucket burst capacity |
| `GATEWAY_RATE_LIMIT_REFILL_PER_SECOND` | `2` | Token refill rate |

In Docker or a cluster, set downstream URLs to service DNS names and container ports, not host-loopback addresses.

## Health and operations

R1 verification workflow is triggered on pushes to this branch and pull requests targeting `main`.

- `GET /actuator/health` – liveness of the Gateway process.
- `GET /actuator/health/liveness` – process liveness probe.
- `GET /actuator/health/readiness` – readiness probe.
- `GET /actuator/info` – basic service information.

Health endpoints expose no component details. Gateway process health does not guarantee every downstream service is healthy.

## Build and test

Run the complete verification suite:

```bash
mvn --batch-mode --no-transfer-progress clean verify
```

Build and run the container:

```bash
docker build -t fixforward-api-gateway:local .
docker run --rm -p 8086:8086 fixforward-api-gateway:local
```

The test suite includes HTTP route forwarding for Product, Provider, Matching and Booking/Job APIs (path, query, body and Authorization preservation), trusted identity-header replacement and role scoping, protection against spoofed customer/technician headers, public identity route behavior, protected-route authentication, invalid-token rejection, CORS allow/deny, internal-route exclusion, health checks, RS256 issuer/audience/expiry validation, optional legacy HS256 validation and rate-limit behavior.

GitHub Actions runs Maven verification, builds the Docker image on a Linux runner and starts the container to verify its health endpoint. This repository configures build and CI; it does not publish images or perform deployment/hosting.
