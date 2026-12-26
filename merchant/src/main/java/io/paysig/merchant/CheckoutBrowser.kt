package io.paysig.merchant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

object CheckoutBrowser {
    /** Opens the hosted PaySig page. true means a browser opened, never that an order was paid. */
    @JvmStatic fun open(activity: Activity, session: CheckoutSession): Boolean {
        CheckoutValidation.requireCheckoutUrl(session.checkoutUrl)
        return try {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(activity, Uri.parse(session.checkoutUrl))
            true
        } catch (_: ActivityNotFoundException) { false }
    }
}
