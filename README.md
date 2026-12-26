# PaySig Merchant Android — 0.1.0-beta.1

**Beta distribution:** Check the [official releases](https://github.com/paysig/paysig-merchant-android/releases) for the verified distribution channels and current registry status. Registry install commands below apply only after that version is confirmed published there. Source and attached local packages can be used while registry setup is pending.

A Kotlin Android library for **merchant customer apps**, separate from the PaySig wallet. Android 6/API 23+, compile SDK 36, JVM 17 bytecode. It opens the current USD hosted checkout in a Custom Tab and refreshes payment state through **your authenticated backend**. It never holds a PaySig API key/secret, webhook secret, mnemonic or private key.

## Project setup

Use the current PaySig **Android app** project option: verify the associated domain using DNS TXT or the verification file, enter your package ID and SHA-256 signing certificate, and publish the displayed `/.well-known/assetlinks.json`. Include every certificate actually distributed (for Play App Signing use the app-signing certificate, not just the upload key). Connect and approve your wallet, enable accepted currencies, finish backend API/webhook setup and keep an active allowance. Website projects can also serve a backend used by an app; no verification bypass is introduced.

## Install

Add `google()` and `mavenCentral()` to your dependency repositories, then add the explicit beta:

```kotlin
implementation("io.paysig:merchant-android:0.1.0-beta.1")
```

The POM brings in AndroidX Browser. Importing a raw AAR alone does not resolve its dependencies; prefer the Maven dependency. Add `android.permission.INTERNET` in your app if your backend transport needs it.

## Backend adapter

Implement `MerchantBackend` with Retrofit, Ktor or your existing authenticated HTTPS client. The library delegates networking so customer authentication stays with your app. Map the bridge responses documented in `backend/README.md` to `CheckoutSession` and `CheckoutSnapshot`.

```kotlin
val paySig = PaySigMerchant(yourAuthenticatedMerchantBackend)
// The order ID and stable request key are returned by YOUR server's authorized order API.
val session = paySig.prepare(savedOrder.id, savedOrder.paySigIdempotencyKey)
// Persist the order/session before opening; retries reuse the same order and key.
val opened = CheckoutBrowser.open(activity, session)
// opened only means that a browser opened. It does not mean the order was paid.
```

Call suspend functions from a lifecycle-aware coroutine. On resume/return, call `paySig.refresh(session)` and render the returned `PaymentState`. Poll only while the screen is active (for example every five seconds), cancel on stop, and back off on errors. No automatic background polling or duplicate checkout creation is performed by this SDK. Reopen the saved session, not a fresh order, after interruption. Your backend remains authoritative for fulfilment.

- `PAID`: the backend reported a fully paid matching checkout.
- `PARTIALLY_PAID`: do not fulfil; customer can complete the remaining payment.
- `REVIEW_REQUIRED`: late/review payment, never automatic fulfilment.
- `EXPIRED`: do not silently create a replacement or ask for a duplicate payment.
- `UNKNOWN`, network/authentication errors: never assume paid.

## Return to the app

PaySig currently returns to `https://<verified-domain>/`. It does **not** accept arbitrary SDK success/cancel callback URLs or append order status. Configure an Android App Link on that same exact verified host and root path if you want the browser's Back to merchant link to open your app. The host must publish the valid Digital Asset Links file.

```xml
<intent-filter android:autoVerify="true">
    <action android:name="android.intent.action.VIEW" />
    <category android:name="android.intent.category.DEFAULT" />
    <category android:name="android.intent.category.BROWSABLE" />
    <data android:scheme="https" android:host="merchant.example.com" android:path="/" />
</intent-filter>
```

In `onNewIntent`, use `CheckoutValidation.isMerchantReturn(uri.toString(), "merchant.example.com")` as a navigation hint, restore the saved order/session, and refresh through your backend. No `paid=true`, custom URL scheme, browser dismissal or return URL can mark payment complete. The SDK never extracts a checkout/order ID from an untrusted incoming link. If App Links are unavailable, the customer can return manually and the app can refresh on resume.

## Build and validation

Use JDK 21, Android SDK 36 and the checked-in Gradle wrapper:

```text
gradlew :merchant:testReleaseUnitTest :merchant:lintRelease :merchant:assembleRelease :merchant:publishReleasePublicationToReleaseBundleRepository
```

Tests cover strict checkout hosts/paths, exact USD arithmetic, idempotency propagation, wrong-order rejection, partial/late states, errors and return-link handling. Native Custom Tab/device acceptance remains a separate check; no real payment is sent by these tests.
