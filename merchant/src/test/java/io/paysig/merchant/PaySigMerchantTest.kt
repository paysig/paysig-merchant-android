package io.paysig.merchant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PaySigMerchantTest {
    private val id = "01234567-89ab-cdef-0123-456789abcdef"
    private fun session(order: String = "order-1", key: String = "stable-order-1") = CheckoutSession(order, id, "https://checkout.paysig.io/c/" + "a".repeat(64), "ORDER-1", "3.00", key)
    private class Backend(var current: CheckoutSession) : MerchantBackend {
        var status = "pending"; var mismatch = false; var failure = false
        val calls = mutableListOf<String>()
        override suspend fun createCheckout(orderId: String, idempotencyKey: String): CheckoutSession { calls += idempotencyKey; return current }
        override suspend fun getCheckout(orderId: String, checkoutId: String): CheckoutSnapshot {
            if (failure) throw IllegalStateException("Backend unavailable")
            return CheckoutSnapshot(current.checkoutId, if (mismatch) "OTHER" else current.orderReference, current.amountUsd, status)
        }
    }
    private fun fails(block: () -> Unit) { try { block(); fail("Expected rejection") } catch (_: IllegalArgumentException) {} catch (_: PaySigException) {} }
    @Test fun checkoutUrlRejectsLookalikesAndCredentials() {
        CheckoutValidation.requireCheckoutUrl(session().checkoutUrl)
        for (url in listOf("http://checkout.paysig.io/c/"+"a".repeat(64), "https://checkout.paysig.io.evil.test/c/"+"a".repeat(64),session().checkoutUrl+"?apiSecret=bad",session().checkoutUrl+"#paid","https://user@checkout.paysig.io/c/"+"a".repeat(64),"https://checkout.paysig.io/pay/"+"a".repeat(64),session().checkoutUrl+"\n")) fails { CheckoutValidation.requireCheckoutUrl(url) }
    }
    @Test fun currencyUsesExactDecimalArithmetic() {
        assertEquals("3.00", CheckoutValidation.usd("3")); assertEquals("0.01", CheckoutValidation.usd("00.01")); assertEquals("10000000.00",CheckoutValidation.usd("10000000"))
        for (v in listOf("0","1e2","1.001","-1","10000000.01","1\n",".1","1.")) fails { CheckoutValidation.usd(v) }
    }
    @Test fun returnNavigationCannotDeclarePayment() {
        assertTrue(CheckoutValidation.isMerchantReturn("https://merchant.example.com/","merchant.example.com"))
        for (url in listOf("https://merchant.example.com.evil.test/","https://user@merchant.example.com/","https://merchant.example.com/?paid=true","merchantapp://paid","https://merchant.example.com:8443/")) assertFalse(CheckoutValidation.isMerchantReturn(url,"merchant.example.com"))
    }
    @Test fun retriesKeepTheSameKeyAndCheckout() = runBlocking {
        val b=Backend(session()); val sdk=PaySigMerchant(b)
        assertEquals(sdk.prepare("order-1","stable-order-1"),sdk.prepare("order-1","stable-order-1")); assertEquals(listOf("stable-order-1","stable-order-1"),b.calls)
    }
    @Test fun rejectsResponseForAnotherOrderOrKey() = runBlocking {
        val b=Backend(session("other")); val sdk=PaySigMerchant(b)
        try { sdk.prepare("order-1","stable-order-1"); fail("Wrong order accepted") } catch (e: PaySigException) { assertEquals(PaySigException.Reason.CHECKOUT_MISMATCH,e.reason) }
        b.current=session(key="changed");try { sdk.prepare("order-1","stable-order-1");fail("Wrong key accepted") } catch (_: PaySigException) {}
    }
    @Test fun partialAndLateNeverMapToPaid() = runBlocking {
        val b=Backend(session());val sdk=PaySigMerchant(b)
        for ((raw,wanted) in mapOf("pending" to PaymentState.PENDING,"partially_paid" to PaymentState.PARTIALLY_PAID,"paid_late" to PaymentState.REVIEW_REQUIRED,"expired" to PaymentState.EXPIRED,"merchant_unavailable" to PaymentState.MERCHANT_UNAVAILABLE,"future_status" to PaymentState.UNKNOWN,"paid" to PaymentState.PAID)) { b.status=raw;assertEquals(wanted,sdk.refresh(b.current).state) }
    }
    @Test fun mismatchAndNetworkErrorsDoNotBecomePaymentSuccess() = runBlocking {
        val b=Backend(session());val sdk=PaySigMerchant(b);b.mismatch=true
        try { sdk.refresh(b.current);fail("Mismatch accepted") } catch (_: PaySigException) {}
        b.mismatch=false;b.failure=true;try { sdk.refresh(b.current);fail("Failure accepted") } catch (_: IllegalStateException) {}
    }
    @Test fun requestValidationRunsBeforeBackendCall() = runBlocking {
        val b=Backend(session());val sdk=PaySigMerchant(b)
        try { sdk.prepare("order-1","bad key");fail("Invalid key") } catch (_: PaySigException) {}
        assertTrue(b.calls.isEmpty())
    }
}
