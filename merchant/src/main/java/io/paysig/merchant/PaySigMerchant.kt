package io.paysig.merchant

import java.net.IDN
import java.net.URI
import java.util.Locale

/** Implement using your own authenticated HTTPS backend. Never call PaySig with a secret in the app. */
interface MerchantBackend {
    suspend fun createCheckout(orderId: String, idempotencyKey: String): CheckoutSession
    suspend fun getCheckout(orderId: String, checkoutId: String): CheckoutSnapshot
}

enum class PaymentState { PENDING, PARTIALLY_PAID, PAID, REVIEW_REQUIRED, EXPIRED, MERCHANT_UNAVAILABLE, UNKNOWN }

class PaySigException(val reason: Reason) : Exception("PaySig checkout: ${reason.name.lowercase(Locale.ROOT)}") {
    enum class Reason { INVALID_ORDER, INVALID_IDEMPOTENCY_KEY, INVALID_CHECKOUT_URL, INVALID_CHECKOUT_ID, INVALID_AMOUNT, CHECKOUT_MISMATCH }
}

object CheckoutValidation {
    private val checkoutUrl = Regex("https://checkout\\.paysig\\.io/c/[a-f0-9]{64}")
    private val uuid = Regex("[a-fA-F0-9]{8}-(?:[a-fA-F0-9]{4}-){3}[a-fA-F0-9]{12}")
    fun requireCheckoutUrl(value: String) { if (!checkoutUrl.matches(value)) throw PaySigException(PaySigException.Reason.INVALID_CHECKOUT_URL) }
    fun requireCheckoutId(value: String) { if (!uuid.matches(value)) throw PaySigException(PaySigException.Reason.INVALID_CHECKOUT_ID) }
    fun requireOrder(value: String) { if (value.isBlank() || value.length > 128 || value.any { it.code < 32 || it.code == 127 }) throw PaySigException(PaySigException.Reason.INVALID_ORDER) }
    fun requireKey(value: String) { if (value.length !in 1..100 || value.any { it.code !in 33..126 }) throw PaySigException(PaySigException.Reason.INVALID_IDEMPOTENCY_KEY) }
    fun usd(value: String): String {
        if (!Regex("[0-9]{1,8}(?:\\.[0-9]{1,2})?").matches(value)) throw PaySigException(PaySigException.Reason.INVALID_AMOUNT)
        val parts = value.split('.')
        val cents = parts[0].toLong() * 100 + (parts.getOrNull(1) ?: "").padEnd(2, '0').toLong()
        if (cents !in 1..1_000_000_000L) throw PaySigException(PaySigException.Reason.INVALID_AMOUNT)
        return "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
    }
    /** Navigation hint only. It never establishes payment success. */
    fun isMerchantReturn(url: String, verifiedDomain: String): Boolean = runCatching {
        val domain = IDN.toASCII(verifiedDomain).lowercase(Locale.ROOT)
        require(Regex("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}").matches(domain))
        val uri = URI(url)
        uri.scheme == "https" && uri.host?.lowercase(Locale.ROOT) == domain && uri.rawUserInfo == null &&
            uri.port in listOf(-1, 443) && uri.rawPath in listOf("", "/") && uri.rawQuery == null && uri.rawFragment == null
    }.getOrDefault(false)
    fun state(status: String): PaymentState = when (status) {
        "paid" -> PaymentState.PAID
        "paid_late", "review_required" -> PaymentState.REVIEW_REQUIRED
        "partially_paid" -> PaymentState.PARTIALLY_PAID
        "expired", "cancelled" -> PaymentState.EXPIRED
        "merchant_unavailable" -> PaymentState.MERCHANT_UNAVAILABLE
        "pending", "awaiting_selection", "address_reserved", "confirming" -> PaymentState.PENDING
        else -> PaymentState.UNKNOWN
    }
}

/** Persist with your order before opening checkout. No wallet keys or API credentials. */
data class CheckoutSession(val orderId: String, val checkoutId: String, val checkoutUrl: String,
                           val orderReference: String, val amountUsd: String, val idempotencyKey: String) {
    init { CheckoutValidation.requireOrder(orderId); CheckoutValidation.requireCheckoutId(checkoutId)
        CheckoutValidation.requireCheckoutUrl(checkoutUrl); CheckoutValidation.requireKey(idempotencyKey)
        require(orderReference.isNotBlank() && orderReference.length <= 100) { "Invalid order reference" }
        CheckoutValidation.usd(amountUsd) }
}
data class CheckoutSnapshot(val checkoutId: String, val orderReference: String, val amountUsd: String, val status: String)
data class PaymentUpdate(val state: PaymentState, val checkoutId: String)

class PaySigMerchant(private val backend: MerchantBackend) {
    suspend fun prepare(orderId: String, idempotencyKey: String): CheckoutSession {
        CheckoutValidation.requireOrder(orderId); CheckoutValidation.requireKey(idempotencyKey)
        val session = backend.createCheckout(orderId, idempotencyKey)
        if (session.orderId != orderId || session.idempotencyKey != idempotencyKey) throw PaySigException(PaySigException.Reason.CHECKOUT_MISMATCH)
        return session
    }
    /** Refresh on resume or through lifecycle-bound polling. The backend owns fulfilment. */
    suspend fun refresh(session: CheckoutSession): PaymentUpdate {
        val snapshot = backend.getCheckout(session.orderId, session.checkoutId)
        if (snapshot.checkoutId != session.checkoutId || snapshot.orderReference != session.orderReference ||
            CheckoutValidation.usd(snapshot.amountUsd) != CheckoutValidation.usd(session.amountUsd)) throw PaySigException(PaySigException.Reason.CHECKOUT_MISMATCH)
        return PaymentUpdate(CheckoutValidation.state(snapshot.status), session.checkoutId)
    }
}
