# Native merchant SDK acceptance

Automated validation is separate from real device/payment acceptance.

- Android unit tests and lint pass; Maven artifact is consumed by an independent Android module.
- Backend bridge checks order ownership, trusted USD total, checkout identity and durable duplicate protection hooks.
- Install Android sample integration in a real merchant app, verify App Link host/package/certificate, open checkout and return manually/as a link.
- On a Mac: run Swift tests and the iOS simulator build; verify Done/swipe dismissal and Universal Links in a real merchant app.
- Place a small mainnet order after project verification and wallet approval. Confirm pending -> partial/full confirmation -> webhook + backend polling -> fulfilment exactly once.
- Test invalid signature, wrong order/account, exhausted plan, expiry, delayed/duplicate webhook, interrupted browser/network and application restart.
- Confirm API secrets never appear in mobile binaries, browser parameters or client logs.

No mainnet payment, production account change, native device acceptance or Apple build is implied by source packaging. macOS/Xcode validation remains pending until a runner is available.
