# Merchant backend bridge

Use the existing PaySig Node SDK (or equivalent PHP/Python/Go/.NET SDK). Keep `ps_sk_…` and `ps_wh_…` in protected server configuration. The mobile SDK never receives either secret or the project API key.

`mobile-checkout-service.mjs` supplies framework-independent prepare/status methods. Mount these in your own authenticated HTTPS application:

| Route | Input | Response |
|---|---|---|
| `POST /mobile/orders/:orderId/checkout` | `{ "idempotencyKey": "stored-order-key" }` | `orderId`, `checkoutId`, `checkoutUrl`, `orderReference`, `amountUsd`, `idempotencyKey` |
| `GET /mobile/orders/:orderId/checkout` | Your customer session | `checkoutId`, `orderReference`, `amountUsd`, `status` |

Authenticate each request, authorize ownership of the order, enforce CSRF protection for cookie authentication, and rate-limit these routes. Do not trust a customer-supplied user ID, USD amount, paid flag, checkout ID or project ID. Send the saved USD total to `POST https://paysig.io/api/v2/checkouts`; retrieve via signed `GET /api/v2/checkouts/:checkoutId`.

## Required database adapter

Implement `store.withAuthorizedOrder(userId, orderId, async order => result)` using a database transaction and row lock. It must load an order owned by that authenticated user and expose:

- `id`, `reference`, `amountUsd`, `currency: 'USD'` from the trusted order database.
- A stable `idempotencyKey`, generated and persisted when the order is created, before contacting PaySig. Return it in your normal authorized order response so the app can reuse it on retries.
- `checkoutId` and `checkoutUrl`, persisted using `await order.saveCheckout(id, url)` in the same transaction.
- `await order.fulfillOnce(checkoutId)`: an atomic guarded transition with a unique payment reference. Stock, credits, emails and fulfilment/outbox events must not be applied twice.

If the process crashes after PaySig creates a checkout but before the merchant transaction commits, the next attempt must reuse the same stored key and canonical amount. PaySig returns the original checkout instead of creating another.

## Webhooks

Keep your current verified-domain project, connected wallet, accepted currencies, active plan and configured HTTPS webhook. Use the existing server SDK's `verifyWebhook` against raw bytes, separate webhook secret, project ID, timestamp and event ID. Store event IDs durably, retrieve the saved checkout through the signed API, validate identity/reference/order USD total, then call the same `fulfillOnce` transition. `payment.confirmed` can be partial; only a verified `paid` checkout completes an order. `paid_late` requires merchant review.

Polling the bridge and webhook processing may happen simultaneously: the order lock and unique fulfilment reference must protect both paths. Return 2xx to a webhook only after durable processing/acceptance. This example deliberately does not provide an in-memory production order database or a public unauthenticated demo endpoint.

## SDK adapters

Map these JSON fields to Kotlin `CheckoutSession` / `CheckoutSnapshot` or Swift equivalents. Use your existing authenticated HTTP client, HTTPS validation, timeouts, bounded responses and redirect policy. Never forward a customer's authorization token to checkout.paysig.io. Surface 401/403 as merchant-app login/access errors, 402 as plan/allowance unavailability, and network errors as retryable errors; none of these means an order was paid.

Plan usage counts an invoice once funds are received, including a partial payment. That allowance rule does not authorize fulfilling a partially paid order. There is no $0.50 overage path; checkout requires remaining active-plan allowance. Treat full checkout URLs as private order links and avoid logging them.
